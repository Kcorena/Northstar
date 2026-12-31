package com.kcorena.gpsjoystick.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteEngineTest {
    @Test
    fun consumesMultipleShortSegmentsWithoutOvershoot() {
        val start = GeoPoint(0.0, 0.0)
        val first = Geodesy.destination(start, 90.0, 2.0)
        val second = Geodesy.destination(first, 0.0, 2.0)
        val state = LocationState(
            point = start,
            configuredSpeedMetersPerSecond = 5.0,
            running = true,
            elapsedRealtimeNanos = 1_000_000_000L,
        )

        val result = RouteEngine.advance(
            previous = state,
            waypoints = listOf(first, second),
            nextWaypointIndex = 0,
            nowElapsedRealtimeNanos = 2_000_000_000L,
            nowWallTimeMillis = 2_000L,
        )

        assertTrue(result.finished)
        assertFalse(result.state.running)
        assertEquals(second.latitude, result.state.point.latitude, 1e-9)
        assertEquals(second.longitude, result.state.point.longitude, 1e-9)
    }

    @Test
    fun pauseKeepsRoutePositionAndIndex() {
        val start = GeoPoint(-36.85, 174.76)
        val result = RouteEngine.advance(
            previous = LocationState(point = start, running = false),
            waypoints = listOf(GeoPoint(-36.84, 174.77)),
            nextWaypointIndex = 0,
            nowElapsedRealtimeNanos = 2_000_000_000L,
            nowWallTimeMillis = 2_000L,
        )
        assertEquals(start, result.state.point)
        assertEquals(0, result.nextWaypointIndex)
        assertFalse(result.finished)
    }
}
