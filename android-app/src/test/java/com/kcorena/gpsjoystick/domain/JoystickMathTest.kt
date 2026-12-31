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
}
