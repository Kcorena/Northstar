package com.kcorena.gpsjoystick.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderGateTest {
    private val virtualState = LocationState(
        point = GeoPoint(0.0, 0.0),
        simulationEnabled = true,
        elapsedRealtimeNanos = 2_000L,
    )

    @Test
    fun realProviderCannotOverwriteEnabledVirtualState() {
        assertFalse(
            ProviderGate.shouldDeliver(
                virtualState,
                LocationCandidate(LocationOrigin.REAL, 3_000L),
            ),
        )
    }

    @Test
    fun staleVirtualUpdateIsRejected() {
        assertFalse(
            ProviderGate.shouldDeliver(
                virtualState,
                LocationCandidate(LocationOrigin.VIRTUAL, 1_999L),
            ),
        )
    }

    @Test
    fun currentVirtualUpdateIsDelivered() {
        assertTrue(
            ProviderGate.shouldDeliver(
                virtualState,
                LocationCandidate(LocationOrigin.VIRTUAL, 2_000L),
            ),
        )
    }

    @Test
    fun realProviderIsAvailableAfterExplicitSimulationStop() {
        val stopped = virtualState.withSimulationEnabled(false)
        assertTrue(
            ProviderGate.shouldDeliver(
                stopped,
                LocationCandidate(LocationOrigin.REAL, 3_000L),
            ),
        )
    }
}
