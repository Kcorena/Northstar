package com.kcorena.gpsjoystick.domain

enum class LocationOrigin {
    REAL,
    VIRTUAL,
}

data class LocationCandidate(
    val origin: LocationOrigin,
    val elapsedRealtimeNanos: Long,
)

object ProviderGate {
    fun shouldDeliver(
        current: LocationState,
        candidate: LocationCandidate,
    ): Boolean {
        if (!current.simulationEnabled) return true
        if (candidate.origin != LocationOrigin.VIRTUAL) return false
        return candidate.elapsedRealtimeNanos >= current.elapsedRealtimeNanos
    }
}
