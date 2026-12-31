package com.kcorena.gpsjoystick.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationStateTest {
    private val initial = LocationState(
        point = GeoPoint(0.0, 0.0),
        bearingDegrees = 12.0,
        running = true,
        simulationEnabled = true,
    )

    @Test
    fun changingBearingDoesNotChangeRunningState() {
        val changed = initial.withBearing(450.0)
        assertEquals(90.0, changed.bearingDegrees, 0.0)
        assertTrue(changed.running)
    }

    @Test
    fun pauseKeepsCoordinateAndBearing() {
        val paused = initial.withRunning(false)
        assertEquals(initial.point, paused.point)
        assertEquals(initial.bearingDegrees, paused.bearingDegrees, 0.0)
        assertFalse(paused.running)
        assertEquals(0.0, paused.reportedSpeedMetersPerSecond, 0.0)
    }

    @Test
    fun stoppingSimulationAlsoStopsMotion() {
        val stopped = initial.withSimulationEnabled(false)
        assertFalse(stopped.simulationEnabled)
        assertFalse(stopped.running)
    }

    @Test
    fun speedUsesHalfMeterStepsAndFiveMeterMaximum() {
        assertEquals(0.5, initial.withConfiguredSpeed(0.1).configuredSpeedMetersPerSecond, 0.0)
        assertEquals(2.5, initial.withConfiguredSpeed(2.6).configuredSpeedMetersPerSecond, 0.0)
        assertEquals(5.0, initial.withConfiguredSpeed(20.0).configuredSpeedMetersPerSecond, 0.0)
    }
}
