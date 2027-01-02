package com.kcorena.gpsjoystick.ui

import com.kcorena.gpsjoystick.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kcorena.gpsjoystick.NorthstarApplication
import com.kcorena.gpsjoystick.domain.WalkPlan
import com.kcorena.gpsjoystick.domain.WalkStatus
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kcorena.gpsjoystick.R
import com.kcorena.gpsjoystick.data.PlaceSearchResult
import com.kcorena.gpsjoystick.domain.JoystickMath
import com.kcorena.gpsjoystick.domain.LocationState
import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.location.DeliveryStatus
import java.util.Locale

import com.kcorena.gpsjoystick.location.DevicePosition

internal val DeviceBlue = Color(0xFF276FCC)
internal val Pine = Color(0xFF066553)
internal val Ink = Color(0xFF103D33)
internal val Muted = Color(0xFF506D64)
internal val Mist = Color(0xFAFBFFFC)

@Composable
internal fun ToolIcon(icon: Int, label: String, action: () -> Unit, tint: Color = Pine, enabled: Boolean = true) {
    RoundControl(action, enabled) {
        Icon(painterResource(icon), label, tint = if (enabled) tint else Muted)
    }
}

@Composable
internal fun KeepDialogClear() {
    val app = LocalContext.current.applicationContext as? NorthstarApplication ?: return
    LifecycleResumeEffect(app) {
        app.foregroundDialogs.value++
        onPauseOrDispose { app.foregroundDialogs.value-- }
    }
}

@Composable
internal fun MapUtilityButtons(
    onFocusCurrent: () -> Unit,
    modifier: Modifier = Modifier,
    currentPoint: GeoPoint,
    pinnedPoint: GeoPoint?,
    onFocusPin: (GeoPoint) -> Unit,
    virtual: Boolean,
    busy: Boolean,
    onDevice: () -> Unit,
) {
    var restoring by rememberSaveable { mutableStateOf(false) }
    if (restoring && virtual && !busy) {
        NorthstarDialog(
            R.drawable.ic_reset_origin, tr(R.string.return_title), { restoring = false },
            tr(R.string.return_confirm), { restoring = false; onDevice() },
        ) { Text(tr(R.string.return_body)) }
    }
    var focusing by rememberSaveable { mutableStateOf(false) }
    var viewingPin by rememberSaveable(pinnedPoint) { mutableStateOf(false) }
    if (viewingPin && pinnedPoint != null) {
        NorthstarDialog(
            R.drawable.ic_pin_target, tr(R.string.pin_title), { viewingPin = false },
            tr(R.string.pin_focus), { viewingPin = false; onFocusPin(pinnedPoint) },
        ) {
            Text(tr(R.string.pan_only))
            Coordinates(pinnedPoint)
        }
    }
    if (focusing && virtual) {
        NorthstarDialog(
            R.drawable.ic_focus, tr(R.string.focus_title), { focusing = false },
            tr(R.string.focus_action), { focusing = false; onFocusCurrent() },
        ) {
            Text(tr(R.string.pan_body))
            Coordinates(currentPoint)
        }
    }
    Surface(modifier = modifier, shape = CircleShape, color = Mist, shadowElevation = 4.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ToolIcon(R.drawable.ic_pin_target, tr(R.string.view_pin), { viewingPin = true }, enabled = pinnedPoint != null)
            HorizontalDivider(Modifier.width(22.dp))
            ToolIcon(R.drawable.ic_focus, tr(R.string.view_virtual), { focusing = true }, enabled = virtual && !busy)
            HorizontalDivider(Modifier.width(22.dp))
            if (virtual) {
                ToolIcon(R.drawable.ic_reset_origin, tr(R.string.reset_origin), { restoring = true }, enabled = !busy)
            } else {
                RoundControl({}, enabled = false) {
                    Icon(painterResource(R.drawable.ic_real_position), tr(R.string.mock_off), tint = DeviceBlue)
                }
            }
        }
    }
}

@Composable
internal fun PlaceSearch(
    results: List<PlaceSearchResult>,
    message: String?,
    onSearch: (String) -> Unit,
    onResult: (PlaceSearchResult) -> Unit,
    onClear: () -> Unit,
    onLibrary: () -> Unit,
    modifier: Modifier = Modifier,
    onSuggest: (String) -> Unit = {},
) {
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    if (settingsOpen) SettingsPage { settingsOpen = false }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    fun close() {
        editing = false
        query = ""
        focus.clearFocus()
        onClear()
    }
    fun submit() {
        if (query.isNotBlank()) {
            onSearch(query.trim())
            focus.clearFocus()
        }
    }
    androidx.activity.compose.BackHandler(enabled = editing) { close() }
    Surface(modifier.widthIn(max = 530.dp).fillMaxWidth(), RoundedCornerShape(26.dp), Mist, shadowElevation = 5.dp) {
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                if (editing) {
                    ToolIcon(R.drawable.ic_back, tr(R.string.close_search), ::close)
                    BasicTextField(
                        query, { query = it; onSuggest(it.trim()) },
                        Modifier.weight(1f).focusRequester(requester),
                        singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
                        cursorBrush = SolidColor(Pine),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit() }),
                        decorationBox = { field ->
                            if (query.isEmpty()) Text(tr(R.string.search_address), color = Muted, maxLines = 1)
                            field()
                        },
                    )
                    if (query.isNotEmpty()) ToolIcon(R.drawable.ic_close, tr(R.string.clear_search), {
                        query = ""
                        onClear()
                        requester.requestFocus()
                    })
                    LaunchedEffect(Unit) { requester.requestFocus() }
                } else {
                    PressSurface({ editing = true }, Modifier.weight(1f), shape = CircleShape) {
                        Row(Modifier.heightIn(min = 50.dp).padding(start = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(painterResource(R.drawable.ic_search), null, tint = Pine)
                            Spacer(Modifier.width(10.dp))
                            BoxWithConstraints {
                                val hint = if (maxWidth < (156 * LocalDensity.current.fontScale).dp)
                                    R.string.search_short else R.string.search_hint
                                Text(tr(hint), color = Muted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    VerticalDivider(Modifier.height(21.dp))
                    ToolIcon(R.drawable.ic_save, tr(R.string.open_library), onLibrary)
                    ToolIcon(R.drawable.ic_settings, tr(R.string.settings), { settingsOpen = true })
                    Spacer(Modifier.width(4.dp))
                }
            }
            if (editing) {
                Column(Modifier.heightIn(max = 252.dp).verticalScroll(rememberScrollState())) {
                    message?.let { Text(it, Modifier.padding(16.dp), color = Muted) }
                    results.forEach { result ->
                        HorizontalDivider(Modifier.padding(horizontal = 18.dp))
                        PressSurface({ close(); onResult(result) }, Modifier.fillMaxWidth()) {
                            Text(result.name, Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                                color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (results.any { it.fromOsm }) {
                        Text("© OpenStreetMap contributors", Modifier.padding(16.dp), color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedRail(value: Float, change: (Double) -> Unit) {
    val measurer = rememberTextMeasurer(cacheSize = 10)
    val density = LocalDensity.current
    val style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum", fontSize = 26.sp,
        fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
    val numberWidth = remember(measurer, style, density) {
        val pixels = (1..10).maxOf { measurer.measure(String.format(Locale.US, "%.1f", it / 2.0), style).size.width }
        with(density) { pixels.toDp() + 4.dp }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(String.format(Locale.US, "%.1f", value), Modifier.width(numberWidth),
            color = Ink, style = style, maxLines = 1, softWrap = false,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
        Text(" m/s", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 7.dp))
        Spacer(Modifier.width(12.dp))
        SpeedSlider(value, change, Modifier.weight(1f))
    }
}

@Composable
internal fun StatusCard(
    state: LocationState,
    deliveryStatus: DeliveryStatus,
    onSpeedChanged: (Double) -> Unit,
    onSimulationEnabledChanged: (Boolean) -> Unit,
    overlayVisible: Boolean,
    onToggleOverlay: () -> Unit,
    modifier: Modifier = Modifier,
    route: List<GeoPoint> = emptyList(),
    walkPlan: WalkPlan,
    walkStatus: WalkStatus,
    onPlan: (WalkPlan) -> Unit,
    onSaveRoute: () -> Unit = {},
    onToggleRoute: () -> Unit = {},
    onEndRoute: () -> Unit = {},
    device: DevicePosition = DevicePosition(),
    locating: Boolean = false,
    onDevice: () -> Unit = {},
) {
    val host = LocalView.current
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 520
    var expanded by rememberSaveable(compact) { mutableStateOf(!compact) }
    val enabled = state.simulationEnabled
    val stopping = deliveryStatus == DeliveryStatus.Stopping
    val failed = deliveryStatus is DeliveryStatus.StopFailed
    val real = !enabled && deliveryStatus == DeliveryStatus.Inactive
    val angle = JoystickMath.displayDegrees(if (real) device.bearing?.toDouble() ?: 0.0 else state.bearingDegrees)
    val point = if (real) device.point else state.point.takeIf { enabled && !stopping && !failed }
    val status = when {
        stopping -> tr(R.string.stopping)
        locating -> tr(R.string.locating)
        failed -> tr(R.string.stop_unconfirmed)
        real -> tr(device.message)
        deliveryStatus is DeliveryStatus.Error -> tr(R.string.location_error)
        deliveryStatus is DeliveryStatus.Starting -> tr(R.string.connecting)
        !enabled -> tr(R.string.location_off)
        state.running -> tr(R.string.moving)
        else -> tr(R.string.paused)
    }
    val statusColor by animateColorAsState(
        if (deliveryStatus is DeliveryStatus.Error || failed) Color(0xFFAC432F)
        else if (real) DeviceBlue else if (state.running) Pine else Muted,
        tween(140), label = "Session status",
    )
    Surface(modifier.widthIn(max = 530.dp).fillMaxWidth(), RoundedCornerShape(28.dp), Mist, shadowElevation = 6.dp) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            PressSurface(
                { expanded = !expanded },
                onClickLabel = if (expanded) tr(R.string.collapse_panel) else tr(R.string.expand_panel),
                modifier = Modifier.fillMaxWidth().pointerInput(Unit) {
                    var dy = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dy = 0f },
                        onDragEnd = { if (kotlin.math.abs(dy) > 12.dp.toPx()) expanded = dy < 0 },
                    ) { _, delta -> dy += delta }
                },
            ) {
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 9.dp, bottom = 10.dp)) {
                    Box(Modifier.align(Alignment.CenterHorizontally).size(34.dp, 4.dp).background(Color(0xFFB9CFC4), CircleShape))
                    Spacer(Modifier.height(9.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(statusColor, CircleShape))
                                Spacer(Modifier.width(7.dp))
                                Text(status, color = statusColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                if (!expanded && enabled) {
                                    Text(String.format(Locale.US, "  %.1f\u00A0m/s", state.configuredSpeedMetersPerSecond),
                                        color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Text(
                                point?.let { String.format(Locale.US, "%.5f, %.5f", it.latitude, it.longitude) }
                                    ?: if (real) tr(R.string.mock_off) else tr(R.string.verifying),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = Muted,
                            )
                        }
                        if (point != null && (!real || device.bearing != null)) {
                            Icon(painterResource(R.drawable.ic_course), null, Modifier.rotate(angle.toFloat()), tint = statusColor)
                            Text(String.format(Locale.US, " %03d°", angle), fontSize = 21.sp, fontWeight = FontWeight.Medium, color = Ink)
                        }
                    }
                }
            }
            if (route.size >= 2) {
                Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 8.dp)) {
                    HorizontalDivider(Modifier.padding(bottom = 10.dp))
                    RouteSummary(route, onSaveRoute)
                    WalkOptions(walkPlan, walkStatus, onPlan)
                    RouteActions(state.running, onToggleRoute, onEndRoute)
                }
            }
            val error = when (deliveryStatus) {
                is DeliveryStatus.StopFailed -> deliveryStatus.detail ?: tr(deliveryStatus.reason)
                is DeliveryStatus.Error -> deliveryStatus.detail ?: tr(deliveryStatus.reason)
                else -> null
            }
            if (error != null) {
                Text(error, Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(210), expandFrom = Alignment.Bottom),
                exit = shrinkVertically(tween(160), shrinkTowards = Alignment.Bottom),
            ) {
                Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 15.dp)) {
                    if (enabled && !stopping) SpeedRail(state.configuredSpeedMetersPerSecond.toFloat().coerceIn(.5f, 5f), onSpeedChanged)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val surface by animateColorAsState(
                            if (overlayVisible) Color(0xFFBAEAD6) else Color(0xFFE6F2EB), tween(150), label = "Joystick",
                        )
                        val showIcon = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width >=
                            with(LocalDensity.current) { 356.dp.toPx() * fontScale }
                        if (real) {
                            ActionButton(onDevice, Modifier.weight(1f).heightIn(min = 48.dp),
                                color = Color(0xFFE1EEFD), ink = DeviceBlue,
                                contentPadding = PaddingValues(horizontal = 6.dp)) {
                                if (showIcon) {
                                    Icon(painterResource(R.drawable.ic_real_position), null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(5.dp))
                                }
                                Text(tr(R.string.device_position))
                            }
                        } else if (enabled && !stopping && !failed) ActionButton(
                            onClick = onToggleOverlay, modifier = Modifier.weight(1f).feedbackOnTouch(host).heightIn(min = 48.dp),
                            color = surface, ink = Ink,
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            if (showIcon) {
                                Icon(painterResource(R.drawable.ic_dial), null, Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                            }
                            Text(if (overlayVisible) tr(R.string.hide_joystick) else tr(R.string.show_joystick))
                        }
                        ActionButton(
                            onClick = { onSimulationEnabledChanged(!enabled && !failed) },
                            enabled = !stopping && (enabled || !locating),
                            modifier = Modifier.weight(1.16f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            Text(when {
                                stopping -> tr(R.string.stopping_brief)
                                failed -> tr(R.string.retry_stop)
                                enabled -> tr(R.string.stop_mock)
                                else -> tr(R.string.start_mock)
                            })
                        }
                    }
                }
            }
        }
    }
}
