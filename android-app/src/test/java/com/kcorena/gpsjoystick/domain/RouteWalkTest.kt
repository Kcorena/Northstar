package com.kcorena.gpsjoystick.domain

import com.kcorena.gpsjoystick.location.DaemonRoute
import com.kcorena.gpsjoystick.location.DaemonSnapshot
import org.junit.Assert.*
import org.junit.Test

class RouteWalkTest {
    private val a = GeoPoint(0.0, 0.0)
    private val b = Geodesy.destination(a, 90.0, 4.99)
    private val c = Geodesy.destination(b, 0.0, 4.99)
    private val walk = RouteWalk(a, listOf(b, c))
    private var state = LocationState(point = a, configuredSpeedMetersPerSecond = 5.0,
        running = true, elapsedRealtimeNanos = 1_000_000_000L)
    private val twice = WalkPlan(WalkMode.ROUND_TRIP, 2)

    private fun step(plan: WalkPlan, expected: GeoPoint, running: Boolean = true) {
        state = walk.tick(state.copy(running = running), plan, state.elapsedRealtimeNanos + 1_000_000_000L, 0L)
        assertTrue(Geodesy.distanceMeters(expected, state.point) < .04)
        assertEquals(running && !walk.finished, state.running)
    }

    @Test fun twoTripsReturnToTheStart() {
        step(twice, b)
        step(twice, c)
        assertEquals(WalkStatus(2, true), walk.status)
        step(twice, b)
        step(twice, a)
        assertTrue(walk.finished)
    }

    @Test fun threeTripsEndAtTheDestination() {
        val three = WalkPlan(WalkMode.ROUND_TRIP, 3)
        step(three, b)
        step(three, c)
        step(three, b)
        step(three, a)
        assertEquals(WalkStatus(3), walk.status)
        step(three, b)
        step(three, c)
        assertTrue(walk.finished)
    }

    @Test fun restartReturnsDirectlyOnlyBetweenTrips() {
        val repeat = WalkPlan(WalkMode.RESTART, 2)
        step(repeat, b)
        step(repeat, a)
        assertEquals(WalkStatus(2), walk.status)
        step(repeat, b)
        step(repeat, c)
        assertTrue(walk.finished)
    }

    @Test fun changingCountDuringAPauseKeepsTheReturnLeg() {
        step(WalkPlan(), b)
        step(twice, c)
        step(twice, b)
        val once = WalkPlan(WalkMode.ROUND_TRIP, 1)
        step(once, b, false)
        assertEquals(WalkStatus(2, true), walk.status)
        step(once, a)
        assertTrue(walk.finished)
    }

    @Test fun identicalWaypointsCannotSpinInsideATick() {
        val repeated = RouteWalk(a, listOf(a, a))
        repeated.tick(state, WalkPlan(WalkMode.RESTART, 999), 2_000_000_000L, 0)
        assertEquals(WalkStatus(2), repeated.status)
    }

    @Test fun commandsAndProgressKeepTheSameRouteId() {
        val route = DaemonRoute(45, true, listOf(GeoPoint(0.0, .5)), a, twice)
        assertEquals(route, DaemonRoute.decode(route.encode()))
        val progress = DaemonSnapshot.from(state).copy(currentRoute = 45, walkStatus = WalkStatus(2, true))
        assertEquals(progress, DaemonSnapshot.decode(progress.encode()))
    }
}
