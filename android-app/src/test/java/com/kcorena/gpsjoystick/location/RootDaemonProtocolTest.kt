package com.kcorena.gpsjoystick.location

import com.kcorena.gpsjoystick.domain.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RootDaemonProtocolTest {
    @Test
    fun controlRoundTripsWithoutLocaleDependentNumbers() {
        val original = DaemonControl(42L, true, false, 91.25, 1.4)
        assertEquals(original, DaemonControl.decode(original.encode()))
    }

    @Test
    fun snapshotRoundTripsEveryAuthoritativeField() {
        val original = DaemonSnapshot(
            point = GeoPoint(-36.8485, 174.7633),
            altitudeMeters = 12.5,
            accuracyMeters = 4.25f,
            bearingDegrees = 91.25,
            speedMetersPerSecond = 1.4,
            running = true,
            enabled = true,
            wallTimeMillis = 1234L,
            elapsedRealtimeNanos = 5678L,
            stateGeneration = 9L,
            appliedControlGeneration = 7L,
            completedRoute = 15L,
        )
        assertEquals(original, DaemonSnapshot.decode(original.encode()))
        assertEquals(original.copy(completedRoute = 0L), DaemonSnapshot.decode(original.encode().substringBeforeLast('|')))
    }

    @Test
    fun incompleteRecordsAreRejected() {
        assertNull(DaemonControl.decode("1|true"))
        assertNull(DaemonSnapshot.decode("1|-36.8"))
    }

    @Test
    fun repositionRoundTripsSelectedPoint() {
        val original = DaemonReposition(8L, GeoPoint(-36.85, 174.76))
        assertEquals(original, DaemonReposition.decode(original.encode()))
    }

    @Test
    fun routeRoundTripsWaypoints() {
        val original = DaemonRoute(
            generation = 12L,
            active = true,
            waypoints = listOf(GeoPoint(-36.85, 174.76), GeoPoint(-36.84, 174.77)),
        )
        assertEquals(original, DaemonRoute.decode(original.encode()))
    }
}
