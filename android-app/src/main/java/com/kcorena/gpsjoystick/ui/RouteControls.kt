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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.kcorena.gpsjoystick.R
import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.domain.Geodesy
import java.util.Locale

internal fun routeDistance(points: List<GeoPoint>): String {
    val meters = (1 until points.size).sumOf { Geodesy.distanceMeters(points[it - 1], points[it]) }
    return if (meters < 1000) String.format(Locale.US, "%.0f m", meters)
    else String.format(Locale.US, "%.2f km", meters / 1000)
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
private fun DialBadge(multi: Boolean? = null) {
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
            if (multi == null) {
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
        if (multi != null) RouteGlyph(multi)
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
            Text("全程 $distance  ·  ${points.size - 1} 段", color = Muted, fontSize = 13.sp)
        }
        Surface(onClick = onSave, shape = CircleShape, color = Color(0xFFE1F2E9)) {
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
                    Surface(onClick = if (multi) onMulti else onDirect, modifier = Modifier.weight(1f),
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
            Button(onClick = onTeleport, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("传送到此处") }
        }
    }
}

@Composable
internal fun RouteActionDialog(points: List<GeoPoint>, onDismiss: () -> Unit, onFavorite: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(26.dp), color = Mist) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                RouteSummary(points, onFavorite)
                Spacer(Modifier.height(14.dp))
                HorizontalDivider()
                listOf("起点" to points.first(), "终点" to points.last()).forEach { (label, point) ->
                    Text(String.format(Locale.US, "%s   %.5f, %.5f", label, point.latitude, point.longitude),
                        Modifier.padding(top = 12.dp), color = Muted, fontSize = 14.sp)
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("返回地图") }
            }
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
            Text("轻点地图或搜索地点，继续添加途经点", Modifier.padding(vertical = 12.dp), color = Muted, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onCancel) { Text("取消") }
                TextButton(onClick = onUndo, enabled = points.size > 2) { Text("撤销") }
                Button(onClick = onStart, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("开始") }
            }
        }
    }
}

@Composable
internal fun TeleportDialog(from: GeoPoint, to: GeoPoint, routing: Boolean, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("传送到图钉位置？") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(String.format(Locale.US, "%.6f, %.6f", to.latitude, to.longitude))
                Text("距离当前位置 ${routeDistance(listOf(from, to))}", color = Muted)
                if (routing) Text("传送会结束当前路线。", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton(confirm) { Text("确认传送") } },
        dismissButton = { TextButton(dismiss) { Text("取消") } },
    )
}

@Composable
internal fun RouteActions(running: Boolean, toggle: () -> Unit, end: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledTonalButton(toggle, Modifier.weight(1f).heightIn(min = 46.dp),
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFFDDF2E8), contentColor = Pine),
            contentPadding = PaddingValues(horizontal = 6.dp)) {
            Text(if (running) "暂停路线" else "继续路线")
        }
        FilledTonalButton(end, Modifier.weight(1f).heightIn(min = 46.dp),
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFFF9EAE5), contentColor = Color(0xFFA13D31)),
            contentPadding = PaddingValues(horizontal = 6.dp)) {
            Icon(painterResource(R.drawable.ic_end_route), null, Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("结束路线")
        }
    }
}
