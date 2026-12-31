package com.kcorena.gpsjoystick.domain

object MovementEngine {
    private const val MaximumIntegratedStepSeconds = 2.0

    fun advance(
        previous: LocationState,
        nowElapsedRealtimeNanos: Long,
        nowWallTimeMillis: Long,
    ): LocationState {
        val elapsedSeconds = if (previous.elapsedRealtimeNanos == 0L) {
            0.0
        } else {
            ((nowElapsedRealtimeNanos - previous.elapsedRealtimeNanos) / 1_000_000_000.0)
                .coerceIn(0.0, MaximumIntegratedStepSeconds)
        }

        val distanceMeters = previous.reportedSpeedMetersPerSecond * elapsedSeconds
        val nextPoint = if (distanceMeters > 0.0) {
            Geodesy.destination(
                start = previous.point,
                bearingDegrees = previous.bearingDegrees,
                distanceMeters = distanceMeters,
            )
        } else {
            previous.point
        }

        return previous.copy(
            point = nextPoint,
            wallTimeMillis = nowWallTimeMillis,
            elapsedRealtimeNanos = nowElapsedRealtimeNanos,
            generation = previous.generation + 1,
        )
    }
}
