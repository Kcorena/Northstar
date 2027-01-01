package com.kcorena.gpsjoystick.data

import com.kcorena.gpsjoystick.localized
import com.kcorena.gpsjoystick.R
import com.kcorena.gpsjoystick.domain.GeoPoint
import java.nio.charset.StandardCharsets
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONException

enum class LibraryBackupSource(val label: Int) {
    NORTHSTAR(R.string.backup),
    GPX(R.string.gpx_points),
    GPX_ROUTE(R.string.gpx_routes),
    GPX_TRACK(R.string.gpx_tracks),
    GPX_MIXED(R.string.gpx_both),
    KML(R.string.kml),
    MOCPOGO(R.string.other_backup),
}

data class DecodedLibraryBackup(
    val source: LibraryBackupSource,
    val points: List<SavedPoint>,
    val routes: List<SavedRoute>,
    val ignoredHistoryCount: Int,
)

object LibraryBackupCodec {
    private const val Format = "com.kcorena.gpsjoystick.library-backup"
    private const val Version = 1

    fun encode(points: List<SavedPoint>, routes: List<SavedRoute>): ByteArray {
        val root = JSONObject().apply {
            put("format", Format)
            put("version", Version)
            put("exportedAt", Instant.now().toString())
            put("points", JSONArray().apply {
                points.forEach { saved ->
                    put(JSONObject().apply {
                        put("id", saved.id)
                        put("name", saved.name)
                        put("latitude", saved.point.latitude)
                        put("longitude", saved.point.longitude)
                    })
                }
            })
            put("routes", JSONArray().apply {
                routes.forEach { saved ->
                    put(JSONObject().apply {
                        put("id", saved.id)
                        put("name", saved.name)
                        writePlan(saved.plan)
                        put("points", JSONArray().apply {
                            saved.points.forEach { point ->
                                put(JSONObject().apply {
                                    put("latitude", point.latitude)
                                    put("longitude", point.longitude)
                                })
                            }
                        })
                    })
                }
            })
        }
        return root.toString(2).toByteArray(StandardCharsets.UTF_8)
    }

    fun decode(bytes: ByteArray): DecodedLibraryBackup {
        require(bytes.isNotEmpty()) { localized("Empty backup file", "备份文件为空") }
        val input = bytes.toString(StandardCharsets.UTF_8).removePrefix("\uFEFF").trimStart()
        if (input.startsWith("<")) return Exchange.decode(input)
        val outer = try {
            JSONObject(input)
        } catch (_: JSONException) {
            error(localized("Can’t read this file. Choose a .northstar_bak, GPX, KML or favorites JSON file.", "无法读取，请选择 .northstar_bak、GPX、KML 或收藏 JSON"))
        }
        return when {
            outer.optString("format") == Format -> decodeNorthstar(outer)
            outer.has("iv") && outer.has("payload") ->
                error(localized("Encrypted backups aren’t supported. Choose .northstar_bak or plain-text favorites JSON.", "不支持加密备份。可导入 .northstar_bak 或明文收藏 JSON"))
            outer.optString("appName").trim().let { it.isEmpty() || it.equals("MocPOGO", true) } &&
                (outer.optJSONArray("deliverFavorites") != null || outer.optJSONArray("walkFavorites") != null) ->
                decodeMocPogo(outer)
            else -> error(localized("Choose a .northstar_bak, GPX, KML or favorites JSON file.", "请选择 .northstar_bak、GPX、KML 或收藏 JSON"))
        }
    }

    private fun decodeNorthstar(root: JSONObject): DecodedLibraryBackup {
        require(root.optInt("version", -1) == Version) { localized("Unsupported Northstar backup version", "不支持的本应用备份版本") }
        val points = root.optJSONArray("points").toSavedPoints("latitude", "longitude")
        val routes = root.optJSONArray("routes").toSavedRoutes("points", "latitude", "longitude")
        return DecodedLibraryBackup(LibraryBackupSource.NORTHSTAR, points, routes, 0)
    }

    private fun decodeMocPogo(root: JSONObject): DecodedLibraryBackup {
        val points = root.optJSONArray("deliverFavorites").toSavedPoints("lat", "lng")
        val routes = root.optJSONArray("walkFavorites").toSavedRoutes("coordinates", "lat", "lng")
        require(points.isNotEmpty() || routes.isNotEmpty() ||
            (root.optJSONArray("deliverFavorites")?.length() ?: 0) +
            (root.optJSONArray("walkFavorites")?.length() ?: 0) == 0
        ) { localized("No readable places or routes", "收藏中没有可读取的地点或路线") }
        val ignored = (root.optJSONArray("deliverHistories")?.length() ?: 0) +
            (root.optJSONArray("walkHistories")?.length() ?: 0)
        return DecodedLibraryBackup(LibraryBackupSource.MOCPOGO, points, routes, ignored)
    }

    private fun JSONArray?.toSavedPoints(latitudeKey: String, longitudeKey: String): List<SavedPoint> {
        if (this == null) return emptyList()
        return buildList {
            for (index in 0 until length()) {
                val item = optJSONObject(index) ?: continue
                val point = item.toGeoPoint(latitudeKey, longitudeKey) ?: continue
                add(
                    SavedPoint(
                        id = item.optString("id").ifBlank { "import-point-$index" },
                        name = item.optString("name").trim().ifBlank { localized("Unnamed place", "未命名地点") },
                        point = point,
                    ),
                )
            }
        }
    }

    private fun JSONArray?.toSavedRoutes(
        coordinatesKey: String,
        latitudeKey: String,
        longitudeKey: String,
    ): List<SavedRoute> {
        if (this == null) return emptyList()
        return buildList {
            for (index in 0 until length()) {
                val item = optJSONObject(index) ?: continue
                val coordinates = item.optJSONArray(coordinatesKey) ?: continue
                val points = buildList {
                    for (pointIndex in 0 until coordinates.length()) {
                        coordinates.optJSONObject(pointIndex)
                            ?.toGeoPoint(latitudeKey, longitudeKey)
                            ?.let(::add)
                    }
                }
                if (points.size < 2) continue
                add(
                    SavedRoute(
                        id = item.optString("id").ifBlank { "import-route-$index" },
                        name = item.optString("name").trim().ifBlank { localized("Unnamed route", "未命名路线") },
                        points = points,
                        plan = item.walkPlan(),
                    ),
                )
            }
        }
    }

    private fun JSONObject.toGeoPoint(latitudeKey: String, longitudeKey: String): GeoPoint? {
        val latitude = finiteDouble(latitudeKey) ?: return null
        val longitude = finiteDouble(longitudeKey) ?: return null
        return runCatching { GeoPoint(latitude, longitude) }.getOrNull()
    }

    private fun JSONObject.finiteDouble(key: String): Double? {
        val value = opt(key)
        val parsed = when (value) {
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull()
            else -> null
        }
        return parsed?.takeIf(Double::isFinite)
    }
}
