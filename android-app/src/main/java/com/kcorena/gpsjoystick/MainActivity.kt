package com.kcorena.gpsjoystick

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.core.graphics.toColorInt
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.domain.Geodesy
import com.kcorena.gpsjoystick.domain.LocationState
import com.kcorena.gpsjoystick.data.PlaceSearchResult
import com.kcorena.gpsjoystick.data.LibraryBackupSource
import com.kcorena.gpsjoystick.data.LibraryImportSummary
import com.kcorena.gpsjoystick.data.SavedPoint
import com.kcorena.gpsjoystick.data.SavedRoute
import com.kcorena.gpsjoystick.location.DeliveryStatus
import com.kcorena.gpsjoystick.location.LocationPublishingService
import com.kcorena.gpsjoystick.ui.NorthstarTheme
import com.kcorena.gpsjoystick.ui.MapUtilityButtons
import com.kcorena.gpsjoystick.ui.PlaceSearch
import com.kcorena.gpsjoystick.ui.StatusCard
import com.kcorena.gpsjoystick.ui.ToolIcon
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import java.util.Locale
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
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
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private lateinit var mapView: MapView
    private var map: MapLibreMap? = null
    private var locationSource: GeoJsonSource? = null
    private var routeSource: GeoJsonSource? = null
    private var pendingMapPoint by mutableStateOf<GeoPoint?>(null)
    private var multiPointDraft by mutableStateOf<List<GeoPoint>>(emptyList())
    private var showLibrary by mutableStateOf(false)
    private var pendingRouteAction by mutableStateOf<List<GeoPoint>?>(null)
    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (Settings.canDrawOverlays(this)) setOverlayVisible(true)
    }
    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        if (permissions.values.any { it }) {
            viewModel.restoreToRealLocation()
        } else {
            Toast.makeText(this, "需要位置权限才能读取当前真实位置", Toast.LENGTH_LONG).show()
        }
    }
    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取所选文件")
                    require(bytes.size <= 16 * 1024 * 1024) { "备份文件过大" }
                    viewModel.importLibraryBackup(bytes)
                }
            }
            val message = result.fold(
                onSuccess = { it.displayMessage() },
                onFailure = { "导入失败：${it.message ?: "文件无效"}" },
            )
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
        }
    }
    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = viewModel.exportLibraryBackup()
                    contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                        ?: error("无法写入所选文件")
                }
            }
            Toast.makeText(
                this@MainActivity,
                result.fold(onSuccess = { "备份已导出" }, onFailure = { "导出失败：${it.message}" }),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.beginVirtualSession()
        mapView = MapView(this).also { it.onCreate(savedInstanceState) }
        configureMap()

        val root = FrameLayout(this)
        val composeView = ComposeView(this).apply {
            setContent {
                NorthstarTheme {
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val deliveryStatus by viewModel.deliveryStatus.collectAsStateWithLifecycle()
                    val activeRoute by viewModel.activeRoute.collectAsStateWithLifecycle()
                    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
                    val searchMessage by viewModel.searchMessage.collectAsStateWithLifecycle()
                    val savedPoints by viewModel.savedPoints.collectAsStateWithLifecycle()
                    val savedRoutes by viewModel.savedRoutes.collectAsStateWithLifecycle()
                    val restoreStatus by viewModel.restoreStatus.collectAsStateWithLifecycle()
                    val overlayVisible by (application as NorthstarApplication).overlayVisible
                        .collectAsStateWithLifecycle()
                    NorthstarScreen(
                        mapView = mapView,
                        state = state,
                        deliveryStatus = deliveryStatus,
                        pendingMapPoint = pendingMapPoint,
                        multiPointDraft = multiPointDraft,
                        showLibrary = showLibrary,
                        pendingRouteAction = pendingRouteAction,
                        activeRoute = activeRoute,
                        searchResults = searchResults,
                        searchMessage = searchMessage,
                        savedPoints = savedPoints,
                        savedRoutes = savedRoutes,
                        overlayVisible = overlayVisible,
                        onSpeedChanged = viewModel::setSpeedMetersPerSecond,
                        onSimulationEnabledChanged = viewModel::setSimulationEnabled,
                        onSearch = viewModel::searchPlaces,
                        onClear = viewModel::clearSearchResults,
                        onSearchResult = { result ->
                            pendingMapPoint = result.point
                            viewModel.clearSearchResults()
                            moveMapCamera(result.point)
                        },
                        onDismissPoint = { pendingMapPoint = null },
                        onTeleport = { point ->
                            viewModel.selectPoint(point)
                            pendingMapPoint = null
                        },
                        onStartDirectRoute = { point ->
                            viewModel.startRoute(listOf(point))
                            pendingMapPoint = null
                        },
                        onBeginMultiPoint = { point ->
                            viewModel.cancelRoute()
                            multiPointDraft = listOf(state.point, point)
                            updateRouteOverlay(multiPointDraft)
                            pendingMapPoint = null
                        },
                        onSavePoint = viewModel::savePoint,
                        onMultiStart = {
                            viewModel.startRoute(multiPointDraft.drop(1))
                            multiPointDraft = emptyList()
                        },
                        onMultiSave = viewModel::saveRoute,
                        onMultiCancel = {
                            multiPointDraft = emptyList()
                            updateRouteOverlay(activeRoute)
                        },
                        onOpenLibrary = { showLibrary = true },
                        onCloseLibrary = { showLibrary = false },
                        onUseSavedPoint = { saved ->
                            viewModel.useSavedPoint(saved)
                            moveMapCamera(saved.point)
                        },
                        onUseSavedRoute = { saved ->
                            viewModel.useSavedRoute(saved)
                            saved.points.firstOrNull()?.let(::moveMapCamera)
                        },
                        onRenamePoint = viewModel::renamePoint,
                        onRenameRoute = viewModel::renameRoute,
                        onDeletePoint = viewModel::deletePoint,
                        onDeleteRoute = viewModel::deleteRoute,
                        onImportBackup = {
                            importBackupLauncher.launch(
                                arrayOf("application/json", "application/octet-stream", "*/*"),
                            )
                        },
                        onExportBackup = {
                            exportBackupLauncher.launch("gps-joystick-${LocalDate.now()}.northstar_bak")
                        },
                        restoreStatus = restoreStatus,
                        onFocusCurrent = { moveMapCamera(viewModel.state.value.point) },
                        onRestoreRealLocation = ::requestRestoreRealLocation,
                        onToggleOverlay = ::toggleOverlay,
                        onDismissRouteAction = { pendingRouteAction = null },
                    )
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
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.markerState.collect(::updateMapMarker)
                }
                launch {
                    viewModel.activeRoute.collect(::updateRouteOverlay)
                }
                launch {
                    viewModel.mapFocusRequests.collect(::moveMapCamera)
                }
            }
        }
    }

    private fun requestRestoreRealLocation() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.restoreToRealLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    private fun LibraryImportSummary.displayMessage(): String {
        val sourceName = if (source == LibraryBackupSource.MOCPOGO) "MocPOGO" else "本应用"
        return buildString {
            append("已从 $sourceName 导入：${addedPoints} 个地点，${addedRoutes} 条路线")
            if (skippedDuplicates > 0) append("；跳过 ${skippedDuplicates} 个重复项")
            if (ignoredHistoryCount > 0) append("；未导入 $ignoredHistoryCount 条历史记录")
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
            readyMap.uiSettings.isRotateGesturesEnabled = false
            readyMap.uiSettings.isTiltGesturesEnabled = false
            readyMap.addOnMapClickListener { coordinate ->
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
                        pendingMapPoint = point
                    }
                }
                true
            }
            readyMap.setStyle(MapStyleUrl) { style ->
                // Keep the basemap quiet while separating parks, woodland and water.
                for ((id, color) in mapOf("water" to "#AED9DB", "park" to "#D1E8D5", "landcover_wood" to "#BFDDC6")) {
                    (style.getLayer(id) as? FillLayer)?.setProperties(fillColor(color))
                }
                locationSource = GeoJsonSource(LocationSourceId).also(style::addSource)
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
                        lineColor("#FFFFFF"), lineOpacity(.9f), lineWidth(7f),
                    ),
                )
                style.addLayer(
                    LineLayer(RouteLayerId, RouteSourceId).withProperties(
                        lineColor("#08785F"),
                        lineWidth(4f),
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
                updateRouteOverlay(viewModel.activeRoute.value)
                style.addLayer(
                    CircleLayer("position-halo", LocationSourceId).withProperties(
                        circleRadius(21f),
                        circleColor("#08785F".toColorInt()),
                        org.maplibre.android.style.layers.PropertyFactory.circleOpacity(.16f),
                    ),
                )
                style.addLayer(
                    CircleLayer(LocationLayerId, LocationSourceId).withProperties(
                        circleRadius(8f),
                        circleColor("#08785F".toColorInt()),
                        circleStrokeColor("#FFFFFF".toColorInt()),
                        circleStrokeWidth(3f),
                    ),
                )
                updateMapMarker(viewModel.state.value, moveCamera = true)
            }
        }
    }

    private fun updateMapMarker(state: LocationState, moveCamera: Boolean = false) {
        val readyMap = map ?: return
        val coordinate = LatLng(state.point.latitude, state.point.longitude)
        locationSource?.setGeoJson(Point.fromLngLat(state.point.longitude, state.point.latitude))
        if (moveCamera) {
            readyMap.cameraPosition = CameraPosition.Builder()
                .target(coordinate)
                .zoom(16.0)
                .bearing(0.0)
                .tilt(0.0)
                .build()
        }
    }

    private fun updateRouteOverlay(points: List<GeoPoint>) {
        val displayPoints = if (multiPointDraft.isNotEmpty()) multiPointDraft else points
        if (displayPoints.size < 2) {
            routeSource?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
            return
        }
        val coordinates = displayPoints.map { Point.fromLngLat(it.longitude, it.latitude) }
        val features = mutableListOf(Feature.fromGeometry(LineString.fromLngLats(coordinates)))
        features += coordinates.map(Feature::fromGeometry)
        routeSource?.setGeoJson(FeatureCollection.fromFeatures(features))
    }

    private fun moveMapCamera(point: GeoPoint) {
        map?.cameraPosition = CameraPosition.Builder()
            .target(LatLng(point.latitude, point.longitude))
            .zoom(15.5)
            .bearing(0.0)
            .tilt(0.0)
            .build()
    }

    override fun onStart() {
        super.onStart()
        mapView.onStart()
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        mapView.onPause()
        super.onPause()
    }

    override fun onStop() {
        mapView.onStop()
        super.onStop()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        mapView.onLowMemory()
    }

    override fun onDestroy() {
        mapView.onDestroy()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        mapView.onSaveInstanceState(outState)
    }

    private companion object {
        const val MapStyleUrl = "https://tiles.openfreemap.org/styles/positron"
        const val LocationSourceId = "northstar-location-source"
        const val LocationLayerId = "northstar-location-layer"
        const val RouteSourceId = "northstar-route-source"
        const val RouteLayerId = "northstar-route-layer"
        const val RoutePointLayerId = "northstar-route-point-layer"
        const val RouteHitLayerId = "northstar-route-hit-layer"
    }
}

private val FavoriteGold = Color(0xFF995C08)

private sealed interface FavoriteDraft {
    val suggestedName: String

    data class Point(
        override val suggestedName: String,
        val point: GeoPoint,
    ) : FavoriteDraft

    data class Route(
        override val suggestedName: String,
        val points: List<GeoPoint>,
    ) : FavoriteDraft
}

@Composable
private fun NorthstarScreen(
    mapView: MapView,
    state: LocationState,
    deliveryStatus: DeliveryStatus,
    pendingMapPoint: GeoPoint?,
    multiPointDraft: List<GeoPoint>,
    showLibrary: Boolean,
    pendingRouteAction: List<GeoPoint>?,
    activeRoute: List<GeoPoint>,
    searchResults: List<PlaceSearchResult>,
    searchMessage: String?,
    savedPoints: List<SavedPoint>,
    savedRoutes: List<SavedRoute>,
    overlayVisible: Boolean,
    restoreStatus: String?,
    onSpeedChanged: (Double) -> Unit,
    onSimulationEnabledChanged: (Boolean) -> Unit,
    onSearch: (String) -> Unit,
    onClear: () -> Unit,
    onSearchResult: (PlaceSearchResult) -> Unit,
    onDismissPoint: () -> Unit,
    onTeleport: (GeoPoint) -> Unit,
    onStartDirectRoute: (GeoPoint) -> Unit,
    onBeginMultiPoint: (GeoPoint) -> Unit,
    onSavePoint: (String, GeoPoint) -> Unit,
    onMultiStart: () -> Unit,
    onMultiSave: (String, List<GeoPoint>) -> Unit,
    onMultiCancel: () -> Unit,
    onOpenLibrary: () -> Unit,
    onCloseLibrary: () -> Unit,
    onUseSavedPoint: (SavedPoint) -> Unit,
    onUseSavedRoute: (SavedRoute) -> Unit,
    onRenamePoint: (String, String) -> Unit,
    onRenameRoute: (String, String) -> Unit,
    onDeletePoint: (String) -> Unit,
    onDeleteRoute: (String) -> Unit,
    onImportBackup: () -> Unit,
    onExportBackup: () -> Unit,
    onFocusCurrent: () -> Unit,
    onRestoreRealLocation: () -> Unit,
    onToggleOverlay: () -> Unit,
    onDismissRouteAction: () -> Unit,
) {
    var favoriteDraft by remember { mutableStateOf<FavoriteDraft?>(null) }
    Scaffold(containerColor = Color.Transparent) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            AndroidView(
                factory = { mapView },
                modifier = Modifier.fillMaxSize(),
            )

            PlaceSearch(
                onClear = onClear,
                onLibrary = onOpenLibrary,
                results = searchResults,
                message = searchMessage,
                onSearch = onSearch,
                onResult = onSearchResult,
                modifier = Modifier
                    .align(Alignment.TopCenter).zIndex(1f)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            )

            if (multiPointDraft.isEmpty()) StatusCard(
                state = state,
                deliveryStatus = deliveryStatus,
                onSpeedChanged = onSpeedChanged,
                onSimulationEnabledChanged = onSimulationEnabledChanged,
                overlayVisible = overlayVisible,
                onToggleOverlay = onToggleOverlay,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
            )
            MapUtilityButtons(
                restoreStatus = restoreStatus,
                onFocusCurrent = onFocusCurrent,
                onRestoreRealLocation = onRestoreRealLocation,
                modifier = Modifier.align(Alignment.CenterEnd).padding(16.dp),
            )
            if (multiPointDraft.isNotEmpty()) {
                MultiPointBar(
                    points = multiPointDraft,
                    onStart = onMultiStart,
                    onSave = {
                        favoriteDraft = FavoriteDraft.Route(
                            suggestedName = "路线 ${multiPointDraft.size - 1} 段",
                            points = multiPointDraft,
                        )
                    },
                    onCancel = onMultiCancel,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                )
            } else if (activeRoute.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 18.dp, top = 78.dp)
                        .clickable {
                            favoriteDraft = FavoriteDraft.Route(
                                suggestedName = "路线 ${activeRoute.size - 1} 段",
                                points = activeRoute,
                            )
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.95f),
                ) {
                    Text("收藏路线 · ${activeRoute.size - 1} 段", Modifier.padding(12.dp), color = FavoriteGold)
                }
            }
        }
    }
    pendingMapPoint?.let { point ->
        PointActionDialog(
            currentPoint = state.point,
            point = point,
            onDismiss = onDismissPoint,
            onTeleport = { onTeleport(point) },
            onDirect = { onStartDirectRoute(point) },
            onMulti = { onBeginMultiPoint(point) },
            onFavorite = {
                favoriteDraft = FavoriteDraft.Point(
                    suggestedName = String.format(Locale.US, "地点 %.5f, %.5f", point.latitude, point.longitude),
                    point = point,
                )
                onDismissPoint()
            },
        )
    }
    pendingRouteAction?.let { route ->
        RouteActionDialog(
            points = route,
            onDismiss = onDismissRouteAction,
            onFavorite = {
                favoriteDraft = FavoriteDraft.Route(
                    suggestedName = "路线 ${route.size - 1} 段",
                    points = route,
                )
                onDismissRouteAction()
            },
        )
    }
    if (showLibrary) {
        LibraryDialog(
            points = savedPoints,
            routes = savedRoutes,
            onDismiss = onCloseLibrary,
            onUsePoint = onUseSavedPoint,
            onUseRoute = onUseSavedRoute,
            onRenamePoint = onRenamePoint,
            onRenameRoute = onRenameRoute,
            onDeletePoint = onDeletePoint,
            onDeleteRoute = onDeleteRoute,
            onImportBackup = onImportBackup,
            onExportBackup = onExportBackup,
        )
    }
    favoriteDraft?.let { draft ->
        FavoriteNameDialog(
            initial = draft.suggestedName,
            onDismiss = { favoriteDraft = null },
            onConfirm = { name ->
                when (draft) {
                    is FavoriteDraft.Point -> onSavePoint(name, draft.point)
                    is FavoriteDraft.Route -> onMultiSave(name, draft.points)
                }
                favoriteDraft = null
            },
        )
    }
}

@Composable
private fun PointActionDialog(
    currentPoint: GeoPoint,
    point: GeoPoint,
    onDismiss: () -> Unit,
    onTeleport: () -> Unit,
    onDirect: () -> Unit,
    onMulti: () -> Unit,
    onFavorite: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            tonalElevation = 8.dp,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("选中地点", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    ToolIcon(R.drawable.ic_star, "收藏", onFavorite, FavoriteGold)
                    ToolIcon(R.drawable.ic_close, "关闭", onDismiss)
                }
                DetailRow("坐标", String.format(Locale.US, "%.6f, %.6f", point.latitude, point.longitude))
                DetailRow("距离", String.format(Locale.US, "%.1f m", Geodesy.distanceMeters(currentPoint, point)))
                Button(onClick = onTeleport, modifier = Modifier.fillMaxWidth()) { Text("传送") }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDirect, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("两点") }
                    OutlinedButton(onClick = onMulti, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("多点") }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = Color(0xFF506D64))
        Text(value, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun RouteActionDialog(points: List<GeoPoint>, onDismiss: () -> Unit, onFavorite: () -> Unit) {
    val distance = points.zipWithNext { from, to -> Geodesy.distanceMeters(from, to) }.sum()
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = Color.White, tonalElevation = 8.dp) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("当前路线", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    ToolIcon(R.drawable.ic_star, "收藏", onFavorite, FavoriteGold)
                    ToolIcon(R.drawable.ic_close, "关闭", onDismiss)
                }
                DetailRow("路段", "${points.size - 1}")
                DetailRow("直线距离", String.format(Locale.US, "%.1f m", distance))
                Text("点星标保存路线", color = Color(0xFF506D64))
            }
        }
    }
}

@Composable
private fun MultiPointBar(
    points: List<GeoPoint>,
    onStart: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.widthIn(max = 530.dp).fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = Color.White.copy(alpha = 0.98f)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("多点规划 · ${points.size - 1} 个目标点", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onStart, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("开始") }
                OutlinedButton(onClick = onSave, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("收藏", color = FavoriteGold) }
                TextButton(onClick = onCancel) { Text("取消") }
            }
        }
    }
}

@Composable
private fun LibraryDialog(
    points: List<SavedPoint>,
    routes: List<SavedRoute>,
    onDismiss: () -> Unit,
    onUsePoint: (SavedPoint) -> Unit,
    onUseRoute: (SavedRoute) -> Unit,
    onRenamePoint: (String, String) -> Unit,
    onRenameRoute: (String, String) -> Unit,
    onDeletePoint: (String) -> Unit,
    onDeleteRoute: (String) -> Unit,
    onImportBackup: () -> Unit,
    onExportBackup: () -> Unit,
) {
    var renamePoint by rememberSaveable { mutableStateOf<String?>(null) }
    var renameRoute by rememberSaveable { mutableStateOf<String?>(null) }
    var showRoutes by rememberSaveable { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFFF3F8F5)) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ToolIcon(R.drawable.ic_back, "返回地图", onDismiss)
                    Text("收藏与路线", style = MaterialTheme.typography.headlineSmall)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    OutlinedButton(onClick = onImportBackup) { Text("导入备份") }
                    OutlinedButton(onClick = onExportBackup) { Text("导出备份") }
                }
                Spacer(Modifier.height(20.dp))
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFFDDECE4), RoundedCornerShape(14.dp)),
                ) {
                    LibraryTab("地点(${points.size})", selected = !showRoutes, Modifier.weight(1f)) { showRoutes = false }
                    LibraryTab("路线(${routes.size})", selected = showRoutes, Modifier.weight(1f)) { showRoutes = true }
                }
                Spacer(Modifier.height(18.dp))
                val empty = if (showRoutes) routes.isEmpty() else points.isEmpty()
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (empty) {
                        item {
                            Text(if (showRoutes) "规划路线后，点星标保存路线。" else "在地图上选点后，点星标保存地点。",
                                Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (showRoutes) {
                        items(routes, key = { it.id }) { item ->
                            SavedItemCard(
                                name = item.name,
                                subtitle = "${item.points.size} 个点",
                                onUse = { onUseRoute(item); onDismiss() },
                                onRename = { renameRoute = item.id },
                                onDelete = { onDeleteRoute(item.id) },
                            )
                        }
                    } else {
                        items(points, key = { it.id }) { item ->
                            SavedItemCard(
                                name = item.name,
                                subtitle = String.format(Locale.US, "%.5f, %.5f", item.point.latitude, item.point.longitude),
                                onUse = { onUsePoint(item); onDismiss() },
                                onRename = { renamePoint = item.id },
                                onDelete = { onDeletePoint(item.id) },
                            )
                        }
                    }
                }
            }
        }
    }
    renamePoint?.let { id ->
        RenameDialog(
            initial = points.firstOrNull { it.id == id }?.name.orEmpty(),
            onDismiss = { renamePoint = null },
            onConfirm = { onRenamePoint(id, it); renamePoint = null },
        )
    }
    renameRoute?.let { id ->
        RenameDialog(
            initial = routes.firstOrNull { it.id == id }?.name.orEmpty(),
            onDismiss = { renameRoute = null },
            onConfirm = { onRenameRoute(id, it); renameRoute = null },
        )
    }
}

@Composable
private fun LibraryTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) Color.White else Color.Transparent,
    ) {
        Text(
            label,
            modifier = Modifier.padding(vertical = 12.dp),
            color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF506D64),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun SavedItemCard(
    name: String,
    subtitle: String,
    onUse: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
            Text(subtitle, color = Color(0xFF506D64), style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onUse) { Text("使用") }
                TextButton(onClick = onRename) { Text("修改名称") }
                TextButton(onClick = onDelete) { Text("删除", color = Color(0xFFB44A3F)) }
            }
        }
    }
}

@Composable
private fun RenameDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by rememberSaveable(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("重命名") },
        text = {
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth().background(Color(0xFFF0F3F2), RoundedCornerShape(8.dp)).padding(12.dp),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (value.isNotBlank()) onConfirm(value.trim()) }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun FavoriteNameDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by rememberSaveable(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("收藏名称") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("请先为这个收藏命名")
                BasicTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF0F3F2), RoundedCornerShape(8.dp))
                        .padding(12.dp),
                )
            }
        },
        confirmButton = {
            Button(onClick = { if (value.isNotBlank()) onConfirm(value.trim()) }) { Text("收藏") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
