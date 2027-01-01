package com.kcorena.gpsjoystick

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kcorena.gpsjoystick.data.GeocodingClient
import com.kcorena.gpsjoystick.data.PlaceSuggestions
import com.kcorena.gpsjoystick.data.looksLikeCoordinate
import kotlinx.coroutines.CancellationException
import com.kcorena.gpsjoystick.data.PlaceSearchResult
import com.kcorena.gpsjoystick.data.SavedLibraryRepository
import com.kcorena.gpsjoystick.data.LibraryImportSummary
import com.kcorena.gpsjoystick.data.DecodedLibraryBackup
import com.kcorena.gpsjoystick.data.SavedRoute
import com.kcorena.gpsjoystick.location.LocationPublishingService
import com.kcorena.gpsjoystick.location.RealLocationReader
import com.kcorena.gpsjoystick.location.VirtualLocationFingerprint
import com.kcorena.gpsjoystick.location.DeliveryStatus
import com.kcorena.gpsjoystick.location.DaemonSnapshot
import com.kcorena.gpsjoystick.domain.CoordinateParser
import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.domain.WalkPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NorthstarApplication
    val controller = app.controller
    val state = controller.state
    val deliveryStatus = app.deliveryStatus
    val activeRoute = app.activeRoute
    val walkPlan = app.walkPlan
    val walkStatus = app.walkStatus
    fun changePlan(plan: WalkPlan) = app.changePlan(plan)
    private val library = SavedLibraryRepository(app)
    private val geocoding = GeocodingClient(app)
    val savedPoints = library.points
    val savedRoutes = library.routes
    private val mutableSearchResults = MutableStateFlow<List<PlaceSearchResult>>(emptyList())
    val searchResults = mutableSearchResults.asStateFlow()
    private val mutableSearchMessage = MutableStateFlow<String?>(null)
    val searchMessage = mutableSearchMessage.asStateFlow()
    private val mutableRestoreStatus = MutableStateFlow<String?>(null)
    val restoreStatus = mutableRestoreStatus.asStateFlow()
    private val mutableMapFocusRequests = MutableSharedFlow<GeoPoint>(extraBufferCapacity = 1)
    val mapFocusRequests = mutableMapFocusRequests.asSharedFlow()
    private var searchJob: Job? = null
    private var restoreJob: Job? = null

    fun setSimulationEnabled(enabled: Boolean) {
        val intent = Intent(app, LocationPublishingService::class.java).apply {
            action = if (enabled) {
                LocationPublishingService.ACTION_START
            } else {
                LocationPublishingService.ACTION_STOP
            }
        }
        if (enabled) {
            controller.setSimulationEnabled(true)
            app.updateDeliveryStatus(DeliveryStatus.Starting)
            app.startForegroundService(intent)
        } else {
            if (activeRoute.value.isNotEmpty()) cancelRoute()
            app.startService(intent)
        }
    }

    fun beginVirtualSession() {
        if (!app.beginSessionInitialization()) return
        cancelRoute()
        controller.setRunning(false)
        controller.setSpeedMetersPerSecond(state.value.configuredSpeedMetersPerSecond)
        controller.setHorizontalAccuracyMeters(VirtualLocationFingerprint.CURRENT_ACCURACY_METERS)
        setSimulationEnabled(true)
    }

    fun selectPoint(point: GeoPoint): Boolean {
        cancelRoute()
        controller.setPoint(point)
        if (state.value.simulationEnabled) {
            app.daemonClient.reposition(point)
        } else {
            persistInactiveState()
        }
        return true
    }


    fun setBearing(value: Double) {
        if (activeRoute.value.isNotEmpty()) return
        controller.setBearing(value)
        persistInactiveState()
    }

    fun setSpeedMetersPerSecond(value: Double) {
        controller.setSpeedMetersPerSecond(value)
        persistInactiveState()
    }

    fun selectCoordinateText(value: String): String? {
        val point = CoordinateParser.parse(value) ?: return "请输入有效的纬度, 经度"
        selectPoint(point)
        return null
    }

    fun startRoute(waypoints: List<GeoPoint>, plan: WalkPlan = WalkPlan()) {
        if (waypoints.isEmpty()) return
        if (!state.value.simulationEnabled) setSimulationEnabled(true)
        app.startRoute(waypoints, plan)
    }

    fun toggleRoute() {
        if (activeRoute.value.isNotEmpty()) controller.toggleRunning()
    }

    fun cancelRoute() {
        app.cancelRoute()
    }

    private val suggestions = PlaceSuggestions(app)

    fun suggestPlaces(query: String) {
        clearSearchResults()
        if (query.isBlank()) return
        val coordinate = CoordinateParser.parse(query)
        if (coordinate != null) {
            mutableSearchResults.value = listOf(PlaceSearchResult(query, coordinate))
            return
        }
        val local = suggestions.matches(query, savedPoints.value)
        mutableSearchResults.value = local
        if (looksLikeCoordinate(query)) return
        searchJob = viewModelScope.launch {
            delay(220L)
            if (local.isEmpty()) mutableSearchMessage.value = "正在查找地点…"
            val addresses = try {
                suggestions.lookup(query)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            if (!isActive) return@launch
            val matches = (local + addresses).distinctBy { it.point }.take(6)
            mutableSearchResults.value = matches
            mutableSearchMessage.value = if (matches.isEmpty()) "暂无建议，可按搜索键查找" else null
        }
    }

    fun searchPlaces(query: String) {
        clearSearchResults()
        val coordinate = CoordinateParser.parse(query)
        if (coordinate != null) {
            mutableSearchResults.value = listOf(PlaceSearchResult(query, coordinate))
            mutableSearchMessage.value = null
            return
        }
        if (looksLikeCoordinate(query)) {
            mutableSearchMessage.value = "请输入有效的纬度和经度"
            return
        }
        mutableSearchMessage.value = "正在搜索…"
        searchJob = viewModelScope.launch {
            val response = withContext(Dispatchers.IO) { runCatching { geocoding.search(query) } }
            response
                .onSuccess { results ->
                    mutableSearchResults.value = results
                    mutableSearchMessage.value = if (results.isEmpty()) "没有找到结果" else null
                }
                .onFailure { error ->
                    mutableSearchResults.value = emptyList()
                    mutableSearchMessage.value = error.message ?: "地址搜索失败"
                }
        }
    }

    fun clearSearchResults() {
        searchJob?.cancel()
        mutableSearchResults.value = emptyList()
        mutableSearchMessage.value = null
    }

    fun savePoint(name: String, point: GeoPoint) = library.savePoint(name, point)
    fun saveRoute(name: String, points: List<GeoPoint>, plan: WalkPlan) = library.saveRoute(name, points, plan)
    fun renamePoint(id: String, name: String) = library.renamePoint(id, name)
    fun editRoute(id: String, name: String, plan: WalkPlan) = library.editRoute(id, name, plan)
    fun deletePoint(id: String) = library.deletePoint(id)
    fun deleteRoute(id: String) = library.deleteRoute(id)
    private val pendingImport = MutableStateFlow<DecodedLibraryBackup?>(null)
    val importPreview = pendingImport.asStateFlow()

    fun previewImport(decoded: DecodedLibraryBackup?) {
        pendingImport.value = decoded
    }

    fun importLibraryBackup(decoded: DecodedLibraryBackup): LibraryImportSummary = library.importBackup(decoded)
    fun exportLibraryBackup(format: com.kcorena.gpsjoystick.data.ExportFormat): ByteArray = library.exportBackup(format)

    fun useSavedRoute(saved: SavedRoute) {
        if (saved.points.isEmpty()) return
        selectPoint(saved.points.first())
        startRoute(saved.points.drop(1), saved.plan)
    }

    fun restoreToRealLocation() {
        if (restoreJob?.isActive == true) return
        restoreJob = viewModelScope.launch {
            val previous = state.value
            mutableRestoreStatus.value = "正在读取真实位置…"
            try {
                cancelRoute()
                controller.setRunning(false)
                setSimulationEnabled(false)
                withTimeout(8_000L) {
                    deliveryStatus.first { it is DeliveryStatus.Inactive }
                    while (
                        app.daemonStorage.pidFile.readText().trim().isNotEmpty() ||
                        app.publishingServiceRunning.value
                    ) {
                        delay(100L)
                    }
                }
                val realPoint = RealLocationReader(app).read()
                controller.setPoint(realPoint)
                setSimulationEnabled(true)
                mutableMapFocusRequests.emit(realPoint)
                mutableRestoreStatus.value = "已在真实位置恢复虚拟定位"
            } catch (error: Exception) {
                controller.setPoint(previous.point)
                if (!state.value.simulationEnabled) setSimulationEnabled(true)
                mutableRestoreStatus.value = "还原失败：${error.message ?: "无法读取真实位置"}"
            }
            delay(3_000L)
            mutableRestoreStatus.value = null
        }
    }

    private fun persistInactiveState() {
        val current = state.value
        if (current.simulationEnabled) return
        val appliedControlGeneration = app.daemonStorage
            .readSnapshot()
            ?.appliedControlGeneration
            ?: 0L
        app.daemonStorage.writeSnapshot(
            DaemonSnapshot.from(current, appliedControlGeneration),
        )
    }
}
