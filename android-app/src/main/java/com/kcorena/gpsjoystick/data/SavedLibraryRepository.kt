package com.kcorena.gpsjoystick.data

import android.content.Context
import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.domain.WalkPlan
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class SavedPoint(val id: String, val name: String, val point: GeoPoint)
data class SavedRoute(val id: String, val name: String, val points: List<GeoPoint>, val plan: WalkPlan = WalkPlan())

internal fun JSONObject.walkPlan(): WalkPlan = runCatching {
    WalkPlan(com.kcorena.gpsjoystick.domain.WalkMode.valueOf(getString("walkMode")), getInt("trips"))
}.getOrDefault(WalkPlan())

internal fun JSONObject.writePlan(plan: WalkPlan) {
    if (plan != WalkPlan()) {
        put("walkMode", plan.mode.name)
        put("trips", plan.count)
    }
}

data class LibraryImportSummary(
    val source: LibraryBackupSource,
    val addedPoints: Int,
    val addedRoutes: Int,
    val skippedDuplicates: Int,
    val ignoredHistoryCount: Int,
)

class SavedLibraryRepository(context: Context) {
    private val preferences = context.getSharedPreferences("saved_library", Context.MODE_PRIVATE)
    private val mutablePoints = MutableStateFlow(readPoints())
    private val mutableRoutes = MutableStateFlow(readRoutes())
    val points = mutablePoints.asStateFlow()
    val routes = mutableRoutes.asStateFlow()

    fun savePoint(name: String, point: GeoPoint) {
        mutablePoints.value += SavedPoint(UUID.randomUUID().toString(), name, point)
        persistPoints()
    }

    fun saveRoute(name: String, points: List<GeoPoint>, plan: WalkPlan = WalkPlan()) {
        if (points.size < 2) return
        mutableRoutes.value += SavedRoute(UUID.randomUUID().toString(), name, points, plan)
        persistRoutes()
    }

    fun renamePoint(id: String, name: String) {
        mutablePoints.value = mutablePoints.value.map { if (it.id == id) it.copy(name = name) else it }
        persistPoints()
    }

    fun editRoute(id: String, name: String, plan: WalkPlan) {
        mutableRoutes.value = mutableRoutes.value.map { if (it.id == id) it.copy(name = name, plan = plan) else it }
        persistRoutes()
    }

    fun deletePoint(id: String) {
        mutablePoints.value = mutablePoints.value.filterNot { it.id == id }
        persistPoints()
    }

    fun deleteRoute(id: String) {
        mutableRoutes.value = mutableRoutes.value.filterNot { it.id == id }
        persistRoutes()
    }

    fun exportBackup(format: ExportFormat): ByteArray = Exchange.encode(format, mutablePoints.value, mutableRoutes.value)

    fun importBackup(decoded: DecodedLibraryBackup): LibraryImportSummary {
        val pointKeys = mutablePoints.value.map(::pointKey).toMutableSet()
        val routeKeys = mutableRoutes.value.map(::routeKey).toMutableSet()
        var skipped = 0
        val newPoints = decoded.points.mapNotNull { imported ->
            if (!pointKeys.add(pointKey(imported))) {
                skipped += 1
                null
            } else {
                imported.copy(id = UUID.randomUUID().toString())
            }
        }
        val newRoutes = decoded.routes.mapNotNull { imported ->
            if (!routeKeys.add(routeKey(imported))) {
                skipped += 1
                null
            } else {
                imported.copy(id = UUID.randomUUID().toString())
            }
        }
        if (newPoints.isNotEmpty()) {
            mutablePoints.value += newPoints
            persistPoints()
        }
        if (newRoutes.isNotEmpty()) {
            mutableRoutes.value += newRoutes
            persistRoutes()
        }
        return LibraryImportSummary(
            source = decoded.source,
            addedPoints = newPoints.size,
            addedRoutes = newRoutes.size,
            skippedDuplicates = skipped,
            ignoredHistoryCount = decoded.ignoredHistoryCount,
        )
    }

    private fun pointKey(saved: SavedPoint): String = buildString {
        append(saved.name.trim().lowercase())
        append('|')
        append(saved.point.latitude.toBits())
        append('|')
        append(saved.point.longitude.toBits())
    }

    private fun routeKey(saved: SavedRoute): String = buildString {
        append(saved.name.trim().lowercase())
        append("|${saved.plan.mode}|${saved.plan.count}")
        saved.points.forEach { point ->
            append('|')
            append(point.latitude.toBits())
            append(',')
            append(point.longitude.toBits())
        }
    }

    private fun persistPoints() {
        val array = JSONArray()
        mutablePoints.value.forEach { saved ->
            array.put(JSONObject().apply {
                put("id", saved.id)
                put("name", saved.name)
                put("latitude", saved.point.latitude)
                put("longitude", saved.point.longitude)
            })
        }
        preferences.edit().putString("points", array.toString()).apply()
    }

    private fun persistRoutes() {
        val array = JSONArray()
        mutableRoutes.value.forEach { saved ->
            array.put(JSONObject().apply {
                put("id", saved.id)
                put("name", saved.name)
                writePlan(saved.plan)
                put("points", JSONArray().apply {
                    saved.points.forEach { point ->
                        put(JSONArray().put(point.latitude).put(point.longitude))
                    }
                })
            })
        }
        preferences.edit().putString("routes", array.toString()).apply()
    }

    private fun readPoints(): List<SavedPoint> = runCatching {
        val array = JSONArray(preferences.getString("points", "[]"))
        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            SavedPoint(
                id = item.getString("id"),
                name = item.getString("name"),
                point = GeoPoint(item.getDouble("latitude"), item.getDouble("longitude")),
            )
        }
    }.getOrDefault(emptyList())

    private fun readRoutes(): List<SavedRoute> = runCatching {
        val array = JSONArray(preferences.getString("routes", "[]"))
        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            val points = item.getJSONArray("points")
            SavedRoute(
                id = item.getString("id"),
                name = item.getString("name"),
                plan = item.walkPlan(),
                points = List(points.length()) { pointIndex ->
                    val point = points.getJSONArray(pointIndex)
                    GeoPoint(point.getDouble(0), point.getDouble(1))
                },
            )
        }
    }.getOrDefault(emptyList())
}
