package com.kcorena.gpsjoystick.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kcorena.gpsjoystick.R
import com.kcorena.gpsjoystick.data.SavedRoute
import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.domain.Geodesy
import java.util.Locale

internal fun routeDistance(points: List<GeoPoint>): String {
    val meters = (1 until points.size).sumOf { Geodesy.distanceMeters(points[it - 1], points[it]) }
    return if (meters < 1000) String.format(Locale.US, "%.0f\u00A0m", meters)
    else String.format(Locale.US, "%.2f\u00A0km", meters / 1000)
}

@Composable
internal fun RouteGlyph(multi: Boolean) {
    Canvas(Modifier.size(26.dp, 20.dp)) {
        val a = Offset(4.dp.toPx(), size.height - 4.dp.toPx())
        val b = Offset(size.width - 4.dp.toPx(), 4.dp.toPx())
        val nodes = if (multi) listOf(a, Offset(size.width * .38f, b.y), Offset(size.width * .62f, a.y), b) else listOf(a, b)
        nodes.zipWithNext().forEach { (from, to) ->
            drawLine(Pine, from, to, 1.8.dp.toPx(), StrokeCap.Round)
        }
        nodes.forEach {
            drawCircle(Pine, 3.dp.toPx(), it)
            if (it != b) drawCircle(Color.White, 1.6.dp.toPx(), it)
        }
    }
}

@Composable
internal fun DialBadge(multi: Boolean? = null, icon: Int? = null) {
    Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Brush.verticalGradient(listOf(Color.White, Color(0xFFE4F2EC))))
            drawCircle(Color(0xFFCEE4D9), style = Stroke(.8.dp.toPx()))
            repeat(24) { index ->
                rotate(index * 15f) {
                    val major = index % 6 == 0
                    drawLine(if (major) Pine else Color(0xFFA1BEAF),
                        Offset(center.x, 3.dp.toPx()), Offset(center.x, (if (major) 6 else 4).dp.toPx()),
                        (if (major) 1.5f else 1f).dp.toPx(), StrokeCap.Round)
                }
            }
            if (multi == null && icon == null) {
                drawCircle(Pine, 13.dp.toPx())
                rotate(35f) {
                    val tip = androidx.compose.ui.graphics.Path().apply {
                        moveTo(center.x, center.y - 9.dp.toPx())
                        lineTo(center.x + 4.dp.toPx(), center.y + 6.dp.toPx())
                        lineTo(center.x, center.y + 3.dp.toPx())
                        lineTo(center.x - 4.dp.toPx(), center.y + 6.dp.toPx())
                        close()
                    }
                    drawPath(tip, Color.White)
                }
            }
        }
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(22.dp), tint = Pine)
        else if (multi != null) RouteGlyph(multi)
    }
}

@Composable
private fun PanelGrip() {
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp), contentAlignment = Alignment.Center) {
        Spacer(Modifier.size(34.dp, 4.dp).background(Color(0xFFB9CFC4), CircleShape))
    }
}

@Composable
internal fun RouteSummary(points: List<GeoPoint>, onSave: () -> Unit, planning: Boolean = false) {
    val distance = remember(points) { routeDistance(points) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        DialBadge(planning || points.size > 2)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(if (planning) "多点规划" else if (points.size == 2) "两点直达" else "多点路线", color = Ink, fontWeight = FontWeight.SemiBold)
            Text("全程 $distance  ·  ${points.size - 1}\u00A0段", color = Muted, fontSize = 13.sp)
        }
        PressSurface(onClick = onSave, shape = CircleShape, color = Color(0xFFE1F2E9)) {
            Row(Modifier.padding(horizontal = 13.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_star), "收藏路线", Modifier.size(18.dp), tint = Pine)
                Spacer(Modifier.width(5.dp))
                Text("收藏", color = Pine, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
internal fun PointActionPanel(
    modifier: Modifier,
    currentPoint: GeoPoint, point: GeoPoint, onDismiss: () -> Unit, onTeleport: () -> Unit,
    onDirect: () -> Unit, onMulti: () -> Unit, onFavorite: () -> Unit,
) {
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    val maxHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * .44f).dp
    Surface(
        modifier.widthIn(max = 510.dp).fillMaxWidth().heightIn(max = maxHeight),
        shape = RoundedCornerShape(28.dp), color = Mist, shadowElevation = 6.dp,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 16.dp)) {
            PanelGrip()
            Row(verticalAlignment = Alignment.CenterVertically) {
                DialBadge()
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("选中地点", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("相距 ${routeDistance(listOf(currentPoint, point))}", color = Pine, fontSize = 13.sp)
                }
                ToolIcon(R.drawable.ic_star, "收藏地点", onFavorite)
                ToolIcon(R.drawable.ic_close, "关闭", onDismiss)
            }
            Text(String.format(Locale.US, "%.6f°   %.6f°", point.latitude, point.longitude),
                Modifier.padding(vertical = 12.dp), color = Muted, fontSize = 14.sp,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(false, true).forEach { multi ->
                    PressSurface(onClick = if (multi) onMulti else onDirect, modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp), color = Color(0xFFE6F2EB)) {
                        Row(Modifier.heightIn(min = 54.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            RouteGlyph(multi)
                            Spacer(Modifier.width(8.dp))
                            Text(if (multi) "多点规划" else "两点直达", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            ActionButton(onClick = onTeleport, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("传送到此处") }
        }
    }
}

@Composable
internal fun SavedRoutePanel(
    route: SavedRoute, onBack: () -> Unit, onClose: () -> Unit, onStart: () -> Unit,
    onMapSpace: (Int) -> Unit, onFit: () -> Unit, modifier: Modifier = Modifier,
) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    val limit = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * .45f).dp
    val distance = remember(route) { routeDistance(route.points) }
    Surface(
        modifier.widthIn(max = 530.dp).fillMaxWidth().heightIn(max = limit)
            .onGloballyPositioned { onMapSpace(it.positionInRoot().y.toInt()) },
        shape = RoundedCornerShape(28.dp), color = Mist, shadowElevation = 6.dp,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DialBadge(route.points.size > 2)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text("路线预览", color = Pine, fontSize = 13.sp)
                    Text(route.name, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                ToolIcon(R.drawable.ic_focus, "查看完整路线", onFit)
                ToolIcon(R.drawable.ic_close, "关闭预览", onClose)
            }
            Text("单程 $distance  ·  ${route.points.size} 个点  ·  ${route.plan.label}",
                Modifier.padding(vertical = 12.dp), color = Muted, fontSize = 14.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton(onBack, Modifier.weight(1f), color = Color(0xFFE1F2E9), ink = Pine) { Text("返回收藏") }
                ActionButton(onStart, Modifier.weight(1.2f)) { Text("开始路线") }
            }
        }
    }
}

@Composable
internal fun RouteActionDialog(points: List<GeoPoint>, onDismiss: () -> Unit, onFavorite: () -> Unit) {
    NorthstarDialog(
        R.drawable.ic_course, if (points.size == 2) "两点直达" else "多点路线", onDismiss,
        "收藏路线", onFavorite, cancel = "返回地图",
    ) {
        Text("全程 ${routeDistance(points)}  ·  ${points.size - 1}\u00A0段", color = Ink)
        listOf("起点" to points.first(), "终点" to points.last()).forEach { (label, point) ->
            Text(String.format(Locale.US, "%s   %.5f, %.5f", label, point.latitude, point.longitude))
        }
    }
}

@Composable
internal fun MultiPointBar(
    points: List<GeoPoint>, onStart: () -> Unit, onSave: () -> Unit,
    onCancel: () -> Unit, onUndo: () -> Unit, modifier: Modifier = Modifier,
) {
    Surface(modifier.widthIn(max = 530.dp).fillMaxWidth(), RoundedCornerShape(28.dp), Mist, shadowElevation = 6.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 16.dp)) {
            PanelGrip()
            RouteSummary(points, onSave, planning = true)
            Text("点地图或搜索，添加途经点", Modifier.padding(vertical = 12.dp), color = Muted, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ActionButton(onCancel, color = Color.Transparent, ink = Pine) { Text("取消") }
                ActionButton(onUndo, enabled = points.size > 2, color = Color.Transparent, ink = Pine) { Text("撤销") }
                ActionButton(onClick = onStart, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("开始") }
            }
        }
    }
}

@Composable
internal fun TeleportDialog(from: GeoPoint, to: GeoPoint, routing: Boolean, dismiss: () -> Unit, confirm: () -> Unit) {
    NorthstarDialog(R.drawable.ic_course, "传送虚拟位置？", dismiss, "确认传送", confirm) {
        Text("距当前位置 ${routeDistance(listOf(from, to))}")
        Coordinates(to)
        if (routing) Text("传送会结束当前路线。", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun RouteActions(running: Boolean, toggle: () -> Unit, end: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ActionButton(toggle, Modifier.weight(1f).heightIn(min = 46.dp),
            color = Color(0xFFDDF2E8), ink = Pine,
            contentPadding = PaddingValues(horizontal = 6.dp)) {
            Text(if (running) "暂停路线" else "继续路线")
        }
        ActionButton(end, Modifier.weight(1f).heightIn(min = 46.dp),
            color = Color(0xFFF9EAE5), ink = Color(0xFFA13D31),
            contentPadding = PaddingValues(horizontal = 6.dp)) {
            Icon(painterResource(R.drawable.ic_end_route), null, Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("结束路线")
        }
    }
}
