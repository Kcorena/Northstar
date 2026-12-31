package com.kcorena.gpsjoystick.domain

data class RouteProgress(
    val state: LocationState,
    val nextWaypointIndex: Int,
    val finished: Boolean,
)

object RouteEngine {
    private const val MaximumIntegratedStepSeconds = 2.0

    fun advance(
        previous: LocationState,
        waypoints: List<GeoPoint>,
        nextWaypointIndex: Int,
        nowElapsedRealtimeNanos: Long,
        nowWallTimeMillis: Long,
    ): RouteProgress {
        val elapsedSeconds = if (previous.elapsedRealtimeNanos == 0L) 0.0 else {
            ((nowElapsedRealtimeNanos - previous.elapsedRealtimeNanos) / 1_000_000_000.0)
                .coerceIn(0.0, MaximumIntegratedStepSeconds)
        }
        var remainingDistance = if (previous.running) {
            previous.configuredSpeedMetersPerSecond * elapsedSeconds
        } else {
            0.0
        }
        var point = previous.point
        var bearing = previous.bearingDegrees
        var index = nextWaypointIndex.coerceIn(0, waypoints.size)

        while (remainingDistance > 0.0 && index < waypoints.size) {
            val target = waypoints[index]
            val distance = Geodesy.distanceMeters(point, target)
            if (distance <= remainingDistance || distance < 0.01) {
                point = target
                remainingDistance = (remainingDistance - distance).coerceAtLeast(0.0)
                index++
            } else {
                bearing = Geodesy.initialBearingDegrees(point, target)
                point = Geodesy.destination(point, bearing, remainingDistance)
                remainingDistance = 0.0
            }
        }

        val finished = index >= waypoints.size
        return RouteProgress(
            state = previous.copy(
                point = point,
                bearingDegrees = bearing,
                running = previous.running && !finished,
                wallTimeMillis = nowWallTimeMillis,
                elapsedRealtimeNanos = nowElapsedRealtimeNanos,
                generation = previous.generation + 1,
            ),
            nextWaypointIndex = index,
            finished = finished,
        )
    }
}
