package com.kcorena.gpsjoystick.ui

import com.kcorena.gpsjoystick.AppLanguage
import com.kcorena.gpsjoystick.tr
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kcorena.gpsjoystick.R
import com.kcorena.gpsjoystick.data.SavedPoint
import com.kcorena.gpsjoystick.data.ExportFormat
import com.kcorena.gpsjoystick.data.SavedRoute
import java.text.Collator
import java.util.Locale

internal enum class LibraryOrder(val label: Int) {
    NEWEST(R.string.newest), OLDEST(R.string.oldest), AZ(R.string.ascending), ZA(R.string.descending),
}

// Storage is append-only for new favorites. Renames keep their original position.
internal fun <T> libraryItems(source: List<T>, order: LibraryOrder, search: String, name: (T) -> String): List<T> {
    val query = search.trim()
    val items = if (query.isEmpty()) source else source.filter { name(it).contains(query, ignoreCase = true) }
    val collator = Collator.getInstance(AppLanguage.locale).apply { strength = Collator.PRIMARY }
    return when (order) {
        LibraryOrder.NEWEST -> items.asReversed()
        LibraryOrder.OLDEST -> items
        LibraryOrder.AZ -> items.sortedWith { a, b -> collator.compare(name(a), name(b)) }
        LibraryOrder.ZA -> items.sortedWith { a, b -> collator.compare(name(b), name(a)) }
    }
}

@Composable
internal fun LibraryPage(
    points: List<SavedPoint>, routes: List<SavedRoute>, onClose: () -> Unit,
    usePoint: (SavedPoint) -> Unit, useRoute: (SavedRoute) -> Unit,
    renamePoint: (String) -> Unit, renameRoute: (String) -> Unit,
    deletePoint: (String) -> Unit, deleteRoute: (String) -> Unit,
    onImport: () -> Unit, onExport: (ExportFormat) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("library_view", Context.MODE_PRIVATE) }
    var order by rememberSaveable {
        mutableStateOf(LibraryOrder.entries.firstOrNull { it.name == prefs.getString("order", "") } ?: LibraryOrder.NEWEST)
    }
    var showRoutes by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    var exporting by rememberSaveable { mutableStateOf(false) }
    if (exporting) NorthstarDialog(R.drawable.ic_export, tr(R.string.export_title), { exporting = false }) {
        Text(tr(R.string.counts, points.size, routes.size), color = Muted)
        ExportFormat.entries.forEach { format ->
            PressSurface(onClick = { exporting = false; onExport(format) },
                shape = RoundedCornerShape(16.dp), color = Color(0xFFEAF4EE)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(tr(format.label), color = Pine, fontWeight = FontWeight.SemiBold)
                    Text(tr(format.detail), style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        }
    }
    var sorting by remember { mutableStateOf(false) }
    // A new sort starts at its first row in the same frame. Reusing the old state
    // anchors its first visible key, then jumps once more when scrolling to zero.
    val listState = key(order, search, showRoutes) { rememberLazyListState() }
    val places = remember(points, order, search, AppLanguage.locale) { libraryItems(points, order, search) { it.name } }
    val walks = remember(routes, order, search, AppLanguage.locale) { libraryItems(routes, order, search) { it.name } }
    var expanded by rememberSaveable(order, search, showRoutes) { mutableStateOf<String?>(null) }
    fun toggle(key: String) { expanded = if (expanded == key) null else key }
    val count = if (showRoutes) routes.size else points.size
    var previousCount by rememberSaveable { mutableIntStateOf(count) }
    LaunchedEffect(count) {
        if (count > previousCount) listState.scrollToItem(0)
        previousCount = count
    }

    Surface(Modifier.fillMaxSize(), color = Color(0xFFFBFDFB)) {
        Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
            LibraryHeader(onClose, onImport) { exporting = true }
            Row(Modifier.fillMaxWidth().background(Color(0xFFEAF2ED), RoundedCornerShape(16.dp))
                .heightIn(min = 48.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_search), null, Modifier.size(19.dp), tint = Muted)
                BasicTextField(search, { search = it }, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp),
                    singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
                    decorationBox = { field ->
                        if (search.isEmpty()) Text(tr(R.string.search_favorites), fontSize = 15.sp, color = Muted)
                        field()
                    })
                if (search.isNotEmpty()) ToolIcon(R.drawable.ic_close, tr(R.string.clear), { search = "" })
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TabButton(tr(R.string.places), places.size, !showRoutes) { showRoutes = false }
                Spacer(Modifier.width(12.dp))
                TabButton(tr(R.string.routes), walks.size, showRoutes) { showRoutes = true }
                Spacer(Modifier.weight(1f))
                Box {
                    ToolIcon(R.drawable.ic_sort, tr(R.string.sort_order, tr(order.label)), { sorting = true })
                    val menuStyle = MaterialTheme.typography.bodyLarge
                    val longest = LibraryOrder.entries.maxOf { textWidth(tr(it.label), menuStyle) }
                    // Reserve the checkmark on every row, independent of the active sort.
                    DropdownMenu(sorting, { sorting = false }, modifier = Modifier.width((longest + 72.dp).coerceAtLeast(172.dp)),
                        shape = RoundedCornerShape(20.dp), containerColor = Mist) {
                        LibraryOrder.entries.forEach { item ->
                            PressSurface({
                                order = item
                                prefs.edit().putString("order", item.name).apply()
                                sorting = false
                            }, Modifier.padding(horizontal = 6.dp).fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(tr(item.label), Modifier.weight(1f), style = menuStyle, color = if (order == item) Pine else Ink)
                                    Spacer(Modifier.width(10.dp))
                                    Box(Modifier.size(21.dp)) {
                                        if (item == order) Icon(painterResource(R.drawable.ic_confirm), null, tint = Pine)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = Color(0xFFDCE7E0))
            LazyColumn(Modifier.weight(1f), state = listState) {
                if (if (showRoutes) walks.isEmpty() else places.isEmpty()) item {
                    Text(if (search.isNotBlank()) tr(R.string.nothing_found) else tr(R.string.empty_favorites),
                        Modifier.padding(vertical = 36.dp), color = Muted)
                }
                if (showRoutes) items(walks, key = { "r" + it.id }) { route ->
                    val distance = remember(route) { routeDistance(route.points) }
                    LibraryRow(route.name, AppLanguage.quantity(R.plurals.route_summary, route.points.size, distance, route.plan.label), true,
                        expanded == "r" + route.id, { toggle("r" + route.id) }, { useRoute(route) },
                        { renameRoute(route.id) }, { deleteRoute(route.id) })
                } else items(places, key = { "p" + it.id }) { point ->
                    LibraryRow(point.name, String.format(Locale.US, "%.5f, %.5f", point.point.latitude, point.point.longitude),
                        false, expanded == "p" + point.id, { toggle("p" + point.id) },
                        { usePoint(point) }, { renamePoint(point.id) }, { deletePoint(point.id) })
                }
            }
        }
    }
}

@Composable
private fun TabButton(title: String, count: Int, active: Boolean, select: () -> Unit) {
    PressSurface(select) {
        Column(Modifier.padding(horizontal = 4.dp)) {
            Row(Modifier.heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = if (active) Pine else Muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("  $count", color = Muted, fontSize = 12.sp)
            }
            Box(Modifier.size(28.dp, 3.dp).background(if (active) Pine else Color.Transparent, RoundedCornerShape(3.dp)))
        }
    }
}

@Composable
private fun LibraryRow(
    name: String, detail: String, route: Boolean, expanded: Boolean,
    toggle: () -> Unit, use: () -> Unit, rename: () -> Unit, delete: () -> Unit,
) {
    var deleting by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (expanded) 90f else -90f, tween(220), label = "disclosure")
    Column(Modifier.fillMaxWidth().background(
        if (expanded) Color(0xFFEDF6F0) else Color.Transparent, RoundedCornerShape(22.dp),
    )) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PressSurface(use, Modifier.weight(1f), onClickLabel = if (route) tr(R.string.route_preview) else tr(R.string.view_on_map)) {
                Row(Modifier.heightIn(min = 76.dp).padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).background(if (expanded) Color.White else Color(0xFFE4F4EB), CircleShape),
                        contentAlignment = Alignment.Center) {
                        if (route) RouteGlyph(true)
                        else Icon(painterResource(R.drawable.ic_save), null, Modifier.size(20.dp), tint = Pine)
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp)) {
                        Text(name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                            maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                        if (!name.contains(detail)) Text(detail, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
            }
            RoundControl(toggle) {
                Icon(painterResource(R.drawable.ic_disclose),
                    if (expanded) tr(R.string.hide_actions) else tr(R.string.show_actions), Modifier.size(19.dp).rotate(turn), tint = Pine)
            }
        }
        AnimatedVisibility(expanded,
            enter = expandVertically(tween(240), expandFrom = Alignment.Top) + fadeIn(tween(190)),
            exit = shrinkVertically(tween(190), shrinkTowards = Alignment.Top) + fadeOut(tween(130)),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                @Composable fun RowScope.action(label: String, color: Color, ink: Color, click: () -> Unit) {
                    PressSurface(click, Modifier.weight(1f), shape = CircleShape, color = color) {
                        Box(Modifier.heightIn(min = 46.dp).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                            Text(label, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                action(tr(R.string.view), Pine, Color.White, use)
                action(if (route) tr(R.string.edit) else tr(R.string.rename), Color.White, Pine, rename)
                action(tr(R.string.delete), Color(0xFFFBECE8), Color(0xFFA13D31)) { deleting = true }
            }
        }
    }
    if (!expanded) HorizontalDivider(Modifier.padding(start = 54.dp), color = Color(0xFFE2EBE6))
    if (deleting) NorthstarDialog(
        R.drawable.ic_star, tr(R.string.delete_title), { deleting = false },
        tr(R.string.delete), { deleting = false; delete() }, destructive = true,
    ) { Text(name) }
}

@Composable
private fun LibraryHeader(close: () -> Unit, onImport: () -> Unit, onExport: () -> Unit) {
    val title = tr(R.string.favorites)
    val titleStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
    val fileStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp)
    val load = tr(R.string.import_file)
    val save = tr(R.string.export_file)
    val required = 48.dp + textWidth(title, titleStyle) + 12.dp +
        textWidth(load, fileStyle).coerceAtLeast(52.dp) + 24.dp + textWidth(save, fileStyle).coerceAtLeast(52.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val split = required > maxWidth
        @Composable fun Actions() {
            FileAction(R.drawable.ic_import, load, fileStyle, onImport)
            Spacer(Modifier.width(10.dp))
            VerticalDivider(Modifier.height(24.dp), color = Color(0xFFC9DFD6))
            Spacer(Modifier.width(10.dp))
            FileAction(R.drawable.ic_export, save, fileStyle, onExport)
        }
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolIcon(R.drawable.ic_back, tr(R.string.back_map), close)
                Text(title, Modifier.weight(1f), style = titleStyle, color = Ink)
                if (!split) Actions()
            }
            if (split) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically) { Actions() }
        }
    }
}

@Composable
private fun FileAction(icon: Int, label: String, style: androidx.compose.ui.text.TextStyle, click: () -> Unit) {
    PressSurface(click, Modifier.widthIn(min = 52.dp).heightIn(min = 48.dp)) {
        Column(Modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), null, tint = Pine, modifier = Modifier.size(21.dp))
            Text(label, style = style, color = Pine)
        }
    }
}
