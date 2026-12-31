package com.kcorena.gpsjoystick.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RootLocationCommandsTest {
    @Test
    fun publicationUsesLocaleIndependentCoordinatesAndContinuousTime() {
        val commands = RootLocationCommands.publish(
            LocationSample(
                latitude = -36.8485,
                longitude = 174.7633,
                altitudeMeters = 12.0,
                horizontalAccuracyMeters = 4.25f,
                bearingDegrees = 90f,
                speedMetersPerSecond = 1.4f,
                wallTimeMillis = 123456789L,
                elapsedRealtimeNanos = 987654321L,
            ),
        )

        assertEquals(2, commands.size)
        assertTrue(commands.all { "--location -36.84850000,174.76330000" in it })
        assertTrue(commands.all { "--accuracy 4.25" in it })
        assertTrue(commands.all { "--time 123456789" in it })
        assertFalse(commands.any { ',' in it.substringAfter("--accuracy ") })
    }

    @Test
    fun stopRemovesBothReplacedProviders() {
        assertTrue(RootLocationCommands.stop.any { it.endsWith("gps") })
        assertTrue(RootLocationCommands.stop.any { it.endsWith("network") })
    }
}
