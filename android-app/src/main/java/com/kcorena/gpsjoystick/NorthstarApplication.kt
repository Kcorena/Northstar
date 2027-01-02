package com.kcorena.gpsjoystick

import android.app.Application
import android.os.SystemClock
import com.kcorena.gpsjoystick.domain.MovementEngine
import com.kcorena.gpsjoystick.domain.RouteWalk
import com.kcorena.gpsjoystick.location.LocationMode
import com.kcorena.gpsjoystick.location.initialLocationMode
import com.kcorena.gpsjoystick.location.MockProviders
import com.kcorena.gpsjoystick.location.AndroidProviderApi
import com.kcorena.gpsjoystick.location.toLocationSample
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
    private val selectedMode by lazy {
        val stored = preferences.getString("backend", null)
        // A stale OFF flag alone is not evidence that a user ran the old root service.
        val legacyRoot = stored == null && (sessionMode != SessionMode.OFF || daemonStorage.readSnapshot() != null)
        val mode = initialLocationMode(stored, legacyRoot)
        if (stored == null) preferences.edit()
            .putString("backend", mode.name)
            .putBoolean("setup_pending", !legacyRoot)
            .apply()
        MutableStateFlow(mode)
    }
    internal val locationMode by lazy { selectedMode.asStateFlow() }
    internal val usesAndroid get() = locationMode.value == LocationMode.ANDROID
    internal val needsModeSetup get() = preferences.getBoolean("setup_pending", false) && sessionMode == SessionMode.OFF

    internal fun finishModeSetup() {
        preferences.edit().putBoolean("setup_pending", false).apply()
    }

    @Volatile internal var requestedFix = 0L
    @Volatile internal var releasedFix = 0L
    internal val mockProviders by lazy {
        MockProviders(AndroidProviderApi(this), preferences.getStringSet("providers", null).orEmpty()) { names ->
            check(preferences.edit().putStringSet("providers", names).commit())
        }
    }

    internal fun chooseMode(mode: LocationMode) {
        if (controller.state.value.simulationEnabled || sessionMode != SessionMode.OFF) return
        if (deliveryStatus.value != DeliveryStatus.Inactive && deliveryStatus.value !is DeliveryStatus.Error) return
        if (!preferences.edit().putString("backend", mode.name).commit()) return
        selectedMode.value = mode
        updateDeliveryStatus(DeliveryStatus.Inactive)
    }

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
        // A local session cannot outlive the app process. Clean up without
        // republishing an old location on the next launch.
        if (usesAndroid && sessionMode == SessionMode.ON) rememberMode(SessionMode.STOPPING)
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
    private var localWalk: RouteWalk? = null

    // Advance on the main thread alongside input so a delayed tick cannot undo a teleport.
    internal fun advanceAndroidLocation(): com.kcorena.gpsjoystick.location.LocationSample {
        val state = controller.state.value
        val elapsed = SystemClock.elapsedRealtimeNanos()
        val wall = System.currentTimeMillis()
        val walk = localWalk
        val next = walk?.tick(state, walkPlan.value, elapsed, wall)
            ?: MovementEngine.advance(state, elapsed, wall)
        controller.applyAuthoritativeState(next, includeControls = true)
        if (walk != null) {
            if (walk.finished) cancelRoute() else mutableStatus.value = walk.status
        }
        return next.toLocationSample()
    }

    private val mutablePlan = MutableStateFlow(WalkPlan())
    val walkPlan = mutablePlan.asStateFlow()
    private val mutableStatus = MutableStateFlow(WalkStatus())
    val walkStatus = mutableStatus.asStateFlow()

    fun updateWalkStatus(id: Long, status: WalkStatus) {
        if (id == routeId) mutableStatus.value = status
    }

    fun changePlan(plan: WalkPlan) {
        if (activeRoute.value.isEmpty()) return
        routeId?.let { daemonClient.updatePlan(it, activeRoute.value, plan) }
        mutablePlan.value = plan
    }

    fun startRoute(waypoints: List<GeoPoint>, plan: WalkPlan) {
        val points = listOf(controller.state.value.point) + waypoints
        if (usesAndroid) localWalk = RouteWalk(points.first(), waypoints)
        else routeId = daemonClient.startRoute(points, plan)
        mutablePlan.value = plan
        mutableStatus.value = WalkStatus()
        mutableActiveRoute.value = points
        controller.setRunning(true)
    }

    fun finishIfCurrent(completed: Long) {
        if (completed != 0L && completed == routeId) cancelRoute()
    }

    fun cancelRoute() {
        if (activeRoute.value.isNotEmpty()) controller.setRunning(false)
        localWalk = null
        routeId = null
        mutablePlan.value = WalkPlan()
        mutableStatus.value = WalkStatus()
        mutableActiveRoute.value = emptyList()
        if (!usesAndroid) daemonClient.cancelRoute()
    }

    @Synchronized
    fun beginSessionInitialization(): Boolean {
        if (sessionInitialized) return false
        sessionInitialized = true
        return true
    }
}
