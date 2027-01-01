package com.kcorena.gpsjoystick.ui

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
            R.drawable.ic_reset_origin, "以当前位置为起点？", { restoring = false },
            "移到当前位置", { restoring = false; onDevice() },
        ) { Text("结束当前移动，将虚拟位置移到手机所在处，并在地图上居中。") }
    }
    var focusing by rememberSaveable { mutableStateOf(false) }
    var viewingPin by rememberSaveable(pinnedPoint) { mutableStateOf(false) }
    if (viewingPin && pinnedPoint != null) {
        NorthstarDialog(
            R.drawable.ic_pin_target, "查看图钉位置？", { viewingPin = false },
            "图钉居中", { viewingPin = false; onFocusPin(pinnedPoint) },
        ) {
            Text("仅移动视角，虚拟位置不变。")
            Coordinates(pinnedPoint)
        }
    }
    if (focusing && virtual) {
        NorthstarDialog(
            R.drawable.ic_focus, "回到虚拟位置？", { focusing = false },
            "回到当前位置", { focusing = false; onFocusCurrent() },
        ) {
            Text("回到当前位置，保留图钉。")
            Coordinates(currentPoint)
        }
    }
    Surface(modifier = modifier, shape = CircleShape, color = Mist, shadowElevation = 4.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ToolIcon(R.drawable.ic_pin_target, "查看图钉位置", { viewingPin = true }, enabled = pinnedPoint != null)
            HorizontalDivider(Modifier.width(22.dp))
            ToolIcon(R.drawable.ic_focus, "回到当前虚拟位置", { focusing = true }, enabled = virtual && !busy)
            HorizontalDivider(Modifier.width(22.dp))
            if (virtual) {
                ToolIcon(R.drawable.ic_reset_origin, "将虚拟位置移到手机所在处", { restoring = true }, enabled = !busy)
            } else {
                RoundControl({}, enabled = false) {
                    Icon(painterResource(R.drawable.ic_real_position), "虚拟定位已关闭", tint = DeviceBlue)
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
                    ToolIcon(R.drawable.ic_back, "收起搜索", ::close)
                    BasicTextField(
                        query, { query = it; onSuggest(it.trim()) },
                        Modifier.weight(1f).focusRequester(requester),
                        singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
                        cursorBrush = SolidColor(Pine),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit() }),
                        decorationBox = { field ->
                            if (query.isEmpty()) Text("地址或纬度, 经度", color = Muted, maxLines = 1)
                            field()
                        },
                    )
                    if (query.isNotEmpty()) ToolIcon(R.drawable.ic_close, "清空输入", {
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
                            Text("搜索地点或坐标", color = Muted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    VerticalDivider(Modifier.height(21.dp))
                    ToolIcon(R.drawable.ic_save, "收藏与路线", onLibrary)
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
        stopping -> "正在停止虚拟定位"
        locating -> "获取当前位置…"
        failed -> "停止未确认"
        real -> device.message
        deliveryStatus is DeliveryStatus.Error -> "定位异常"
        deliveryStatus is DeliveryStatus.Starting -> "连接中"
        !enabled -> "定位已关闭"
        state.running -> "移动中"
        else -> "已暂停"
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
                onClickLabel = if (expanded) "收起控制面板" else "展开控制面板",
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
                                    ?: if (real) "虚拟定位已关闭" else "正在核实定位状态",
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
                is DeliveryStatus.StopFailed -> deliveryStatus.message
                is DeliveryStatus.Error -> deliveryStatus.message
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
                        if (real) {
                            ActionButton(onDevice, Modifier.weight(1f).heightIn(min = 48.dp),
                                color = Color(0xFFE1EEFD), ink = DeviceBlue,
                                contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Icon(painterResource(R.drawable.ic_real_position), null, Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("真实位置")
                            }
                        } else if (enabled && !stopping && !failed) ActionButton(
                            onClick = onToggleOverlay, modifier = Modifier.weight(1f).feedbackOnTouch(host).heightIn(min = 48.dp),
                            color = surface, ink = Ink,
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            Icon(painterResource(R.drawable.ic_dial), null, Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (overlayVisible) "收起摇杆" else "开启摇杆")
                        }
                        ActionButton(
                            onClick = { onSimulationEnabledChanged(!enabled && !failed) },
                            enabled = !stopping && (enabled || !locating),
                            modifier = Modifier.weight(1.16f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            Text(when {
                                stopping -> "正在停止…"
                                failed -> "重试停止"
                                enabled -> "停止虚拟定位"
                                else -> "启动虚拟定位"
                            })
                        }
                    }
                }
            }
        }
    }
}
