package com.kcorena.gpsjoystick.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class JoystickMathTest {
    @Test
    fun cardinalDirectionsUseNorthUpScreenCoordinates() {
        assertEquals(0.0, JoystickMath.bearingFromScreenVector(0f, -1f), 0.0001)
        assertEquals(90.0, JoystickMath.bearingFromScreenVector(1f, 0f), 0.0001)
        assertEquals(180.0, JoystickMath.bearingFromScreenVector(0f, 1f), 0.0001)
        assertEquals(270.0, JoystickMath.bearingFromScreenVector(-1f, 0f), 0.0001)
    }

    @Test
    fun diagonalsMapToAbsoluteBearings() {
        assertEquals(45.0, JoystickMath.bearingFromScreenVector(1f, -1f), 0.0001)
        assertEquals(225.0, JoystickMath.bearingFromScreenVector(-1f, 1f), 0.0001)
    }

    @Test
    fun outerRingIsSeparatedFromPauseControl() {
        assertEquals(false, JoystickMath.isRing(JoystickMath.CENTER_RADIUS))
        assertEquals(false, JoystickMath.isRing(31f))
        assertEquals(true, JoystickMath.isRing(33.5f))
        assertEquals(true, JoystickMath.isRing(57.5f))
        assertEquals(false, JoystickMath.isRing(59f))
    }

    @Test
    fun existingRadialGesturesStillLandOnRingAt390Dpi() {
        val density = 390f / 160f
        for (px in listOf(95f, 108f, 115f)) {
            assertEquals(true, JoystickMath.isRing(px / density))
        }
    }

    @Test
    fun headingRoundsAcrossNorthWithoutDisplaying360() {
        assertEquals(0, JoystickMath.displayDegrees(359.6))
        assertEquals(359, JoystickMath.displayDegrees(359.4))
        assertEquals(90, JoystickMath.displayDegrees(89.9))
    }
}
