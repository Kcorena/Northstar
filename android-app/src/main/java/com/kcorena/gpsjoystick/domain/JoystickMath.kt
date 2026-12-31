package com.kcorena.gpsjoystick.domain

import kotlin.math.atan2
import kotlin.math.roundToInt

object JoystickMath {
    // Coordinates are relative to the 120-unit face. The gap prevents accidental toggles.
    const val CENTER_RADIUS = 29.5f
    const val INNER_RADIUS = 33.5f
    const val OUTER_RADIUS = 57.5f

    fun isRing(radius: Float) = radius in INNER_RADIUS..OUTER_RADIUS

    fun dialTick(bearing: Double) = (bearing / 7.5).roundToInt().mod(48)

    fun displayDegrees(bearing: Double) = bearing.roundToInt().mod(360)

    fun bearingFromScreenVector(dx: Float, dy: Float): Double {
        require(dx != 0f || dy != 0f) { "zero-length direction vector" }
        return LocationState.normalizeBearing(
            Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())),
        )
    }
}
