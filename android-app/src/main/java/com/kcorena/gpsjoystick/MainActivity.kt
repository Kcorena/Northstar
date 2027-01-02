package com.kcorena.gpsjoystick

import android.animation.ValueAnimator
import androidx.core.animation.doOnEnd
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.kcorena.gpsjoystick.ui.NorthstarDialog
import com.kcorena.gpsjoystick.ui.Ink
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.core.graphics.toColorInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.domain.LocationState
import com.kcorena.gpsjoystick.data.PlaceSearchResult
import com.kcorena.gpsjoystick.data.LibraryImportSummary
import com.kcorena.gpsjoystick.data.LibraryBackupCodec
import com.kcorena.gpsjoystick.data.DecodedLibraryBackup
import com.kcorena.gpsjoystick.data.ExportFormat
import com.kcorena.gpsjoystick.data.SavedPoint
import com.kcorena.gpsjoystick.data.SavedRoute
import com.kcorena.gpsjoystick.location.DeliveryStatus
import com.kcorena.gpsjoystick.location.canMockLocation
import com.kcorena.gpsjoystick.ui.LocationModeDialog
import com.kcorena.gpsjoystick.location.DeviceLocator
import com.kcorena.gpsjoystick.location.DevicePosition
import com.kcorena.gpsjoystick.location.FIX_WINDOW_MS
import android.os.SystemClock
import androidx.lifecycle.withResumed
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import com.kcorena.gpsjoystick.location.LocationPublishingService
import com.kcorena.gpsjoystick.ui.NorthstarTheme
import com.kcorena.gpsjoystick.ui.PointActionPanel
import com.kcorena.gpsjoystick.ui.SavedRoutePanel
import com.kcorena.gpsjoystick.ui.selectionPin
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import com.kcorena.gpsjoystick.ui.RouteActionDialog
import com.kcorena.gpsjoystick.ui.WalkPlanDialog
import com.kcorena.gpsjoystick.ui.label
import com.kcorena.gpsjoystick.domain.WalkPlan
import com.kcorena.gpsjoystick.domain.WalkStatus
import com.kcorena.gpsjoystick.ui.MultiPointBar
import com.kcorena.gpsjoystick.ui.MapUtilityButtons
import com.kcorena.gpsjoystick.ui.PlaceSearch
import com.kcorena.gpsjoystick.ui.StatusCard
import androidx.compose.ui.zIndex
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import com.kcorena.gpsjoystick.ui.HeadingView
import com.kcorena.gpsjoystick.ui.GrowingPin
import com.kcorena.gpsjoystick.domain.searchDuration
import com.kcorena.gpsjoystick.domain.CameraStep
import com.kcorena.gpsjoystick.domain.cameraStep
import com.kcorena.gpsjoystick.domain.mapBottomInset
import com.kcorena.gpsjoystick.domain.mapFocusY
import com.kcorena.gpsjoystick.domain.teleportZoom
import com.kcorena.gpsjoystick.domain.MAX_MAP_ZOOM
import com.kcorena.gpsjoystick.domain.visibleRoute
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private lateinit var mapView: MapView
    private var map: MapLibreMap? = null
    private lateinit var heading: HeadingView
    private var lastDisplay: LocationState? = null
    private val locator by lazy { DeviceLocator(this) }
    private var device by mutableStateOf(DevicePosition())
    private var requestPermissionOnStop = false
    private var centerOnFix = true
    private var animateDeviceReturn = false
    private var refineDeviceCenter = false
    private var showLocationMode by mutableStateOf(false)
    private var locating by mutableStateOf(false)
    private var lookup: Job? = null
    private var afterPermission: (() -> Unit)? = null
    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        val next = afterPermission
        afterPermission = null
        if (next != null && locator.permitted()) {
            lifecycleScope.launch {
                lifecycle.withResumed { next() }
            }
        } else if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) showDevice()
    }

    private fun inDeviceMode() = !viewModel.state.value.simulationEnabled &&
        viewModel.deliveryStatus.value == DeliveryStatus.Inactive

    private fun returnToDevice() {
        lookup?.cancel()
        endLanding()
        map?.cancelTransitions()
        animateDeviceReturn = true
        refineDeviceCenter = false
        pendingMapPoint = null
        centerOnFix = true
        requestPermissionOnStop = true
        if (inDeviceMode()) showDevice()
        else viewModel.setSimulationEnabled(false)
    }

    private fun showDevice() {
        if (!inDeviceMode()) return
        val prompt = requestPermissionOnStop
        requestPermissionOnStop = false
        if (prompt && !locator.permitted()) {
            locationPermission.launch(arrayOf(
                android.Manifest.permission.ACCESS_COARSE_LOCATION,
                android.Manifest.permission.ACCESS_FINE_LOCATION,
            ))
            return
        }
        locator.listen(viewModel.state.value.point) { fix ->
            if (inDeviceMode()) {
                device = fix
                updateMapMarker(viewModel.state.value)
            }
        }
    }

    private fun usePhonePosition(reset: Boolean, afterStart: () -> Unit = {}) {
        if (locating || reset != viewModel.state.value.simulationEnabled) return
        if (reset && viewModel.deliveryStatus.value != DeliveryStatus.Publishing) return
        if (!reset && (application as NorthstarApplication).usesAndroid && !canMockLocation()) {
            showLocationMode = true
            return
        }
        if (!locator.permitted()) {
            afterPermission = { usePhonePosition(reset, afterStart) }
            locationPermission.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION,
                android.Manifest.permission.ACCESS_FINE_LOCATION))
            return
        }
        if (!locator.available()) {
            Toast.makeText(this, tr(R.string.enable_location), Toast.LENGTH_SHORT).show()
            return
        }
        val previous = viewModel.state.value.point
        val deadline = SystemClock.elapsedRealtime() + FIX_WINDOW_MS
        lookup = lifecycleScope.launch {
            locating = true
            try {
                if (reset && !viewModel.beginDeviceLookup(deadline)) {
                    Toast.makeText(this@MainActivity, tr(R.string.source_wait), Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val current = if (reset) null else device.currentPoint(SystemClock.elapsedRealtime())
                val origin = current ?: DeviceLocator(this@MainActivity).acquire(previous)
                if (origin == null || SystemClock.elapsedRealtime() >= deadline) {
                    Toast.makeText(this@MainActivity, tr(R.string.signal_wait), Toast.LENGTH_SHORT).show()
                    return@launch
                }
                if (reset) {
                    if (viewModel.deliveryStatus.value != DeliveryStatus.Publishing) return@launch
                    map?.cancelTransitions()
                    pendingMapPoint = null
                    pin(null)
                    setTracking(false)
                    viewModel.controller.setRunning(false)
                    // Prevent the state collector from snapping ahead of the flight.
                    lastDisplay = viewModel.state.value.copy(point = origin, running = false)
                    viewModel.selectPoint(origin)
                    travelTo(origin, mapBottomInset(mapView.height), zoom = 16.0)
                } else {
                    locator.clear()
                    device = DevicePosition()
                    requestPermissionOnStop = false
                    centerOnFix = true
                    animateDeviceReturn = false
                    refineDeviceCenter = false
                    lastDisplay = null
                    viewModel.startAtDevice(origin)
                    afterStart()
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                Toast.makeText(this@MainActivity, tr(R.string.unavailable), Toast.LENGTH_SHORT).show()
            } finally {
                if (reset) runCatching { viewModel.endDeviceLookup() }.onFailure {
                    Toast.makeText(this@MainActivity, tr(R.string.restoring), Toast.LENGTH_SHORT).show()
                }
                locating = false
            }
        }
    }
    private var tracking = false
    private var routeSource: GeoJsonSource? = null
    private var pendingMapPoint by mutableStateOf<GeoPoint?>(null)
    private lateinit var marker: GrowingPin
    private var pinnedPoint by mutableStateOf<GeoPoint?>(null)
    private var selectionId = 0L
    private var landing: GeoPoint? = null
    private var collapse: ValueAnimator? = null

    private fun pin(point: GeoPoint?) {
        endLanding()
        selectionId++
        pinnedPoint = point
        marker.hidePin()
    }

    private fun previewPoint(point: GeoPoint, search: Boolean) {
        centerOnFix = false
        refineDeviceCenter = false
        pin(point)
        val id = selectionId
        pendingMapPoint = point
        setTracking(false)
        map?.cancelTransitions()
        positionHeading()
        if (search) {
            travelTo(point, mapBottomInset(mapView.height)) { arrived ->
                if (id == selectionId && !isDestroyed) {
                    positionHeading()
                    marker.reveal(animate = arrived)
                }
            }
        } else marker.reveal(animate = true)
    }

    private fun focusPin(point: GeoPoint) {
        val ready = map ?: return
        selectionId++
        pendingMapPoint = point
        setTracking(false)
        ready.cancelTransitions()
        jumpTo(LatLng(point.latitude, point.longitude), ready.cameraPosition.zoom)
        marker.reveal(animate = false)
    }

    private fun cameraAt(target: LatLng, zoom: Double, bottom: Double = mapBottomInset(mapView.height)) =
        CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder().target(target).zoom(zoom)
                .padding(doubleArrayOf(0.0, 0.0, 0.0, bottom)).bearing(0.0).tilt(0.0).build(),
        )

    private fun travelTo(point: GeoPoint, padding: Double, zoom: Double = 15.5, done: (Boolean) -> Unit = {}) {
        val ready = map ?: return done(false)
        val target = LatLng(point.latitude, point.longitude)
        val update = cameraAt(target, zoom, padding)
        if (!ValueAnimator.areAnimatorsEnabled()) {
            ready.moveCamera(update)
            done(true)
            return
        }
        val distance = ready.cameraPosition.target?.distanceTo(target) ?: 0.0
        val duration = searchDuration(distance)
        val callback = object : MapLibreMap.CancelableCallback {
            override fun onFinish() = done(true)
            override fun onCancel() = done(false)
        }
        if (distance < 900.0) ready.easeCamera(update, duration, callback)
        else ready.animateCamera(update, duration, callback)
    }

    private fun endLanding() {
        if (landing == null) return
        landing = null
        selectionId++
        collapse?.apply {
            removeAllListeners()
            cancel()
        }
        collapse = null
        map?.cancelTransitions()
        marker.hidePin()
        heading.alpha = 1f
        lastDisplay = viewModel.state.value
        positionHeading()
    }

    private fun teleport(point: GeoPoint) {
        val ready = map ?: return
        val id = ++selectionId
        ready.cancelTransitions()
        val target = LatLng(point.latitude, point.longitude)
        val tip = ready.projection.toScreenLocation(target)
        val zoom = ready.cameraPosition.zoom
        val zooms = teleportZoom(zoom, ready.maxZoomLevel)

        // Commit immediately. Only the presentation waits for the camera.
        landing = point
        pinnedPoint = null
        pendingMapPoint = null
        setTracking(false)
        heading.alpha = 0f
        marker.reveal(animate = false)
        positionHeading()
        viewModel.selectPoint(point)

        fun finish() {
            if (selectionId != id) return
            endLanding()
            if (viewModel.state.value.running) centerCurrent()
        }
        fun moveTo(zoomLevel: Double, millis: Int, next: () -> Unit) {
            ready.easeCamera(cameraAt(target, zoomLevel), millis, object : MapLibreMap.CancelableCallback {
                override fun onFinish() { if (selectionId == id) next() }
                override fun onCancel() { if (selectionId == id) endLanding() }
            })
        }
        fun foldPin() {
            collapse = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 340L
                addUpdateListener {
                    val progress = it.animatedValue as Float
                    marker.fold(progress)
                    heading.alpha = ((progress - .72f) / .28f).coerceIn(0f, 1f)
                }
                doOnEnd {
                    collapse = null
                    marker.hidePin()
                    heading.alpha = 1f
                    moveTo(zooms.finish, 480, ::finish)
                }
                start()
            }
        }
        if (!ValueAnimator.areAnimatorsEnabled()) {
            jumpTo(target, zooms.finish)
            finish()
        } else if (zooms.approach == zoom && kotlin.math.abs(tip.x - mapView.width / 2f) < 1f &&
            kotlin.math.abs(tip.y - mapFocusY(mapView.height)) < 1f) {
            foldPin()
        } else {
            moveTo(zooms.approach, 360, ::foldPin)
        }
    }

    private var multiPointDraft by mutableStateOf<List<GeoPoint>>(emptyList())
    private var showLibrary by mutableStateOf(false)
    private var routePreview by mutableStateOf<SavedRoute?>(null)
    private var beforePreview: CameraPosition? = null
    private var previewSpace = 0

    // Browsing a favorite only replaces the drawing. Leave the current walk,
    // draft waypoints and pin intact until the user confirms a new route.
    private fun previewSavedRoute(saved: SavedRoute) {
        if (saved.points.size < 2) {
            Toast.makeText(this, tr(R.string.min_points), Toast.LENGTH_SHORT).show()
            return
        }
        endLanding()
        routePreview = saved
        previewSpace = 0
        selectionId++
        marker.hidePin()
        map?.cancelTransitions()
        beforePreview = map?.cameraPosition
        setTracking(false)
        positionHeading()
        updateRouteOverlay(viewModel.activeRoute.value)
    }

    private fun fitPreview() {
        val saved = routePreview ?: return
        val ready = map ?: return
        if (routeSource == null || previewSpace <= 0 || mapView.width == 0 || mapView.height == 0) return
        val density = resources.displayMetrics.density
        val space = previewSpace.coerceAtMost(mapView.height)
        val side = minOf((40 * density).toInt(), mapView.width / 5)
        val top = minOf((86 * density).toInt(), space / 3)
        val bottom = mapView.height - space + minOf((34 * density).toInt(), space / 5)
        val coords = saved.points.map { LatLng(it.latitude, it.longitude) }
        val bounds = LatLngBounds.Builder().includes(coords).build()
        val camera = if (coords.all { it == coords.first() }) null else
            ready.getCameraForLatLngBounds(bounds, intArrayOf(side, top, side, bottom), 0.0, 0.0)
        val target = camera ?: CameraPosition.Builder().target(coords.first()).zoom(16.0)
            .padding(doubleArrayOf(0.0, top.toDouble(), 0.0, bottom.toDouble())).build()
        val update = CameraUpdateFactory.newCameraPosition(target)
        ready.cancelTransitions()
        if (ValueAnimator.areAnimatorsEnabled()) ready.easeCamera(update, 450)
        else ready.moveCamera(update)
    }

    private fun closePreview(backToLibrary: Boolean) {
        routePreview = null
        map?.cancelTransitions()
        beforePreview?.let { map?.moveCamera(CameraUpdateFactory.newCameraPosition(it)) }
        beforePreview = null
        if (pinnedPoint != null) marker.reveal(animate = false)
        updateRouteOverlay(viewModel.activeRoute.value)
        updateMapMarker(viewModel.state.value)
        showLibrary = backToLibrary
    }

    private var pendingRouteAction by mutableStateOf<List<GeoPoint>?>(null)
    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (Settings.canDrawOverlays(this)) setOverlayVisible(true)
    }
    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val size = input.read(buffer)
                            if (size < 0) break
                            require(out.size() + size <= 16 * 1024 * 1024) { tr(R.string.too_large) }
                            out.write(buffer, 0, size)
                        }
                        out.toByteArray()
                    }
                        ?: error(tr(R.string.read_error))
                    LibraryBackupCodec.decode(bytes)
                }
            }
            result.onSuccess(viewModel::previewImport).onFailure {
                Toast.makeText(this@MainActivity, tr(R.string.read_failed, it.message ?: tr(R.string.invalid_file)), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun confirmImport(decoded: DecodedLibraryBackup) {
        viewModel.previewImport(null)
        lifecycleScope.launch {
            val message = runCatching {
                withContext(Dispatchers.IO) { viewModel.importLibraryBackup(decoded) }
            }.fold(
                onSuccess = { it.displayMessage() },
                onFailure = { tr(R.string.import_failed, it.message ?: tr(R.string.invalid_file)) },
            )
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
        }
    }
    private val exportLaunchers = ExportFormat.entries.associateWith { format ->
        registerForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) { uri ->
            if (uri != null) writeLibrary(uri, format)
        }
    }

    private fun writeLibrary(uri: android.net.Uri, format: ExportFormat) {
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = viewModel.exportLibraryBackup(format)
                    contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                        ?: error(tr(R.string.write_error))
                }
            }
            Toast.makeText(
                this@MainActivity,
                result.fold(onSuccess = { tr(R.string.export_ok, tr(format.label)) }, onFailure = { tr(R.string.export_failed, it.message ?: tr(R.string.invalid_file)) }),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        marker = GrowingPin(this)
        savedInstanceState?.getDoubleArray("pin")?.let { pinnedPoint = GeoPoint(it[0], it[1]) }
        viewModel.beginVirtualSession()
        showLocationMode = savedInstanceState?.getBoolean("show_location_mode")
            ?: (application as NorthstarApplication).needsModeSetup
        mapView = MapView(this).also { it.onCreate(savedInstanceState) }
        heading = HeadingView(this)
        val side = (140 * resources.displayMetrics.density).toInt()
        mapView.addView(heading, FrameLayout.LayoutParams(side, side, android.view.Gravity.CENTER))
        mapView.addView(marker, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.LEFT or android.view.Gravity.TOP,
        ))
        configureMap()

        val root = FrameLayout(this)
        val composeView = ComposeView(this).apply {
            setContent {
                NorthstarTheme {
                    if (showLocationMode) LocationModeDialog {
                        (application as NorthstarApplication).finishModeSetup()
                        showLocationMode = false
                    }
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val deliveryStatus by viewModel.deliveryStatus.collectAsStateWithLifecycle()
                    val activeRoute by viewModel.activeRoute.collectAsStateWithLifecycle()
                    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
                    val searchMessage by viewModel.searchMessage.collectAsStateWithLifecycle()
                    val savedPoints by viewModel.savedPoints.collectAsStateWithLifecycle()
                    val savedRoutes by viewModel.savedRoutes.collectAsStateWithLifecycle()
                    val overlayVisible by (application as NorthstarApplication).overlayVisible
                        .collectAsStateWithLifecycle()
                    NorthstarScreen(
                        mapView = mapView,
                        state = state,
                        deliveryStatus = deliveryStatus,
                        device = device,
                        onDevice = ::returnToDevice,
                        locating = locating,
                        onResetOrigin = { usePhonePosition(true) },
                        onStartAtDevice = { next -> usePhonePosition(false, next) },
                        pendingMapPoint = pendingMapPoint,
                        pinnedPoint = pinnedPoint,
                        onToggleRoute = viewModel::toggleRoute,
                        onEndRoute = viewModel::cancelRoute,
                        multiPointDraft = multiPointDraft,
                        showLibrary = showLibrary,
                        preview = routePreview,
                        onPreviewRoute = ::previewSavedRoute,
                        onClosePreview = ::closePreview,
                        onMapSpace = { height ->
                            if (previewSpace != height) {
                                previewSpace = height
                                fitPreview()
                            }
                        },
                        onFitPreview = ::fitPreview,
                        pendingRouteAction = pendingRouteAction,
                        activeRoute = activeRoute,
                        walkPlan = viewModel.walkPlan.collectAsStateWithLifecycle().value,
                        walkStatus = viewModel.walkStatus.collectAsStateWithLifecycle().value,
                        onPlan = viewModel::changePlan,
                        searchResults = searchResults,
                        searchMessage = searchMessage,
                        savedPoints = savedPoints,
                        savedRoutes = savedRoutes,
                        overlayVisible = overlayVisible,
                        onSpeedChanged = viewModel::setSpeedMetersPerSecond,
                        onSimulationEnabledChanged = { enabled ->
                            if (enabled) usePhonePosition(false) else returnToDevice()
                        },
                        onSearch = viewModel::searchPlaces,
                        onSuggest = viewModel::suggestPlaces,
                        onClear = viewModel::clearSearchResults,
                        onSearchResult = { result ->
                            if (multiPointDraft.isNotEmpty()) {
                                multiPointDraft = multiPointDraft + result.point
                                updateRouteOverlay(multiPointDraft)
                                travelTo(result.point, 0.0)
                            } else previewPoint(result.point, search = true)
                            viewModel.clearSearchResults()
                        },
                        onDismissPoint = {
                            pendingMapPoint = null
                            updateMapMarker(viewModel.state.value)
                        },
                        onTeleport = ::teleport,
                        onStartDirectRoute = { point ->
                            pin(null)
                            pendingMapPoint = null
                            viewModel.startRoute(listOf(point))
                            centerCurrent()
                        },
                        onBeginMultiPoint = { point ->
                            val origin = if (state.simulationEnabled) state.point else device.currentPoint(SystemClock.elapsedRealtime())
                            if (origin == null) {
                                Toast.makeText(this@MainActivity, tr(R.string.get_location), Toast.LENGTH_SHORT).show()
                            } else {
                                pin(null)
                                viewModel.cancelRoute()
                                multiPointDraft = listOf(origin, point)
                                updateRouteOverlay(multiPointDraft)
                                pendingMapPoint = null
                            }
                        },
                        onSavePoint = viewModel::savePoint,
                        onMultiStart = {
                            val waypoints = multiPointDraft.drop(1)
                            multiPointDraft = emptyList()
                            viewModel.startRoute(waypoints)
                            centerCurrent()
                        },
                        onMultiSave = viewModel::saveRoute,
                        onMultiUndo = {
                            if (multiPointDraft.size > 2) {
                                multiPointDraft = multiPointDraft.dropLast(1)
                                updateRouteOverlay(multiPointDraft)
                            }
                        },
                        onMultiCancel = {
                            multiPointDraft = emptyList()
                            updateRouteOverlay(activeRoute)
                        },
                        onOpenLibrary = { showLibrary = true },
                        onCloseLibrary = { showLibrary = false },
                        onUseSavedPoint = { saved ->
                            if (multiPointDraft.isNotEmpty()) {
                                multiPointDraft = multiPointDraft + saved.point
                                updateRouteOverlay(multiPointDraft)
                                travelTo(saved.point, 0.0)
                            } else previewPoint(saved.point, search = true)
                        },
                        onUseSavedRoute = start@{ saved ->
                            if (routePreview !== saved) return@start
                            routePreview = null
                            beforePreview = null
                            map?.cancelTransitions()
                            pin(null)
                            pendingMapPoint = null
                            multiPointDraft = emptyList()
                            viewModel.useSavedRoute(saved)
                            updateRouteOverlay(viewModel.activeRoute.value)
                            centerCurrent()
                        },
                        onRenamePoint = viewModel::renamePoint,
                        onEditRoute = viewModel::editRoute,
                        onDeletePoint = viewModel::deletePoint,
                        onDeleteRoute = viewModel::deleteRoute,
                        onImportBackup = {
                            // Providers can label GPX and KML as XML, text or binary. Detect the format from the contents.
                            importBackupLauncher.launch(arrayOf("*/*"))
                        },
                        onExportBackup = { format ->
                            exportLaunchers.getValue(format).launch("Northstar-${LocalDate.now()}.${format.extension}")
                        },
                        onFocusPin = ::focusPin,
                        onFocusCurrent = { pendingMapPoint = null; centerCurrent() },
                        onToggleOverlay = ::toggleOverlay,
                        onDismissRouteAction = { pendingRouteAction = null },
                    )
                    val preview by viewModel.importPreview.collectAsStateWithLifecycle()
                    preview?.let { file ->
                        NorthstarDialog(
                            R.drawable.ic_import, tr(R.string.import_title), { viewModel.previewImport(null) },
                            tr(R.string.import_confirm), { confirmImport(file) },
                        ) {
                            Text(tr(file.source.label), color = Ink)
                            Text(tr(R.string.counts, file.points.size, file.routes.size))
                            Text(tr(R.string.import_hint))
                        }
                    }
                }
            }
        }
        root.addView(
            composeView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        setContentView(root)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    viewModel.deliveryStatus.collect { status ->
                        locator.clear()
                        device = DevicePosition()
                        if (status == DeliveryStatus.Inactive && inDeviceMode()) showDevice()
                        else updateMapMarker(viewModel.state.value)
                    }
                } finally {
                    locator.clear()
                    device = DevicePosition()
                    if (!viewModel.state.value.simulationEnabled) heading.visibility = android.view.View.INVISIBLE
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.state.collect(::updateMapMarker)
                }
                launch {
                    viewModel.activeRoute.collect(::updateRouteOverlay)
                }
            }
        }
    }

    private fun LibraryImportSummary.displayMessage(): String {
        return buildString {
            append(tr(R.string.added, tr(R.string.counts, addedPoints, addedRoutes)))
            if (skippedDuplicates > 0) append(tr(R.string.skipped, skippedDuplicates))
            if (ignoredHistoryCount > 0) append(tr(R.string.ignored, ignoredHistoryCount))
        }
    }

    private fun toggleOverlay() {
        val app = application as NorthstarApplication
        if (app.overlayVisible.value) {
            setOverlayVisible(false)
        } else if (Settings.canDrawOverlays(this)) {
            setOverlayVisible(true)
        } else {
            overlayPermissionLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    "package:$packageName".toUri(),
                ),
            )
        }
    }

    private fun setOverlayVisible(visible: Boolean) {
        if (!viewModel.state.value.simulationEnabled) return
        startForegroundService(
            Intent(this, LocationPublishingService::class.java).apply {
                action = if (visible) {
                    LocationPublishingService.ACTION_SHOW_OVERLAY
                } else {
                    LocationPublishingService.ACTION_HIDE_OVERLAY
                }
            },
        )
    }

    private fun configureMap() {
        mapView.getMapAsync { readyMap ->
            map = readyMap
            readyMap.setMaxZoomPreference(MAX_MAP_ZOOM)
            readyMap.uiSettings.isRotateGesturesEnabled = false
            readyMap.uiSettings.isTiltGesturesEnabled = false
            readyMap.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                    endLanding()
                    centerOnFix = false
                    refineDeviceCenter = false
                }
            }
            readyMap.addOnCameraMoveListener { positionHeading() }
            readyMap.addOnCameraIdleListener { positionHeading() }
            mapView.addOnLayoutChangeListener { _, _, _, right, bottom, _, _, oldRight, oldBottom ->
                if (tracking && (right != oldRight || bottom != oldBottom)) centerCurrent()
                positionHeading()
            }
            readyMap.addOnMapClickListener { coordinate ->
                if (routePreview != null || locating) return@addOnMapClickListener true
                val point = GeoPoint(coordinate.latitude, coordinate.longitude)
                if (multiPointDraft.isNotEmpty()) {
                    multiPointDraft = multiPointDraft + point
                    updateRouteOverlay(multiPointDraft)
                } else {
                    val hit = readyMap.queryRenderedFeatures(
                        readyMap.projection.toScreenLocation(coordinate),
                        RouteHitLayerId,
                        RouteLayerId,
                        RoutePointLayerId,
                    ).isNotEmpty()
                    val activeRoute = (application as NorthstarApplication).activeRoute.value
                    if (hit && activeRoute.size >= 2) {
                        pendingRouteAction = activeRoute
                    } else {
                        previewPoint(point, search = false)
                    }
                }
                true
            }
            readyMap.setStyle(MapStyleUrl) { style ->
                // Keep the basemap quiet while separating parks, woodland and water.
                for ((id, color) in mapOf("water" to "#AED9DB", "park" to "#D1E8D5", "landcover_wood" to "#BFDDC6")) {
                    (style.getLayer(id) as? FillLayer)?.setProperties(fillColor(color))
                }
                routeSource = GeoJsonSource(RouteSourceId).also(style::addSource)
                style.addLayer(
                    LineLayer(RouteHitLayerId, RouteSourceId).withProperties(
                        lineColor("#08785F"),
                        lineOpacity(0.01f),
                        lineWidth(24f),
                    ),
                )
                style.addLayer(
                    LineLayer("route-underlay", RouteSourceId).withProperties(
                        lineColor("#FAFFFC"), lineOpacity(.95f), lineWidth(8f), lineJoin("round"), lineCap("round"),
                    ),
                )
                style.addLayer(
                    LineLayer(RouteLayerId, RouteSourceId).withProperties(
                        lineColor("#066553"), lineWidth(5f), lineJoin("round"), lineCap("round"),
                    ),
                )
                style.addLayer(
                    LineLayer("route-ticks", RouteSourceId).withProperties(
                        lineColor("#C7F7E4"), lineWidth(1.8f), lineOpacity(.95f),
                        lineDasharray(arrayOf(2f, 6f)), lineJoin("round"), lineCap("round"),
                    ),
                )
                style.addLayer(
                    CircleLayer(RoutePointLayerId, RouteSourceId).withProperties(
                        circleRadius(5f),
                        circleColor("#FFFFFF".toColorInt()),
                        circleStrokeColor("#08785F".toColorInt()),
                        circleStrokeWidth(2f),
                    ),
                )
                style.addImage("route-flag", selectionPin(resources, destination = true))
                style.addLayer(
                    CircleLayer("route-origin", RouteSourceId)
                        .withFilter(Expression.has("origin"))
                        .withProperties(circleRadius(6f), circleColor("#066553".toColorInt()),
                            circleStrokeColor("#FFFFFF".toColorInt()), circleStrokeWidth(2f)),
                )
                style.addLayer(
                    SymbolLayer("route-destination", RouteSourceId)
                        .withFilter(Expression.has("destination"))
                        .withProperties(
                            iconImage("route-flag"), iconAnchor("bottom"),
                            iconAllowOverlap(true), iconIgnorePlacement(true),
                        ),
                )
                updateRouteOverlay(viewModel.activeRoute.value)
                fitPreview()
                if (pinnedPoint != null && selectionId == 0L) marker.reveal(animate = false)
                updateMapMarker(viewModel.state.value)
            }
        }
    }

    private fun setTracking(enabled: Boolean) {
        val ready = map ?: return
        if (!tracking && !enabled) return
        tracking = enabled
        ready.uiSettings.isScrollGesturesEnabled = !enabled
        ready.uiSettings.focalPoint = if (enabled) android.graphics.PointF(mapView.width / 2f, mapFocusY(mapView.height)) else null
    }

    private fun positionHeading() {
        val ready = map ?: return
        (landing ?: pinnedPoint)?.let { point ->
            val screen = ready.projection.toScreenLocation(LatLng(point.latitude, point.longitude))
            marker.anchor(screen.x, screen.y)
        }
        if (tracking) {
            heading.translationX = 0f
            heading.translationY = mapFocusY(mapView.height) - mapView.height / 2f
        } else {
            val point = landing ?: if (inDeviceMode()) device.point ?: return else viewModel.state.value.point
            val screen = ready.projection.toScreenLocation(LatLng(point.latitude, point.longitude))
            heading.translationX = screen.x - mapView.width / 2f
            heading.translationY = screen.y - mapView.height / 2f
        }
    }

    private fun updateMapMarker(state: LocationState) {
        val ready = map ?: return
        if (routeSource == null) return
        if (!state.simulationEnabled || viewModel.deliveryStatus.value == DeliveryStatus.Stopping) {
            setTracking(false)
            lastDisplay = null
            val fix = device.point.takeIf { inDeviceMode() }
            if (fix == null) {
                heading.visibility = android.view.View.INVISIBLE
            } else {
                heading.display(true, device.bearing)
                val refine = refineDeviceCenter && device.preciseSource
                if ((centerOnFix || refine) && pendingMapPoint == null && multiPointDraft.isEmpty() && routePreview == null) {
                    centerOnFix = false
                    refineDeviceCenter = !device.preciseSource
                    if (animateDeviceReturn || refine) {
                        animateDeviceReturn = false
                        travelTo(fix, mapBottomInset(mapView.height), zoom = 16.0)
                    } else {
                        jumpTo(LatLng(fix.latitude, fix.longitude), 16.0)
                    }
                }
            }
            positionHeading()
            return
        }
        if (landing != null) {
            heading.rotation = state.bearingDegrees.toFloat()
            return
        }
        val browsing = routePreview != null || pendingMapPoint != null || multiPointDraft.isNotEmpty()
        val step = cameraStep(lastDisplay, state, browsing, tracking)
        heading.display(false, state.bearingDegrees.toFloat())
        when (step) {
            CameraStep.BROWSE -> setTracking(false)
            CameraStep.CENTER -> centerCurrent()
            CameraStep.TRACK -> {
                val target = LatLng(state.point.latitude, state.point.longitude)
                ready.easeCamera(cameraAt(target, ready.cameraPosition.zoom), 200, false)
            }
            CameraStep.HOLD -> Unit
        }
        lastDisplay = state
        positionHeading()
    }

    private fun centerCurrent() {
        endLanding()
        val state = viewModel.state.value
        val ready = map ?: return
        setTracking(state.running && pendingMapPoint == null && multiPointDraft.isEmpty())
        val zoom = if (lastDisplay == null) 16.0 else ready.cameraPosition.zoom
        jumpTo(LatLng(state.point.latitude, state.point.longitude), zoom)
    }

    private fun jumpTo(target: LatLng, zoom: Double) {
        val ready = map ?: return
        ready.moveCamera(cameraAt(target, zoom))
        positionHeading()
    }

    private fun updateRouteOverlay(points: List<GeoPoint>) {
        val displayPoints = visibleRoute(routePreview?.points, multiPointDraft, points)
        if (displayPoints.size < 2) {
            routeSource?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            return
        }
        val coordinates = displayPoints.map { Point.fromLngLat(it.longitude, it.latitude) }
        val features = mutableListOf(Feature.fromGeometry(LineString.fromLngLats(coordinates)))
        features += coordinates.mapIndexed { index, coordinate ->
            Feature.fromGeometry(coordinate).apply {
                if (index == 0 && routePreview != null) addBooleanProperty("origin", true)
                if (index == coordinates.lastIndex) addBooleanProperty("destination", true)
            }
        }
        routeSource?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    override fun onStart() {
        super.onStart()
        mapView.onStart()
    }

    override fun onResume() {
        super.onResume()
        AppLanguage.refresh(this)
        mapView.onResume()
    }

    override fun onPause() {
        lookup?.cancel()
        mapView.onPause()
        super.onPause()
    }

    override fun onStop() {
        endLanding()
        mapView.onStop()
        super.onStop()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        mapView.onLowMemory()
    }

    override fun onDestroy() {
        endLanding()
        selectionId++
        map?.cancelTransitions()
        mapView.onDestroy()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("show_location_mode", showLocationMode)
        pinnedPoint?.let { outState.putDoubleArray("pin", doubleArrayOf(it.latitude, it.longitude)) }
        mapView.onSaveInstanceState(outState)
    }

    private companion object {
        const val MapStyleUrl = "https://tiles.openfreemap.org/styles/positron"
        const val RouteSourceId = "northstar-route-source"
        const val RouteLayerId = "northstar-route-layer"
        const val RoutePointLayerId = "northstar-route-point-layer"
        const val RouteHitLayerId = "northstar-route-hit-layer"
    }
}


private sealed interface FavoriteDraft {
    val suggestedName: String

    data class Point(
        override val suggestedName: String,
        val point: GeoPoint,
    ) : FavoriteDraft

    data class Route(
        override val suggestedName: String,
        val points: List<GeoPoint>,
        val plan: WalkPlan = WalkPlan(),
    ) : FavoriteDraft
}

@Composable
private fun NorthstarScreen(
    mapView: MapView,
    state: LocationState,
    deliveryStatus: DeliveryStatus,
    device: DevicePosition,
    onDevice: () -> Unit,
    locating: Boolean,
    onResetOrigin: () -> Unit,
    onStartAtDevice: (() -> Unit) -> Unit,
    pendingMapPoint: GeoPoint?,
    pinnedPoint: GeoPoint?,
    onToggleRoute: () -> Unit,
    onEndRoute: () -> Unit,
    multiPointDraft: List<GeoPoint>,
    showLibrary: Boolean,
    preview: SavedRoute?,
    onPreviewRoute: (SavedRoute) -> Unit,
    onClosePreview: (Boolean) -> Unit,
    onMapSpace: (Int) -> Unit,
    onFitPreview: () -> Unit,
    pendingRouteAction: List<GeoPoint>?,
    activeRoute: List<GeoPoint>,
    walkPlan: WalkPlan,
    walkStatus: WalkStatus,
    onPlan: (WalkPlan) -> Unit,
    searchResults: List<PlaceSearchResult>,
    searchMessage: String?,
    savedPoints: List<SavedPoint>,
    savedRoutes: List<SavedRoute>,
    overlayVisible: Boolean,
    onSpeedChanged: (Double) -> Unit,
    onSimulationEnabledChanged: (Boolean) -> Unit,
    onSearch: (String) -> Unit,
    onSuggest: (String) -> Unit,
    onClear: () -> Unit,
    onSearchResult: (PlaceSearchResult) -> Unit,
    onDismissPoint: () -> Unit,
    onTeleport: (GeoPoint) -> Unit,
    onStartDirectRoute: (GeoPoint) -> Unit,
    onBeginMultiPoint: (GeoPoint) -> Unit,
    onSavePoint: (String, GeoPoint) -> Unit,
    onMultiStart: () -> Unit,
    onMultiSave: (String, List<GeoPoint>, WalkPlan) -> Unit,
    onMultiCancel: () -> Unit,
    onMultiUndo: () -> Unit,
    onOpenLibrary: () -> Unit,
    onCloseLibrary: () -> Unit,
    onUseSavedPoint: (SavedPoint) -> Unit,
    onUseSavedRoute: (SavedRoute) -> Unit,
    onRenamePoint: (String, String) -> Unit,
    onEditRoute: (String, String, WalkPlan) -> Unit,
    onDeletePoint: (String) -> Unit,
    onDeleteRoute: (String) -> Unit,
    onImportBackup: () -> Unit,
    onExportBackup: (ExportFormat) -> Unit,
    onFocusPin: (GeoPoint) -> Unit,
    onFocusCurrent: () -> Unit,
    onToggleOverlay: () -> Unit,
    onDismissRouteAction: () -> Unit,
) {
    val busy = locating || deliveryStatus == DeliveryStatus.Stopping || deliveryStatus is DeliveryStatus.StopFailed
    var pendingStart by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun withSimulation(action: () -> Unit) {
        if (busy) return
        if (state.simulationEnabled) action() else pendingStart = action
    }
    pendingStart?.let { action ->
        NorthstarDialog(R.drawable.ic_dial, tr(R.string.start_title), { pendingStart = null },
            tr(R.string.start_confirm), {
                pendingStart = null
                if (!busy) {
                    onStartAtDevice(action)
                }
            }) {
            Text(tr(R.string.start_warning))
        }
    }
    var teleportTarget by remember { mutableStateOf<GeoPoint?>(null) }
    val libraryState = rememberSaveableStateHolder()
    var confirmStart by remember(preview) { mutableStateOf(false) }
    teleportTarget?.let { target ->
        com.kcorena.gpsjoystick.ui.TeleportDialog(
            state.point, target, activeRoute.isNotEmpty(), { teleportTarget = null },
        ) { teleportTarget = null; withSimulation { onTeleport(target) } }
    }
    if (confirmStart && preview != null) {
        NorthstarDialog(
            R.drawable.ic_course, tr(R.string.start_route_title), { confirmStart = false },
            tr(R.string.start_route_confirm), { confirmStart = false; withSimulation { onUseSavedRoute(preview) } },
        ) {
            Text(tr(R.string.route_prompt, preview.name, preview.plan.label))
            if (activeRoute.isNotEmpty()) Text(tr(R.string.replace_route))
            if (multiPointDraft.isNotEmpty()) Text(tr(R.string.discard_draft))
        }
    }
    var favoriteDraft by remember { mutableStateOf<FavoriteDraft?>(null) }
    if (showLibrary || preview != null) {
        com.kcorena.gpsjoystick.ui.KeepDialogClear()
    }
    Scaffold(containerColor = Color.Transparent) { padding ->
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (preview != null) {
                SavedRoutePanel(
                    preview, onBack = { onClosePreview(true) }, onClose = { onClosePreview(false) },
                    onStart = { confirmStart = true }, onMapSpace = onMapSpace, onFit = onFitPreview,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                )
                return@Box
            }
            PlaceSearch(
                onClear = onClear,
                onLibrary = onOpenLibrary,
                results = searchResults,
                message = searchMessage,
                onSearch = onSearch,
                onSuggest = onSuggest,
                onResult = onSearchResult,
                modifier = Modifier
                    .align(Alignment.TopCenter).zIndex(1f)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            )

            if (multiPointDraft.isEmpty() && pendingMapPoint == null) StatusCard(
                state = state,
                deliveryStatus = deliveryStatus,
                device = device,
                onDevice = onDevice,
                locating = locating,
                onSpeedChanged = onSpeedChanged,
                onSimulationEnabledChanged = onSimulationEnabledChanged,
                overlayVisible = overlayVisible,
                onToggleOverlay = onToggleOverlay,
                route = activeRoute,
                walkPlan = walkPlan,
                walkStatus = walkStatus,
                onPlan = onPlan,
                onToggleRoute = onToggleRoute,
                onEndRoute = onEndRoute,
                onSaveRoute = {
                    favoriteDraft = FavoriteDraft.Route(routeName(activeRoute.size), activeRoute, walkPlan)
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
            )
            MapUtilityButtons(
                onFocusCurrent = onFocusCurrent,
                virtual = state.simulationEnabled,
                busy = busy || deliveryStatus == DeliveryStatus.Starting || multiPointDraft.isNotEmpty(),
                onDevice = onResetOrigin,
                currentPoint = state.point,
                pinnedPoint = pinnedPoint.takeIf { multiPointDraft.isEmpty() },
                onFocusPin = onFocusPin,
                modifier = if (activeRoute.isNotEmpty()) {
                    Modifier.align(Alignment.TopEnd).padding(top = 86.dp, end = 16.dp)
                } else Modifier.align(Alignment.CenterEnd).padding(16.dp),
            )
            if (multiPointDraft.isNotEmpty()) {
                MultiPointBar(
                    points = multiPointDraft,
                    onStart = { withSimulation(onMultiStart) },
                    onSave = {
                        favoriteDraft = FavoriteDraft.Route(
                            suggestedName = routeName(multiPointDraft.size),
                            points = multiPointDraft,
                        )
                    },
                    onCancel = onMultiCancel,
                    onUndo = onMultiUndo,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                )
            }
            pendingMapPoint?.let { point ->
                PointActionPanel(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                    currentPoint = state.point,
                    point = point,
                    onDismiss = onDismissPoint,
                    onTeleport = { teleportTarget = point },
                    onDirect = { withSimulation { onStartDirectRoute(point) } },
                    onMulti = { onBeginMultiPoint(point) },
                    onFavorite = {
                        favoriteDraft = FavoriteDraft.Point(
                            suggestedName = tr(R.string.place_default, point.latitude, point.longitude),
                            point = point,
                        )
                        onDismissPoint()
                    },
                )
            }
        }
    }
    pendingRouteAction?.let { route ->
        RouteActionDialog(
            points = route,
            onDismiss = onDismissRouteAction,
            onFavorite = {
                favoriteDraft = FavoriteDraft.Route(
                    suggestedName = routeName(route.size),
                    points = route,
                    plan = if (route == activeRoute) walkPlan else WalkPlan(),
                )
                onDismissRouteAction()
            },
        )
    }
    if (showLibrary) {
        LibraryDialog(
            stateHolder = libraryState,
            points = savedPoints,
            routes = savedRoutes,
            onDismiss = onCloseLibrary,
            onUsePoint = onUseSavedPoint,
            onUseRoute = onPreviewRoute,
            onRenamePoint = onRenamePoint,
            onEditRoute = onEditRoute,
            onDeletePoint = onDeletePoint,
            onDeleteRoute = onDeleteRoute,
            onImportBackup = onImportBackup,
            onExportBackup = onExportBackup,
        )
    }
    favoriteDraft?.let { draft ->
        when (draft) {
            is FavoriteDraft.Point -> NameDialog(
                creating = true, initial = draft.suggestedName, onDismiss = { favoriteDraft = null },
                onConfirm = { name -> onSavePoint(name, draft.point); favoriteDraft = null },
            )
            is FavoriteDraft.Route -> WalkPlanDialog(draft.plan, { favoriteDraft = null }, draft.suggestedName) { name, plan ->
                onMultiSave(name, draft.points, plan)
                favoriteDraft = null
            }
        }
    }
}

@Composable
private fun LibraryDialog(
    stateHolder: SaveableStateHolder,
    points: List<SavedPoint>,
    routes: List<SavedRoute>,
    onDismiss: () -> Unit,
    onUsePoint: (SavedPoint) -> Unit,
    onUseRoute: (SavedRoute) -> Unit,
    onRenamePoint: (String, String) -> Unit,
    onEditRoute: (String, String, WalkPlan) -> Unit,
    onDeletePoint: (String) -> Unit,
    onDeleteRoute: (String) -> Unit,
    onImportBackup: () -> Unit,
    onExportBackup: (ExportFormat) -> Unit,
) {
    var renamePoint by rememberSaveable { mutableStateOf<String?>(null) }
    var renameRoute by rememberSaveable { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        stateHolder.SaveableStateProvider("library") {
            com.kcorena.gpsjoystick.ui.LibraryPage(
                points, routes, onDismiss,
                { onUsePoint(it); onDismiss() }, { onUseRoute(it); onDismiss() },
                { renamePoint = it }, { renameRoute = it },
                onDeletePoint, onDeleteRoute, onImportBackup, onExportBackup,
            )
        }
    }
    renamePoint?.let { id ->
        NameDialog(
            initial = points.firstOrNull { it.id == id }?.name.orEmpty(),
            onDismiss = { renamePoint = null },
            onConfirm = { onRenamePoint(id, it); renamePoint = null },
        )
    }
    routes.firstOrNull { it.id == renameRoute }?.let { route ->
        WalkPlanDialog(route.plan, { renameRoute = null }, route.name, editing = true) { name, plan ->
            onEditRoute(route.id, name, plan)
            renameRoute = null
        }
    }
}

@Composable
private fun NameDialog(
    initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit, creating: Boolean = false,
) {
    var value by rememberSaveable(initial) { mutableStateOf(initial) }
    NorthstarDialog(
        R.drawable.ic_star, if (creating) tr(R.string.favorite_name) else tr(R.string.rename), onDismiss,
        if (creating) tr(R.string.favorite) else tr(R.string.save), { onConfirm(value.trim()) }, enabled = value.isNotBlank(),
    ) {
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            textStyle = androidx.compose.material3.MaterialTheme.typography.bodyLarge.copy(color = Ink),
            modifier = Modifier.fillMaxWidth().background(Color(0xFFEAF3EE), RoundedCornerShape(16.dp)).padding(15.dp),
        )
    }
}

private fun routeName(points: Int) = AppLanguage.quantity(R.plurals.route_default, points - 1)
