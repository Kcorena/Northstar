package com.kcorena.gpsjoystick.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementEngineTest {
    private val start = GeoPoint(latitude = -36.8485, longitude = 174.7633)

    @Test
    fun pausedSimulationKeepsPublishingSameVirtualPoint() {
        val previous = LocationState(
            point = start,
            running = false,
            simulationEnabled = true,
            elapsedRealtimeNanos = 1_000_000_000L,
        )

        val next = MovementEngine.advance(
            previous = previous,
            nowElapsedRealtimeNanos = 2_000_000_000L,
            nowWallTimeMillis = 1234L,
        )

        assertEquals(start, next.point)
        assertEquals(0.0, next.reportedSpeedMetersPerSecond, 0.0)
        assertEquals(2_000_000_000L, next.elapsedRealtimeNanos)
        assertEquals(1234L, next.wallTimeMillis)
    }

    @Test
    fun runningSimulationMovesWithoutChangingBearingOrRunState() {
        val previous = LocationState(
            point = start,
            bearingDegrees = 90.0,
            configuredSpeedMetersPerSecond = 2.0,
            running = true,
            simulationEnabled = true,
            elapsedRealtimeNanos = 1_000_000_000L,
        )

        val next = MovementEngine.advance(
            previous = previous,
            nowElapsedRealtimeNanos = 2_000_000_000L,
            nowWallTimeMillis = 1234L,
        )

        assertNotEquals(start, next.point)
        assertTrue(next.point.longitude > start.longitude)
        assertEquals(90.0, next.bearingDegrees, 0.0)
        assertTrue(next.running)
    }

    @Test
    fun longSchedulerGapIsCappedToAvoidTeleporting() {
        val previous = LocationState(
            point = start,
            bearingDegrees = 0.0,
            configuredSpeedMetersPerSecond = 5.0,
            running = true,
            simulationEnabled = true,
            elapsedRealtimeNanos = 1_000_000_000L,
        )

        val next = MovementEngine.advance(
            previous = previous,
            nowElapsedRealtimeNanos = 11_000_000_000L,
            nowWallTimeMillis = 1234L,
        )

        val expected = Geodesy.destination(start, 0.0, 10.0)
        assertEquals(expected.latitude, next.point.latitude, 0.0000001)
        assertEquals(expected.longitude, next.point.longitude, 0.0000001)
    }
}
