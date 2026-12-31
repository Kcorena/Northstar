package com.kcorena.gpsjoystick.location

import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.domain.LocationState
import org.junit.Assert.assertEquals
import org.junit.Test

class LocationSampleTest {
    @Test
    fun pausedStatePublishesZeroSpeedAndContinuousTimestamps() {
        val sample = LocationState(
            point = GeoPoint(-36.8, 174.7),
            configuredSpeedMetersPerSecond = 4.2,
            running = false,
            simulationEnabled = true,
            wallTimeMillis = 1234L,
            elapsedRealtimeNanos = 5678L,
        ).toLocationSample()

        assertEquals(0.0f, sample.speedMetersPerSecond)
        assertEquals(1234L, sample.wallTimeMillis)
        assertEquals(5678L, sample.elapsedRealtimeNanos)
    }

    @Test
    fun runningStatePublishesConfiguredSpeedAndBearing() {
        val sample = LocationState(
            point = GeoPoint(-36.8, 174.7),
            bearingDegrees = 91.5,
            configuredSpeedMetersPerSecond = 4.2,
            running = true,
            simulationEnabled = true,
        ).toLocationSample()

        assertEquals(4.2f, sample.speedMetersPerSecond)
        assertEquals(91.5f, sample.bearingDegrees)
    }
}
