package com.kcorena.gpsjoystick.domain

import kotlin.math.atan2

object JoystickMath {
    fun bearingFromScreenVector(dx: Float, dy: Float): Double {
        require(dx != 0f || dy != 0f) { "zero-length direction vector" }
        return LocationState.normalizeBearing(
            Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())),
        )
    }
}
