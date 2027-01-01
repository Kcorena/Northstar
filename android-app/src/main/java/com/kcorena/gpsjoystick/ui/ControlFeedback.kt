package com.kcorena.gpsjoystick.ui

import android.os.Build
import android.view.HapticFeedbackConstants as Haptic
import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

internal fun View.controlPress() = performHapticFeedback(Haptic.VIRTUAL_KEY)
internal fun View.controlRelease() = performHapticFeedback(
    if (Build.VERSION.SDK_INT >= 30) Haptic.VIRTUAL_KEY_RELEASE else Haptic.CLOCK_TICK,
)
internal fun View.controlTick() = performHapticFeedback(
    if (Build.VERSION.SDK_INT >= 34) Haptic.SEGMENT_TICK else Haptic.CLOCK_TICK,
)

// Observe before Slider consumes the drag, leaving gesture ownership with Material.
internal fun Modifier.feedbackOnTouch(host: View, pressure: ViewSpring? = null) = pointerInput(host, pressure) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        host.controlPress()
        pressure?.press(true)
        try {
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
            } while (event.changes.any { it.pressed })
        } finally {
            pressure?.press(false)
            host.controlRelease()
        }
    }
}
