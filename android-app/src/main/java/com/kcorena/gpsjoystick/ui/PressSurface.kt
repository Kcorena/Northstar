package com.kcorena.gpsjoystick.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer

@Composable
internal fun textWidth(label: String, style: TextStyle): androidx.compose.ui.unit.Dp {
    val width = rememberTextMeasurer().measure(label, style, softWrap = false).size.width
    return with(LocalDensity.current) { width.toDp() }
}

// Keep layout and hit testing fixed. Only the two drawing layers move.
@Composable
internal fun PressSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(16.dp),
    color: Color = Color.Transparent,
    onClickLabel: String? = null,
    round: Boolean = false,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    var depth by remember { mutableFloatStateOf(0f) }
    val pressure = remember { ViewSpring { depth = it.coerceIn(-.24f, 1.02f) } }
    DisposableEffect(pressure) { onDispose { pressure.reset() } }
    // A scrollable parent may defer clickable's press interaction. Observe
    // touch immediately without consuming it, and let clickable own activation.
    val touch = Modifier.pointerInput(enabled, pressure) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            pressure.press(true)
            try {
                waitForUpOrCancellation()
            } finally {
                pressure.press(false)
            }
        }
    }
    Box(
        modifier.clickable(
            interactionSource = source, indication = null, role = Role.Button,
            enabled = enabled, onClickLabel = onClickLabel, onClick = onClick,
        ).then(touch),
        contentAlignment = Alignment.Center, propagateMinConstraints = true,
    ) {
        val transparent = color == Color.Transparent
        Box(Modifier.matchParentSize().then(if (round) Modifier.padding(4.dp) else Modifier)
            .drawWithContent {
                val p = if (enabled) depth else 0f
                val growth = minOf(4.dp.toPx(), size.height * .0644f) * p
                val sx = if (round) ElasticMotion.discScale(p) else 1f + growth / size.width.coerceAtLeast(1f)
                val sy = if (round) sx else 1f + growth / size.height.coerceAtLeast(1f)
                scale(sx, sy) { this@drawWithContent.drawContent() }
            }.background(
                when {
                    !enabled -> color.copy(alpha = color.alpha * .42f)
                    transparent -> Pine.copy(alpha = maxOf(if (focused) .09f else 0f, .16f * depth))
                    else -> color
                }, shape,
            ))
        Box(Modifier.alpha(if (enabled) 1f else .48f).drawWithContent {
            val p = if (enabled) depth else 0f
            val factor = if (round) ElasticMotion.iconScale(p) else 1f - .10f * p
            scale(factor) { this@drawWithContent.drawContent() }
        }, contentAlignment = Alignment.Center, propagateMinConstraints = true) { content() }
    }
}

@Composable
internal fun RoundControl(
    action: () -> Unit,
    enabled: Boolean = true,
    fill: Color = Color.Transparent,
    content: @Composable () -> Unit,
) = PressSurface(action, Modifier.size(48.dp), enabled, CircleShape, fill, round = true) {
    Box(contentAlignment = Alignment.Center) { content() }
}

@Composable
internal fun ActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Pine,
    ink: Color = Color.White,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) {
    PressSurface(onClick, modifier.heightIn(min = 48.dp), enabled, CircleShape, color) {
        CompositionLocalProvider(LocalContentColor provides ink) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center)) {
                Row(Modifier.padding(contentPadding), horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically, content = content)
            }
        }
    }
}
