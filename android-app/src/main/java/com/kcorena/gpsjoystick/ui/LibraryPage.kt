package com.kcorena.gpsjoystick.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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

internal enum class LibraryOrder(val label: String) {
    NEWEST("最近收藏"), OLDEST("最早收藏"), AZ("名称升序"), ZA("名称降序"),
}

// Storage is append-only for new favorites. Renames keep their original position.
internal fun <T> libraryItems(source: List<T>, order: LibraryOrder, search: String, name: (T) -> String): List<T> {
    val query = search.trim()
    val items = if (query.isEmpty()) source else source.filter { name(it).contains(query, ignoreCase = true) }
    val collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE).apply { strength = Collator.PRIMARY }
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
    if (exporting) AlertDialog(
        onDismissRequest = { exporting = false },
        title = { Text("导出收藏") },
        text = {
            LazyColumn {
                item { Text("${points.size} 个地点 · ${routes.size} 条路线", color = Muted) }
                items(ExportFormat.entries) { format ->
                    Column(Modifier.fillMaxWidth().clickable {
                        exporting = false
                        onExport(format)
                    }.padding(vertical = 12.dp)) {
                        Text(format.label, color = Pine, fontWeight = FontWeight.SemiBold)
                        Text(format.detail, style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton({ exporting = false }) { Text("取消") } },
    )
    var sorting by remember { mutableStateOf(false) }
    // A new sort starts at its first row in the same frame. Reusing the old state
    // anchors its first visible key, then jumps once more when scrolling to zero.
    val listState = key(order, search, showRoutes) { rememberLazyListState() }
    val places = remember(points, order, search) { libraryItems(points, order, search) { it.name } }
    val walks = remember(routes, order, search) { libraryItems(routes, order, search) { it.name } }
    val count = if (showRoutes) routes.size else points.size
    var previousCount by remember { mutableIntStateOf(count) }
    LaunchedEffect(count) {
        if (count >= previousCount) listState.scrollToItem(0)
        previousCount = count
    }

    Surface(Modifier.fillMaxSize(), color = Color(0xFFFBFDFB)) {
        Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolIcon(R.drawable.ic_back, "返回地图", onClose)
                Text("我的收藏", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 21.sp)
                FileAction(R.drawable.ic_import, "导入", onImport)
                FileAction(R.drawable.ic_export, "导出") { exporting = true }
            }
            Row(Modifier.fillMaxWidth().background(Color(0xFFEAF2ED), RoundedCornerShape(16.dp))
                .heightIn(min = 48.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_search), null, Modifier.size(19.dp), tint = Muted)
                BasicTextField(search, { search = it }, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp),
                    singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
                    decorationBox = { field ->
                        if (search.isEmpty()) Text("搜索收藏名称", fontSize = 15.sp, color = Muted)
                        field()
                    })
                if (search.isNotEmpty()) ToolIcon(R.drawable.ic_close, "清空", { search = "" })
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TabButton("地点", places.size, !showRoutes) { showRoutes = false }
                Spacer(Modifier.width(16.dp))
                TabButton("路线", walks.size, showRoutes) { showRoutes = true }
                Spacer(Modifier.weight(1f))
                Box {
                    ToolIcon(R.drawable.ic_sort, "排序，${order.label}", { sorting = true })
                    DropdownMenu(sorting, { sorting = false }) {
                        LibraryOrder.entries.forEach { item ->
                            DropdownMenuItem({ Text(item.label, color = if (order == item) Pine else Ink) }, {
                                order = item
                                prefs.edit().putString("order", item.name).apply()
                                sorting = false
                            }, trailingIcon = { if (item == order) Text("✓", color = Pine) })
                        }
                    }
                }
            }
            HorizontalDivider(color = Color(0xFFDCE7E0))
            LazyColumn(Modifier.weight(1f), state = listState) {
                if (if (showRoutes) walks.isEmpty() else places.isEmpty()) item {
                    Text(if (search.isNotBlank()) "没有匹配的收藏" else "在地图上点星标保存地点或路线",
                        Modifier.padding(vertical = 36.dp), color = Muted)
                }
                if (showRoutes) items(walks, key = { "r" + it.id }) { route ->
                    val distance = remember(route) { routeDistance(route.points) }
                    LibraryRow(route.name, "${route.points.size} 个点  ·  $distance", true, { useRoute(route) },
                        { renameRoute(route.id) }, { deleteRoute(route.id) })
                } else items(places, key = { "p" + it.id }) { point ->
                    LibraryRow(point.name, String.format(Locale.US, "%.5f, %.5f", point.point.latitude, point.point.longitude),
                        false, { usePoint(point) }, { renamePoint(point.id) }, { deletePoint(point.id) })
                }
            }
        }
    }
}

@Composable
private fun TabButton(title: String, count: Int, active: Boolean, select: () -> Unit) {
    Column(Modifier.clickable(onClick = select)) {
        Row(Modifier.heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = if (active) Pine else Muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("  $count", color = Muted, fontSize = 12.sp)
        }
        Box(Modifier.size(28.dp, 3.dp).background(if (active) Pine else Color.Transparent, RoundedCornerShape(3.dp)))
    }
}

@Composable
private fun LibraryRow(name: String, detail: String, route: Boolean, use: () -> Unit, rename: () -> Unit, delete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).clickable(
        onClickLabel = if (route) "路线操作" else "在地图上查看",
    ) { if (route) menu = true else use() }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(Color(0xFFE4F4EB), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            if (route) RouteGlyph(true)
            else Icon(painterResource(R.drawable.ic_save), null, Modifier.size(20.dp), tint = Pine)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 13.dp)) {
            Text(name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!name.contains(detail)) {
                Text(detail, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box {
            ToolIcon(R.drawable.ic_more, "$name 的操作", { menu = true }, Muted)
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text(if (route) "开始路线" else "在地图上查看") }, { menu = false; use() })
                DropdownMenuItem({ Text("重命名") }, { menu = false; rename() })
                DropdownMenuItem({ Text("删除", color = MaterialTheme.colorScheme.error) }, { menu = false; deleting = true })
            }
        }
    }
    HorizontalDivider(Modifier.padding(start = 48.dp), color = Color(0xFFE2EBE6))
    if (deleting) AlertDialog(onDismissRequest = { deleting = false },
        title = { Text("删除收藏？") }, text = { Text(name) },
        confirmButton = { TextButton({ deleting = false; delete() }) { Text("删除", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ deleting = false }) { Text("取消") } })
}

@Composable
private fun FileAction(icon: Int, label: String, click: () -> Unit) {
    Column(Modifier.widthIn(min = 52.dp).heightIn(min = 48.dp).clickable(onClick = click).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(painterResource(icon), null, tint = Pine, modifier = Modifier.size(21.dp))
        Text(label, fontSize = 11.sp, lineHeight = 14.sp, color = Pine)
    }
}
