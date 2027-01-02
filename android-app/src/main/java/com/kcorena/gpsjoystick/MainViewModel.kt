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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private var searchJob: Job? = null

    fun setSimulationEnabled(enabled: Boolean) {
        if (deliveryStatus.value == DeliveryStatus.Stopping) return
        if (enabled && deliveryStatus.value is DeliveryStatus.StopFailed) return
        app.rememberMode(if (enabled) SessionMode.ON else SessionMode.STOPPING)
        val intent = Intent(app, LocationPublishingService::class.java).apply {
            action = if (enabled) {
                LocationPublishingService.ACTION_START
            } else {
                LocationPublishingService.ACTION_STOP
            }
        }
        if (enabled) {
            if (app.usesAndroid) controller.setExternalAuthority(true)
            controller.setSimulationEnabled(true)
            app.updateDeliveryStatus(DeliveryStatus.Starting)
            app.startForegroundService(intent)
        } else {
            app.updateDeliveryStatus(DeliveryStatus.Stopping)
            if (activeRoute.value.isNotEmpty()) cancelRoute()
            app.startService(intent)
        }
    }

    fun beginVirtualSession() {
        if (!app.beginSessionInitialization()) return
        when (app.sessionMode) {
            SessionMode.OFF -> return
            SessionMode.STOPPING -> { setSimulationEnabled(false); return }
            SessionMode.FAILED -> {
                app.updateDeliveryStatus(DeliveryStatus.StopFailed(R.string.last_stop))
                return
            }
            SessionMode.ON -> Unit
        }
        cancelRoute()
        controller.setRunning(false)
        controller.setSpeedMetersPerSecond(state.value.configuredSpeedMetersPerSecond)
        controller.setHorizontalAccuracyMeters(VirtualLocationFingerprint.CURRENT_ACCURACY_METERS)
        setSimulationEnabled(true)
    }

    fun startAtDevice(point: GeoPoint) {
        if (state.value.simulationEnabled || deliveryStatus.value == DeliveryStatus.Stopping) return
        controller.setRunning(false)
        controller.setHorizontalAccuracyMeters(VirtualLocationFingerprint.CURRENT_ACCURACY_METERS)
        selectPoint(point)
        setSimulationEnabled(true)
    }

    suspend fun beginDeviceLookup(deadline: Long): Boolean {
        controller.setRunning(false)
        cancelRoute()
        if (app.usesAndroid) app.requestedFix = deadline else app.daemonStorage.setFixDeadline(deadline)
        return withContext(Dispatchers.IO) {
            repeat(50) {
                if (deliveryStatus.value != DeliveryStatus.Publishing) return@withContext false
                val released = if (app.usesAndroid) app.releasedFix == deadline else app.daemonStorage.releasedFor(deadline)
                if (released) return@withContext true
                delay(80)
            }
            false
        }
    }

    fun endDeviceLookup() {
        if (app.usesAndroid) app.requestedFix = 0 else app.daemonStorage.setFixDeadline(0)
    }

    fun selectPoint(point: GeoPoint): Boolean {
        cancelRoute()
        controller.setPoint(point)
        if (state.value.simulationEnabled) {
            if (!app.usesAndroid) app.daemonClient.reposition(state.value)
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
        val point = CoordinateParser.parse(value) ?: return tr(R.string.coordinates)
        selectPoint(point)
        return null
    }

    fun startRoute(waypoints: List<GeoPoint>, plan: WalkPlan = WalkPlan()) {
        if (waypoints.isEmpty()) return
        if (!state.value.simulationEnabled || app.sessionMode != SessionMode.ON) return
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
            if (local.isEmpty()) mutableSearchMessage.value = tr(R.string.looking)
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
            mutableSearchMessage.value = if (matches.isEmpty()) tr(R.string.no_suggestions) else null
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
            mutableSearchMessage.value = tr(R.string.bad_coords)
            return
        }
        mutableSearchMessage.value = tr(R.string.searching)
        searchJob = viewModelScope.launch {
            val response = withContext(Dispatchers.IO) { runCatching { geocoding.search(query) } }
            response
                .onSuccess { results ->
                    mutableSearchResults.value = results
                    mutableSearchMessage.value = if (results.isEmpty()) tr(R.string.no_results) else null
                }
                .onFailure { error ->
                    mutableSearchResults.value = emptyList()
                    mutableSearchMessage.value = error.message ?: tr(R.string.search_failed)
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
        if (saved.points.size < 2 || !state.value.simulationEnabled || app.sessionMode != SessionMode.ON) return
        selectPoint(saved.points.first())
        startRoute(saved.points.drop(1), saved.plan)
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
