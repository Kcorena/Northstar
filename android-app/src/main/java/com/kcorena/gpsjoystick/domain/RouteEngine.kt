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

enum class WalkMode { ONCE, ROUND_TRIP, RESTART }

data class WalkPlan(val mode: WalkMode = WalkMode.ONCE, val count: Int = 1) {
    init {
        require(count in 1..999 && (mode != WalkMode.ONCE || count == 1))
    }
}

data class WalkStatus(val trip: Int = 1, val returning: Boolean = false)

// Store one polyline regardless of the number of trips. Each tick advances
// at most one leg, even if every waypoint has the same coordinates.
class RouteWalk(origin: GeoPoint, private val forward: List<GeoPoint>) {
    init { require(forward.isNotEmpty()) }
    private val back = (listOf(origin) + forward).asReversed().drop(1)
    private var index = 0
    var status = WalkStatus()
        private set
    var finished = false
        private set

    fun tick(previous: LocationState, plan: WalkPlan, elapsed: Long, wall: Long): LocationState {
        val leg = if (status.returning) back else forward
        val step = RouteEngine.advance(previous, leg, index, elapsed, wall)
        index = step.nextWaypointIndex
        if (!step.finished) return step.state
        index = 0
        val reverse = !status.returning && plan.mode == WalkMode.ROUND_TRIP
        if (status.trip >= plan.count) {
            finished = true
            return step.state
        }
        val restart = !status.returning && plan.mode == WalkMode.RESTART
        status = WalkStatus(status.trip + 1, returning = reverse)
        val point = if (restart) back.last() else step.state.point
        val next = if (reverse) back.first() else forward.first()
        return step.state.copy(point = point, running = previous.running,
            bearingDegrees = Geodesy.initialBearingDegrees(point, next))
    }
}
