package com.kcorena.gpsjoystick

import android.app.Application
import com.kcorena.gpsjoystick.domain.WalkStatus
import com.kcorena.gpsjoystick.domain.LocationController
import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.domain.WalkPlan
import com.kcorena.gpsjoystick.location.DeliveryStatus
import com.kcorena.gpsjoystick.location.RootDaemonStorage
import com.kcorena.gpsjoystick.location.RootDaemonClient
import org.maplibre.android.MapLibre
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SessionMode { ON, STOPPING, OFF, FAILED }

class NorthstarApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val daemonStorage by lazy { RootDaemonStorage(filesDir) }
    val daemonClient by lazy { RootDaemonClient(this) }
    @Volatile
    private var sessionInitialized = false

    private val preferences by lazy { getSharedPreferences("location_session", MODE_PRIVATE) }
    val sessionMode: SessionMode
        get() = preferences.getString("mode", null)?.let(SessionMode::valueOf)
            ?: if (daemonStorage.readSnapshot()?.enabled == true) SessionMode.ON else SessionMode.OFF

    fun rememberMode(mode: SessionMode) {
        preferences.edit().putString("mode", mode.name).commit()
    }

    val controller by lazy {
        val recovered = daemonStorage.readSnapshot()?.toLocationState()?.let {
            if (sessionMode == SessionMode.ON) it else it.withSimulationEnabled(false)
        }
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
    private val mutableOverlayVisible = MutableStateFlow(false)
    val overlayVisible = mutableOverlayVisible.asStateFlow()
    // Keep the system overlay out of foreground dialogs without stopping the service.
    internal val foregroundDialogs = MutableStateFlow(0)
    private val mutableActiveRoute = MutableStateFlow<List<GeoPoint>>(emptyList())
    val activeRoute = mutableActiveRoute.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        AppLanguage.refresh(this)
        MapLibre.getInstance(this)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLanguage.refresh(this)
    }

    fun updateDeliveryStatus(status: DeliveryStatus) {
        mutableDeliveryStatus.value = status
    }

    fun updateOverlayVisible(visible: Boolean) {
        mutableOverlayVisible.value = visible
    }

    private var routeId: Long? = null

    private val mutablePlan = MutableStateFlow(WalkPlan())
    val walkPlan = mutablePlan.asStateFlow()
    private val mutableStatus = MutableStateFlow(WalkStatus())
    val walkStatus = mutableStatus.asStateFlow()

    fun updateWalkStatus(id: Long, status: WalkStatus) {
        if (id == routeId) mutableStatus.value = status
    }

    fun changePlan(plan: WalkPlan) {
        val id = routeId ?: return
        daemonClient.updatePlan(id, activeRoute.value, plan)
        mutablePlan.value = plan
    }

    fun startRoute(waypoints: List<GeoPoint>, plan: WalkPlan) {
        val points = listOf(controller.state.value.point) + waypoints
        routeId = daemonClient.startRoute(points, plan)
        mutablePlan.value = plan
        mutableStatus.value = WalkStatus()
        mutableActiveRoute.value = points
        controller.setRunning(true)
    }

    fun finishIfCurrent(completed: Long) {
        if (completed != 0L && completed == routeId) cancelRoute()
    }

    fun cancelRoute() {
        if (routeId != null) controller.setRunning(false)
        routeId = null
        mutablePlan.value = WalkPlan()
        mutableStatus.value = WalkStatus()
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
