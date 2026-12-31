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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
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
import java.util.Locale
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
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
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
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
                    viewModel.uiState.collect(::updateMapMarker)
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
                locationSource = GeoJsonSource(LocationSourceId).also(style::addSource)
                routeSource = GeoJsonSource(RouteSourceId).also(style::addSource)
                style.addLayer(
                    LineLayer(RouteHitLayerId, RouteSourceId).withProperties(
                        lineColor("#147D72"),
                        lineOpacity(0.01f),
                        lineWidth(24f),
                    ),
                )
                style.addLayer(
                    LineLayer(RouteLayerId, RouteSourceId).withProperties(
                        lineColor("#147D72"),
                        lineWidth(4f),
                    ),
                )
                style.addLayer(
                    CircleLayer(RoutePointLayerId, RouteSourceId).withProperties(
                        circleRadius(5f),
                        circleColor("#FFFFFF".toColorInt()),
                        circleStrokeColor("#147D72".toColorInt()),
                        circleStrokeWidth(2f),
                    ),
                )
                updateRouteOverlay(viewModel.activeRoute.value)
                style.addLayer(
                    CircleLayer(LocationLayerId, LocationSourceId).withProperties(
                        circleRadius(8f),
                        circleColor("#147D72".toColorInt()),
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
        const val MapStyleUrl = "https://tiles.openfreemap.org/styles/liberty"
        const val LocationSourceId = "northstar-location-source"
        const val LocationLayerId = "northstar-location-layer"
        const val RouteSourceId = "northstar-route-source"
        const val RouteLayerId = "northstar-route-layer"
        const val RoutePointLayerId = "northstar-route-point-layer"
        const val RouteHitLayerId = "northstar-route-hit-layer"
    }
}

private val FavoriteGold = Color(0xFFF2A01A)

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

            SearchBar(
                results = searchResults,
                message = searchMessage,
                onSearch = onSearch,
                onResult = onSearchResult,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            )

            StatusCard(
                state = state,
                deliveryStatus = deliveryStatus,
                onSpeedChanged = onSpeedChanged,
                onSimulationEnabledChanged = onSimulationEnabledChanged,
                onOpenLibrary = onOpenLibrary,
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
                    modifier = Modifier.align(Alignment.CenterStart).padding(16.dp),
                )
            } else if (activeRoute.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(16.dp)
                        .clickable {
                            favoriteDraft = FavoriteDraft.Route(
                                suggestedName = "路线 ${activeRoute.size - 1} 段",
                                points = activeRoute,
                            )
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.95f),
                ) {
                    Text("☆ 路线行走中 · ${activeRoute.size - 1} 段", Modifier.padding(12.dp), color = FavoriteGold)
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
private fun MapUtilityButtons(
    restoreStatus: String?,
    onFocusCurrent: () -> Unit,
    onRestoreRealLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.94f),
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onFocusCurrent) { Text("◎ 聚焦") }
            OutlinedButton(onClick = onRestoreRealLocation, enabled = restoreStatus == null) {
                Text("↺ 还原")
            }
            restoreStatus?.let {
                Text(
                    text = it,
                    modifier = Modifier.size(width = 132.dp, height = 52.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (it.startsWith("还原失败")) Color(0xFFB44A3F) else Color(0xFF66716E),
                )
            }
        }
    }
}

@Composable
private fun SearchBar(
    results: List<PlaceSearchResult>,
    message: String?,
    onSearch: (String) -> Unit,
    onResult: (PlaceSearchResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.White.copy(alpha = 0.96f),
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⌕", fontSize = 24.sp, color = MaterialTheme.colorScheme.primary)
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (query.isNotBlank()) onSearch(query)
                            focusManager.clearFocus()
                        },
                    ),
                    decorationBox = { innerField ->
                        if (query.isBlank()) {
                            Text("搜索地址或输入纬度, 经度", color = Color(0xFF66716E))
                        }
                        innerField()
                    },
                )
                TextButton(onClick = { if (query.isNotBlank()) onSearch(query) }) { Text("搜索") }
            }
            message?.let { Text(it, color = Color(0xFF66716E), style = MaterialTheme.typography.bodySmall) }
            results.forEach { result ->
                TextButton(
                    onClick = { onResult(result) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(result.name, maxLines = 2, modifier = Modifier.fillMaxWidth())
                }
            }
            if (results.isNotEmpty()) {
                Text(
                    "搜索数据 © OpenStreetMap contributors",
                    color = Color(0xFF66716E),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}
@Composable
private fun StatusCard(
    state: LocationState,
    deliveryStatus: DeliveryStatus,
    onSpeedChanged: (Double) -> Unit,
    onSimulationEnabledChanged: (Boolean) -> Unit,
    onOpenLibrary: () -> Unit,
    overlayVisible: Boolean,
    onToggleOverlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.97f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = when {
                            !state.simulationEnabled -> "虚拟定位未启动"
                            state.running -> "正在移动"
                            else -> "已暂停 · 位置保持中"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.running) Color(0xFFB44A3F) else MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.5f, %.5f",
                            state.point.latitude,
                            state.point.longitude,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF66716E),
                    )
                }
                Text(
                    text = String.format(Locale.US, "%03.0f°", state.bearingDegrees),
                    style = MaterialTheme.typography.headlineSmall,
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = String.format(
                    Locale.US,
                    "速度 %.1f m/s",
                    state.configuredSpeedMetersPerSecond,
                ),
                style = MaterialTheme.typography.labelLarge,
            )
            Slider(
                value = state.configuredSpeedMetersPerSecond.toFloat().coerceIn(0.5f, 5f),
                onValueChange = { onSpeedChanged(it.toDouble()) },
                valueRange = 0.5f..5f,
                steps = 8,
            )
            if (deliveryStatus is DeliveryStatus.Error) {
                Text(
                    text = deliveryStatus.message,
                    color = Color(0xFFB44A3F),
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
            }
            OutlinedButton(onClick = onToggleOverlay, modifier = Modifier.fillMaxWidth()) {
                Text(if (overlayVisible) "关闭摇杆" else "开启摇杆")
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenLibrary, modifier = Modifier.weight(1f)) {
                    Text("收藏")
                }
                Button(
                onClick = { onSimulationEnabledChanged(!state.simulationEnabled) },
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    when {
                        state.simulationEnabled -> "停止虚拟定位"
                        else -> "启动虚拟定位"
                    },
                )
            }
            }
        }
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
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "☆",
                        color = FavoriteGold,
                        fontSize = 40.sp,
                        modifier = Modifier.clickable(onClick = onFavorite),
                    )
                    Text("×", fontSize = 32.sp, color = Color(0xFF66716E), modifier = Modifier.clickable(onClick = onDismiss))
                }
                DetailRow("坐标", String.format(Locale.US, "%.6f, %.6f", point.latitude, point.longitude))
                DetailRow("距离", String.format(Locale.US, "%.1f m", Geodesy.distanceMeters(currentPoint, point)))
                Button(onClick = onTeleport, modifier = Modifier.fillMaxWidth()) { Text("传送") }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDirect, modifier = Modifier.weight(1f)) { Text("两点") }
                    OutlinedButton(onClick = onMulti, modifier = Modifier.weight(1f)) { Text("多点") }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFF66716E))
        Text(value)
    }
}

@Composable
private fun RouteActionDialog(points: List<GeoPoint>, onDismiss: () -> Unit, onFavorite: () -> Unit) {
    val distance = points.zipWithNext { from, to -> Geodesy.distanceMeters(from, to) }.sum()
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = Color.White, tonalElevation = 8.dp) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("☆", color = FavoriteGold, fontSize = 40.sp, modifier = Modifier.clickable(onClick = onFavorite))
                    Text("×", fontSize = 32.sp, color = Color(0xFF66716E), modifier = Modifier.clickable(onClick = onDismiss))
                }
                Text("当前路线", style = MaterialTheme.typography.titleLarge)
                DetailRow("路段", "${points.size - 1}")
                DetailRow("直线距离", String.format(Locale.US, "%.1f m", distance))
                Text("点击黄色星标收藏此路线", color = Color(0xFF66716E))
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
    Surface(modifier = modifier, shape = RoundedCornerShape(18.dp), color = Color.White.copy(alpha = 0.96f)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("多点规划 · ${points.size - 1} 个目标点")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onStart) { Text("开始") }
                OutlinedButton(onClick = onSave) { Text("☆ 收藏路线", color = FavoriteGold) }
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
        Surface(Modifier.fillMaxSize(), color = Color(0xFFF6F7FA)) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("‹", fontSize = 40.sp, modifier = Modifier.clickable(onClick = onDismiss))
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
                    Modifier.fillMaxWidth().background(Color(0xFFE9EDF5), RoundedCornerShape(14.dp)),
                ) {
                    LibraryTab("地点(${points.size})", selected = !showRoutes, Modifier.weight(1f)) { showRoutes = false }
                    LibraryTab("路线(${routes.size})", selected = showRoutes, Modifier.weight(1f)) { showRoutes = true }
                }
                Spacer(Modifier.height(18.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF66716E),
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
            Text(subtitle, color = Color(0xFF66716E), style = MaterialTheme.typography.bodySmall)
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
