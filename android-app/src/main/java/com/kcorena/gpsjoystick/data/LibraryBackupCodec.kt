package com.kcorena.gpsjoystick.data

import com.kcorena.gpsjoystick.domain.GeoPoint
import java.nio.charset.StandardCharsets
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

enum class LibraryBackupSource {
    NORTHSTAR,
    MOCPOGO,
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
        require(bytes.isNotEmpty()) { "备份文件为空" }
        val outer = JSONObject(bytes.toString(StandardCharsets.UTF_8))
        return when {
            outer.optString("format") == Format -> decodeNorthstar(outer)
            outer.optString("appName").equals("MocPOGO", ignoreCase = true) -> decodeMocPogo(outer)
            else -> error("不支持的备份格式")
        }
    }

    private fun decodeNorthstar(root: JSONObject): DecodedLibraryBackup {
        require(root.optInt("version", -1) == Version) { "不支持的本应用备份版本" }
        val points = root.optJSONArray("points").toSavedPoints("latitude", "longitude")
        val routes = root.optJSONArray("routes").toSavedRoutes("points", "latitude", "longitude")
        return DecodedLibraryBackup(LibraryBackupSource.NORTHSTAR, points, routes, 0)
    }

    private fun decodeMocPogo(root: JSONObject): DecodedLibraryBackup {
        val points = root.optJSONArray("deliverFavorites").toSavedPoints("lat", "lng")
        val routes = root.optJSONArray("walkFavorites").toSavedRoutes("coordinates", "lat", "lng")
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
                        name = item.optString("name").trim().ifBlank { "未命名地点" },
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
                        name = item.optString("name").trim().ifBlank { "未命名路线" },
                        points = points,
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
