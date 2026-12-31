package com.kcorena.gpsjoystick.ui

import androidx.compose.foundation.Canvas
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
        val nodes = if (multi) listOf(a, Offset(a.x, b.y), Offset(b.x, a.y), b) else listOf(a, b)
        nodes.zipWithNext().forEach { (from, to) ->
            drawLine(Pine, from, to, 1.8.dp.toPx(), StrokeCap.Round)
        }
        nodes.forEach {
            drawCircle(Pine, 3.5.dp.toPx(), it)
            if (it != b) drawCircle(Color.White, 1.8.dp.toPx(), it)
        }
    }
}

@Composable
internal fun RouteSummary(points: List<GeoPoint>, onSave: () -> Unit, planning: Boolean = false) {
    val distance = remember(points) { routeDistance(points) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RouteGlyph(planning || points.size > 2)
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
        Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("选中地点", Modifier.weight(1f), color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                ToolIcon(R.drawable.ic_star, "收藏地点", onFavorite)
                ToolIcon(R.drawable.ic_close, "关闭", onDismiss)
            }
            Text(String.format(Locale.US, "%.6f, %.6f", point.latitude, point.longitude), color = Muted, fontSize = 14.sp)
            Text("距当前位置 ${routeDistance(listOf(currentPoint, point))}", color = Pine, fontSize = 14.sp)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(false, true).forEach { multi ->
                    Surface(onClick = if (multi) onMulti else onDirect, modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp), color = Color(0xFFE6F2EB)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            RouteGlyph(multi)
                            Text(if (multi) "多点规划" else "两点直达", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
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
        Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp)) {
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
