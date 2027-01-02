package com.kcorena.gpsjoystick.ui

import com.kcorena.gpsjoystick.AppLanguage

import com.kcorena.gpsjoystick.tr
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
import androidx.compose.ui.platform.LocalConfiguration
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
            Text(if (planning) tr(R.string.plan_route) else if (points.size == 2) tr(R.string.direct) else tr(R.string.multi), color = Ink, fontWeight = FontWeight.SemiBold)
            Text(distanceAndLegs(distance, points.size - 1), color = Muted, fontSize = 13.sp)
        }
        PressSurface(onClick = onSave, shape = CircleShape, color = Color(0xFFE1F2E9)) {
            Row(Modifier.padding(horizontal = 13.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_star), tr(R.string.save_route), Modifier.size(18.dp), tint = Pine)
                Spacer(Modifier.width(5.dp))
                Text(tr(R.string.favorite), color = Pine, fontSize = 14.sp, fontWeight = FontWeight.Medium)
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
    val screen = LocalConfiguration.current
    val compact = screen.screenWidthDp < 340 * screen.fontScale
    val maxHeight = (screen.screenHeightDp * (.44f * screen.fontScale).coerceIn(.44f, .68f)).dp
    Surface(
        modifier.widthIn(max = 510.dp).fillMaxWidth().heightIn(max = maxHeight),
        shape = RoundedCornerShape(28.dp), color = Mist, shadowElevation = 6.dp,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 16.dp)) {
            PanelGrip()
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!compact) {
                    DialBadge()
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(tr(R.string.selected_place), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(tr(R.string.away, routeDistance(listOf(currentPoint, point))), color = Pine, fontSize = 13.sp)
                }
                ToolIcon(R.drawable.ic_star, tr(R.string.save_place), onFavorite)
                ToolIcon(R.drawable.ic_close, tr(R.string.close), onDismiss)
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
                            if (!compact) {
                                RouteGlyph(multi)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(if (multi) tr(R.string.plan_route) else tr(R.string.direct), color = Ink,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            ActionButton(onClick = onTeleport, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(tr(R.string.teleport_here)) }
        }
    }
}

@Composable
internal fun SavedRoutePanel(
    route: SavedRoute, onBack: () -> Unit, onClose: () -> Unit, onStart: () -> Unit,
    onMapSpace: (Int) -> Unit, onFit: () -> Unit, modifier: Modifier = Modifier,
) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    val screen = LocalConfiguration.current
    val compact = screen.screenWidthDp < 340 * screen.fontScale
    val limit = (screen.screenHeightDp * (.45f * screen.fontScale).coerceIn(.45f, .62f)).dp
    val distance = remember(route) { routeDistance(route.points) }
    Surface(
        modifier.widthIn(max = 530.dp).fillMaxWidth().heightIn(max = limit)
            .onGloballyPositioned { onMapSpace(it.positionInRoot().y.toInt()) },
        shape = RoundedCornerShape(28.dp), color = Mist, shadowElevation = 6.dp,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!compact) {
                    DialBadge(route.points.size > 2)
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(tr(R.string.preview), color = Pine, fontSize = 13.sp)
                    Text(route.name, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                ToolIcon(R.drawable.ic_focus, tr(R.string.route_fit), onFit)
                ToolIcon(R.drawable.ic_close, tr(R.string.close_preview), onClose)
            }
            Text(AppLanguage.quantity(R.plurals.preview_summary, route.points.size, distance, route.plan.label),
                Modifier.padding(vertical = 12.dp), color = Muted, fontSize = 14.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton(onBack, Modifier.weight(1f), color = Color(0xFFE1F2E9), ink = Pine) { Text(tr(R.string.back_library)) }
                ActionButton(onStart, Modifier.weight(1.2f)) { Text(tr(R.string.start_route)) }
            }
        }
    }
}

@Composable
internal fun RouteActionDialog(points: List<GeoPoint>, onDismiss: () -> Unit, onFavorite: () -> Unit) {
    NorthstarDialog(
        R.drawable.ic_course, if (points.size == 2) tr(R.string.direct) else tr(R.string.multi), onDismiss,
        tr(R.string.save_route), onFavorite, cancel = tr(R.string.back_map),
    ) {
        Text(distanceAndLegs(routeDistance(points), points.size - 1), color = Ink)
        listOf(tr(R.string.origin) to points.first(), tr(R.string.destination) to points.last()).forEach { (label, point) ->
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
            Text(tr(R.string.add_points), Modifier.padding(vertical = 12.dp), color = Muted, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ActionButton(onCancel, color = Color.Transparent, ink = Pine) { Text(tr(R.string.cancel)) }
                ActionButton(onUndo, enabled = points.size > 2, color = Color.Transparent, ink = Pine) { Text(tr(R.string.undo)) }
                ActionButton(onClick = onStart, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(tr(R.string.start)) }
            }
        }
    }
}

@Composable
internal fun TeleportDialog(from: GeoPoint, to: GeoPoint, routing: Boolean, dismiss: () -> Unit, confirm: () -> Unit) {
    NorthstarDialog(R.drawable.ic_course, tr(R.string.teleport_title), dismiss, tr(R.string.teleport), confirm) {
        Text(tr(R.string.distance_from, routeDistance(listOf(from, to))))
        Coordinates(to)
        if (routing) Text(tr(R.string.end_on_teleport), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun RouteActions(running: Boolean, toggle: () -> Unit, end: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ActionButton(toggle, Modifier.weight(1f).heightIn(min = 46.dp),
            color = Color(0xFFDDF2E8), ink = Pine,
            contentPadding = PaddingValues(horizontal = 6.dp)) {
            Text(if (running) tr(R.string.pause_route) else tr(R.string.resume_route))
        }
        ActionButton(end, Modifier.weight(1f).heightIn(min = 46.dp),
            color = Color(0xFFF9EAE5), ink = Color(0xFFA13D31),
            contentPadding = PaddingValues(horizontal = 6.dp)) {
            Icon(painterResource(R.drawable.ic_end_route), null, Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(tr(R.string.end_route))
        }
    }
}

private fun distanceAndLegs(distance: String, legs: Int) =
    AppLanguage.quantity(R.plurals.distance_legs, legs, distance)
