package com.kcorena.gpsjoystick.ui

import com.kcorena.gpsjoystick.tr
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
    WalkMode.ONCE -> tr(R.string.once)
    WalkMode.ROUND_TRIP -> tr(R.string.alternate)
    WalkMode.RESTART -> tr(R.string.restart)
}

internal val WalkPlan.label get() = when (mode) {
    WalkMode.ONCE -> tr(R.string.once)
    WalkMode.ROUND_TRIP -> tr(R.string.repeat_alternate, count)
    WalkMode.RESTART -> tr(R.string.repeat_restart, count)
}

@Composable
internal fun WalkOptions(plan: WalkPlan, status: WalkStatus, change: (WalkPlan) -> Unit) {
    var open by remember { mutableStateOf(false) }
    PressSurface({ open = true }, Modifier.fillMaxWidth().padding(top = 8.dp),
        shape = RoundedCornerShape(16.dp), color = Color(0xFFECF5EF)) {
        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(R.string.repeat_settings), color = Pine, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            val direction = if (status.returning) tr(R.string.return_leg) else plan.mode.title
            Text(if (plan.mode == WalkMode.ONCE && !status.returning) tr(R.string.once) else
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
private fun WalkModePicker(mode: WalkMode, select: (WalkMode) -> Unit) {
    val choices = WalkMode.entries
    val regular = LocalTextStyle.current.copy(
        fontSize = 14.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
    )
    val compact = regular.copy(fontSize = 13.sp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val available = maxWidth - 8.dp
        // Give longer labels room before falling back to a smaller style or a vertical list.
        val widths = choices.map { textWidth(it.title, regular) + 14.dp }
        val useCompact = widths.reduce { a, b -> a + b } > available
        val minimums = if (useCompact) choices.map { textWidth(it.title, compact) + 14.dp } else widths
        val spare = available - minimums.reduce { a, b -> a + b }
        val stacked = spare < 0.dp
        val track = Modifier.fillMaxWidth()
            .background(Color(0xFFE8F2EC), if (stacked) RoundedCornerShape(24.dp) else CircleShape)
            .padding(4.dp)
        @Composable fun Option(choice: WalkMode, modifier: Modifier) {
            val selected = mode == choice
            PressSurface({ select(choice) }, modifier, shape = CircleShape,
                color = if (selected) Pine else Color.Transparent) {
                Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                    Text(choice.title, style = if (useCompact && !stacked) compact else regular,
                        color = if (selected) Color.White else Ink)
                }
            }
        }
        if (stacked) {
            Column(track) { choices.forEach { Option(it, Modifier.fillMaxWidth()) } }
        } else {
            val equal = minimums.max() <= available / choices.size
            Row(track) {
                choices.forEachIndexed { i, choice ->
                    val weight = if (equal) 1f else (minimums[i] + spare / choices.size).value
                    Option(choice, Modifier.weight(weight))
                }
            }
        }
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
        when { name == null -> tr(R.string.repeat_settings); editing -> tr(R.string.edit_route); else -> tr(R.string.save_route) }, dismiss,
        when { name == null -> tr(R.string.apply); editing -> tr(R.string.save); else -> tr(R.string.favorite) },
        { save(title.trim(), WalkPlan(mode, trips)) }, enabled = valid && (name == null || title.isNotBlank()),
    ) {
        if (name != null) {
            BasicTextField(title, { title = it }, Modifier.fillMaxWidth().semantics { contentDescription = tr(R.string.route_name) }
                .background(Color(0xFFEAF3EE), RoundedCornerShape(16.dp)).padding(14.dp), singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink))
            Spacer(Modifier.height(2.dp))
        }
        WalkModePicker(mode) { mode = it }
        if (repeat) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr(R.string.total_passes), Modifier.weight(1f), color = Ink)
                @Composable fun adjust(delta: Int, symbol: String) {
                    val next = trips + delta
                    RoundControl({ count = next.toString() }, next in 1..999, Color(0xFFD7EFE3)) {
                        Text(symbol, fontSize = 21.sp, color = Pine)
                    }
                }
                adjust(-1, "−")
                BasicTextField(count, { if (it.length <= 3 && it.all { ch -> ch in '0'..'9' }) count = it },
                    Modifier.width(62.dp).semantics { contentDescription = tr(R.string.total_passes) }
                        .background(Color(0xFFEAF3EE), RoundedCornerShape(14.dp)).padding(vertical = 12.dp),
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = Pine, textAlign = TextAlign.Center),
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                adjust(1, "+")
            }
        }
        Text(when {
            !valid -> tr(R.string.bad_pass_count)
            status?.returning == true && mode == WalkMode.ONCE -> tr(R.string.finish_return)
            mode == WalkMode.ONCE -> tr(R.string.finish_once)
            mode == WalkMode.ROUND_TRIP -> tr(if (endsAtStart) R.string.finish_start else R.string.finish_end)
            status?.returning == true && remaining == 0 -> tr(R.string.finish_return)
            else -> tr(R.string.finish_restart)
        }, color = if (valid) Muted else MaterialTheme.colorScheme.error)
        if (status != null && repeat) Text(
            if (trips <= status.trip) tr(R.string.finish_current, status.trip)
            else tr(R.string.include_current, status.trip), color = Pine)
    }
}
