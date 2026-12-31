package com.kcorena.gpsjoystick

import android.app.Application
import com.kcorena.gpsjoystick.domain.LocationController
import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.location.DeliveryStatus
import com.kcorena.gpsjoystick.location.RootDaemonStorage
import com.kcorena.gpsjoystick.location.RootDaemonClient
import org.maplibre.android.MapLibre
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class NorthstarApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val daemonStorage by lazy { RootDaemonStorage(filesDir) }
    val daemonClient by lazy { RootDaemonClient(this) }
    @Volatile
    private var sessionInitialized = false

    val controller by lazy {
        val recovered = daemonStorage.readSnapshot()?.toLocationState()
        LocationController(
            scope = applicationScope,
            initialState = recovered ?: com.kcorena.gpsjoystick.domain.LocationState(
                point = com.kcorena.gpsjoystick.domain.GeoPoint(-36.8485, 174.7633),
                running = false,
                simulationEnabled = false,
            ),
        ).also {
            it.setExternalAuthority(recovered?.simulationEnabled == true)
            it.start()
        }
    }

    private val mutableDeliveryStatus = MutableStateFlow<DeliveryStatus>(DeliveryStatus.Inactive)
    val deliveryStatus = mutableDeliveryStatus.asStateFlow()
    private val mutablePublishingServiceRunning = MutableStateFlow(false)
    val publishingServiceRunning = mutablePublishingServiceRunning.asStateFlow()
    private val mutableOverlayVisible = MutableStateFlow(false)
    val overlayVisible = mutableOverlayVisible.asStateFlow()
    // Keep the system overlay out of foreground dialogs without stopping the service.
    internal val foregroundDialogs = MutableStateFlow(0)
    private val mutableActiveRoute = MutableStateFlow<List<GeoPoint>>(emptyList())
    val activeRoute = mutableActiveRoute.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
    }

    fun updateDeliveryStatus(status: DeliveryStatus) {
        mutableDeliveryStatus.value = status
    }

    fun updatePublishingServiceRunning(running: Boolean) {
        mutablePublishingServiceRunning.value = running
    }

    fun updateOverlayVisible(visible: Boolean) {
        mutableOverlayVisible.value = visible
    }

    private var routeId: Long? = null

    fun startRoute(waypoints: List<GeoPoint>) {
        routeId = daemonClient.startRoute(waypoints)
        mutableActiveRoute.value = listOf(controller.state.value.point) + waypoints
        controller.setRunning(true)
    }

    fun finishIfCurrent(completed: Long) {
        if (completed != 0L && completed == routeId) cancelRoute()
    }

    fun cancelRoute() {
        if (routeId != null) controller.setRunning(false)
        routeId = null
        mutableActiveRoute.value = emptyList()
        daemonClient.cancelRoute()
    }

    @Synchronized
    fun beginSessionInitialization(): Boolean {
        if (sessionInitialized) return false
        sessionInitialized = true
        return true
    }
}
