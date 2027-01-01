package com.kcorena.gpsjoystick.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kcorena.gpsjoystick.R
import com.kcorena.gpsjoystick.domain.WalkMode
import com.kcorena.gpsjoystick.domain.WalkPlan
import com.kcorena.gpsjoystick.domain.WalkStatus

private val WalkMode.title get() = when (this) {
    WalkMode.ONCE -> "单程"
    WalkMode.ROUND_TRIP -> "往返"
    WalkMode.RESTART -> "重走"
}

internal val WalkPlan.label get() = when (mode) {
    WalkMode.ONCE -> "单程"
    WalkMode.ROUND_TRIP -> "往返 × $count"
    WalkMode.RESTART -> "起点重走 × $count"
}

@Composable
internal fun WalkOptions(plan: WalkPlan, status: WalkStatus, change: (WalkPlan) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Surface({ open = true }, Modifier.fillMaxWidth().padding(top = 8.dp),
        shape = RoundedCornerShape(16.dp), color = Color(0xFFECF5EF)) {
        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("循环设置", color = Pine, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            val direction = if (status.returning) "回程" else plan.mode.title
            Text(if (plan.mode == WalkMode.ONCE && !status.returning) "单程" else
                "$direction  ${status.trip} / ${maxOf(status.trip, plan.count)}",
                Modifier.weight(1f).padding(horizontal = 8.dp), textAlign = TextAlign.End,
                color = Muted, fontSize = 13.sp)
            Icon(painterResource(R.drawable.ic_disclose), null,
                Modifier.size(16.dp).rotate(180f), tint = Pine)
        }
    }
    if (open) WalkPlanDialog(plan, { open = false }, status = status) { _, next ->
        change(next)
        open = false
    }
}

@Composable
internal fun WalkPlanDialog(
    plan: WalkPlan, dismiss: () -> Unit, name: String? = null, editing: Boolean = false,
    status: WalkStatus? = null, save: (String, WalkPlan) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(name.orEmpty()) }
    var mode by rememberSaveable { mutableStateOf(plan.mode) }
    var count by rememberSaveable { mutableStateOf(plan.count.toString()) }
    val repeat = mode != WalkMode.ONCE
    val trips = if (repeat) count.toIntOrNull() ?: 0 else 1
    val valid = trips in 1..999
    val remaining = (trips - (status?.trip ?: 1)).coerceAtLeast(0)
    val endsAtStart = (status?.returning == true) xor (remaining % 2 == 1)
    NorthstarDialog(
        if (name == null) R.drawable.ic_course else R.drawable.ic_star,
        when { name == null -> "循环设置"; editing -> "编辑路线"; else -> "收藏路线" }, dismiss,
        when { name == null -> "应用"; editing -> "保存"; else -> "收藏" },
        { save(title.trim(), WalkPlan(mode, trips)) }, enabled = valid && (name == null || title.isNotBlank()),
    ) {
        if (name != null) {
            BasicTextField(title, { title = it }, Modifier.fillMaxWidth().semantics { contentDescription = "路线名称" }
                .background(Color(0xFFEAF3EE), RoundedCornerShape(16.dp)).padding(14.dp), singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink))
            Spacer(Modifier.height(2.dp))
        }
        Row(Modifier.fillMaxWidth().background(Color(0xFFE8F2EC), CircleShape).padding(4.dp)) {
            WalkMode.entries.forEach { choice ->
                val selected = mode == choice
                Surface({ mode = choice }, Modifier.weight(1f), shape = CircleShape,
                    color = if (selected) Pine else Color.Transparent) {
                    Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                        Text(choice.title, color = if (selected) Color.White else Ink, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        if (repeat) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("总趟数", Modifier.weight(1f), color = Ink)
                @Composable fun adjust(delta: Int, symbol: String) {
                    val next = trips + delta
                    FilledTonalIconButton(
                        { count = next.toString() }, enabled = next in 1..999,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color(0xFFD7EFE3), contentColor = Pine,
                        ),
                    ) {
                        Text(symbol, fontSize = 21.sp)
                    }
                }
                adjust(-1, "−")
                BasicTextField(count, { if (it.length <= 3 && it.all { ch -> ch in '0'..'9' }) count = it },
                    Modifier.width(62.dp).semantics { contentDescription = "总趟数" }
                        .background(Color(0xFFEAF3EE), RoundedCornerShape(14.dp)).padding(vertical = 12.dp),
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = Pine, textAlign = TextAlign.Center),
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                adjust(1, "+")
            }
        }
        Text(when {
            !valid -> "请输入 1 至 999 的整数。"
            status?.returning == true && mode == WalkMode.ONCE -> "走完当前回程后停在起点。"
            mode == WalkMode.ONCE -> "走到终点后停止。"
            mode == WalkMode.ROUND_TRIP -> "单程计一趟，最后停在" +
                (if (endsAtStart) "起点。" else "终点。")
            status?.returning == true && remaining == 0 -> "走完当前回程后停在起点。"
            else -> "到终点后传回起点重走。最后一趟停在终点。"
        }, color = if (valid) Muted else MaterialTheme.colorScheme.error)
        if (status != null && repeat) Text(
            if (trips <= status.trip) "当前第 ${status.trip} 趟，走完本趟即停止。"
            else "总趟数包含当前第 ${status.trip} 趟。", color = Pine)
    }
}
