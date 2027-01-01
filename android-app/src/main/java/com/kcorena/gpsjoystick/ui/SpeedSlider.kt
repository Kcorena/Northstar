package com.kcorena.gpsjoystick.ui

import com.kcorena.gpsjoystick.tr
import com.kcorena.gpsjoystick.R
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh

internal object SpeedScale {
    const val LAST = 9
    const val INSET = 26f
    fun step(value: Float) = (value * 2 - 1).roundToInt().coerceIn(0, LAST)
    fun fraction(value: Float) = step(value).toFloat() / LAST

    // Return a visual offset in dp, never an extra speed step.
    fun stretch(raw: Float): Float = 12f * tanh(8f * (raw - raw.coerceIn(0f, 1f)))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeedSlider(value: Float, change: (Double) -> Unit, modifier: Modifier = Modifier) {
    val host = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var lastStep by remember(value) { mutableIntStateOf(SpeedScale.step(value)) }
    var touch by remember { mutableStateOf<Float?>(null) }
    val down = touch != null
    val pressure by animateFloatAsState(if (down) 1f else 0f,
        spring(if (down) .82f else .56f, 729f), label = "Speed press")
    val position by animateFloatAsState(touch?.coerceIn(0f, 1f) ?: SpeedScale.fraction(value),
        spring(.87f, if (down) 4624f else 1024f, .0005f), label = "Speed position")
    val extension by animateFloatAsState(SpeedScale.stretch(touch ?: 0f),
        spring(.68f, 576f), label = "Speed stretch")

    // Material owns the ten discrete values, accessibility and keyboard
    // controls. The drawing follows the finger even outside that range.
    Slider(
        value = value, valueRange = .5f..5f, steps = SpeedScale.LAST - 1,
        onValueChange = { next ->
            val step = SpeedScale.step(next)
            if (step != lastStep) {
                lastStep = step
                host.controlTick()
                change((step + 1) / 2.0)
            }
        },
        thumb = { Box(Modifier.size((SpeedScale.INSET * 2).dp, 48.dp)) },
        track = { Box(Modifier.fillMaxWidth().height(24.dp)) },
        modifier = modifier.height(48.dp).semantics { contentDescription = tr(R.string.speed) }
            .pointerInput(host, rtl) {
                val inset = SpeedScale.INSET.dp.toPx()
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    fun fraction(x: Float): Float {
                        val start = if (rtl) size.width - x else x
                        return (start - inset) / (size.width - 2 * inset).coerceAtLeast(1f)
                    }
                    host.controlPress()
                    try {
                        touch = fraction(first.position.x)
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val finger = event.changes.firstOrNull { it.pressed } ?: break
                            touch = fraction(finger.position.x)
                        }
                    } finally {
                        touch = null
                        host.controlRelease()
                    }
                }
            }.drawBehind {
                val p = pressure.coerceIn(-.16f, 1.05f)
                val extra = extension.coerceIn(-12f, 12f)
                val h = (24f + 5f * p - .38f * abs(extra)).dp.toPx()
                val radius = h / 2
                val left = (13 + minOf(0f, extra)).dp.toPx()
                val right = size.width - (13 - maxOf(0f, extra)).dp.toPx()
                val travel = (right - left - h).coerceAtLeast(0f)
                val x = left + radius + travel * position.coerceIn(0f, 1f)
                val start = Offset(left, center.y - radius)
                scale(if (rtl) -1f else 1f, 1f) {
                    drawRoundRect(Color(0xFFE0EEE7), start, Size(travel + h, h), CornerRadius(radius))
                    drawRoundRect(Pine, start, Size(x + radius - left, h), CornerRadius(radius))
                    for (i in 0..SpeedScale.LAST) {
                        val mark = left + radius + travel * i / SpeedScale.LAST
                        drawCircle(if (mark <= x) Color(0xFF8CE4C6) else Color(0xFF90B8AA),
                            1.4.dp.toPx(), Offset(mark, center.y))
                    }
                    drawCircle(Pine, radius, Offset(x, center.y))
                    val line = (12 + 2 * p).dp.toPx()
                    drawRoundRect(Color.White, Offset(x - 2.dp.toPx(), center.y - line / 2),
                        Size(4.dp.toPx(), line), CornerRadius(2.dp.toPx()))
                }
            },
    )
}
