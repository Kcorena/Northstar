package com.kcorena.gpsjoystick

import com.kcorena.gpsjoystick.data.PlaceSearchResult
import com.kcorena.gpsjoystick.data.localMatches
import com.kcorena.gpsjoystick.data.looksLikeCoordinate
import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.domain.CameraStep
import com.kcorena.gpsjoystick.domain.cameraStep
import com.kcorena.gpsjoystick.domain.mapBottomInset
import com.kcorena.gpsjoystick.domain.mapFocusY
import com.kcorena.gpsjoystick.domain.teleportZoom
import com.kcorena.gpsjoystick.domain.visibleRoute
import com.kcorena.gpsjoystick.domain.LocationController
import com.kcorena.gpsjoystick.domain.LocationState
import com.kcorena.gpsjoystick.ui.routeDistance
import com.kcorena.gpsjoystick.ui.libraryItems
import com.kcorena.gpsjoystick.ui.LibraryOrder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class MapControlsTest {
    @Test fun roundedDaemonReplyDoesNotInterruptAFlightToThePhone() {
        val target = LocationState(GeoPoint(10.123456789123, 20.0))
        val reply = target.copy(point = GeoPoint(10.1234567891, 20.0))
        assertEquals(CameraStep.BROWSE, cameraStep(target, reply, false, false))
        val moved = reply.copy(point = GeoPoint(10.12346, 20.0))
        assertEquals(CameraStep.CENTER, cameraStep(reply, moved, false, false))
    }

    @Test
    fun trackingFocusMatchesThePaddedSelectionCamera() {
        for (height in listOf(720, 1066, 2399, 2400)) {
            assertEquals(height / 4.0, mapBottomInset(height), 0.0)
            assertEquals(height * .375f, mapFocusY(height), .001f)
            assertEquals(mapFocusY(height).toDouble(), (height - mapBottomInset(height)) / 2, .001)
        }
    }

    @Test
    fun teleportsUseStreetScaleEvenAfterPanningOffTheOldPoint() {
        val landing = teleportZoom(15.5, 19.0)
        assertEquals(15.5, landing.approach, 0.0)
        assertEquals(17.5, landing.finish, 0.0)
        assertEquals(16.5, teleportZoom(15.5, 16.5).finish, 0.0)
    }

    @Test fun repeatedTeleportsStillZoomInWithoutAccumulatingZoom() {
        for (start in listOf(17.5, 18.5, 19.0)) {
            val landing = teleportZoom(start, 19.0)
            assertTrue(landing.finish > landing.approach)
            assertEquals(start, landing.finish, 0.0)
        }
    }

    @Test
    fun routePreviewTakesPriorityWithoutReplacingDraftOrResumingAFinishedWalk() {
        val active = listOf(origin, east)
        val draft = listOf(origin, east, origin)
        val preview = listOf(east, origin)
        assertSame(preview, visibleRoute(preview, draft, active))
        assertSame(preview, visibleRoute(preview, emptyList(), emptyList()))
        assertSame(draft, visibleRoute(null, draft, active))
        assertSame(active, visibleRoute(null, emptyList(), active))
        assertTrue(visibleRoute(null, emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun walkAndSteeringTrackWithoutStealingPointPreviews() {
        val stopped = LocationState(GeoPoint(0.0, 0.0))
        val walking = stopped.copy(running = true)
        val moved = walking.copy(point = GeoPoint(0.0, 0.001))
        assertEquals(CameraStep.CENTER, cameraStep(stopped, walking, false, false))
        assertEquals(CameraStep.TRACK, cameraStep(walking, moved, false, true))
        assertEquals(CameraStep.HOLD, cameraStep(moved, moved, false, true))
        assertEquals(CameraStep.BROWSE, cameraStep(walking, moved, true, true))
        assertEquals(CameraStep.CENTER, cameraStep(moved, moved, false, false))
        assertEquals(CameraStep.CENTER, cameraStep(stopped, stopped.withBearing(90.0), false, false))
        assertEquals(CameraStep.BROWSE, cameraStep(stopped, stopped, false, false))
    }

    @Test
    fun savedOrderIsNotChangedBySortingAndFiltering() {
        val names = listOf("B", "C", "A")
        assertEquals(listOf("A", "C", "B"), libraryItems(names, LibraryOrder.NEWEST, "") { it })
        assertEquals(names, libraryItems(names, LibraryOrder.OLDEST, "") { it })
        assertEquals(listOf("A", "B", "C"), libraryItems(names, LibraryOrder.AZ, "") { it })
        assertEquals(listOf("C", "B", "A"), libraryItems(names, LibraryOrder.ZA, "") { it })
        assertEquals(listOf("C"), libraryItems(names, LibraryOrder.AZ, "c") { it })
    }

    @Test
    fun manualPauseResumeKeepsBearingAndMovesAfterResume() = runTest {
        val state = LocationState(origin, bearingDegrees = 90.0, elapsedRealtimeNanos = 1L)
        val controller = LocationController(this, state)
        repeat(2) {
            controller.toggleRunning()
            assertTrue(controller.state.value.running)
            val after = com.kcorena.gpsjoystick.domain.MovementEngine.advance(controller.state.value, 1_000_000_001L, 1000L)
            assertTrue(after.point.longitude > origin.longitude)
            controller.toggleRunning()
            assertFalse(controller.state.value.running)
            assertEquals(90.0, controller.state.value.bearingDegrees, 0.0)
        }
    }

    private val origin = GeoPoint(0.0, 0.0)
    private val east = GeoPoint(0.0, 0.001)

    @Test
    fun staleTickDoesNotRevertManualSteeringOrSpeed() = runTest {
        val initial = LocationState(origin)
        val controller = LocationController(this, initial)
        controller.setBearing(135.0)
        controller.setSpeedMetersPerSecond(4.5)
        controller.toggleRunning()
        controller.applyTick(initial.copy(point = east), routeActive = false, acknowledged = true)
        val state = controller.state.value
        assertEquals(135.0, state.bearingDegrees, 0.0)
        assertEquals(4.5, state.configuredSpeedMetersPerSecond, 0.0)
        assertTrue(state.running)
        assertEquals(east, state.point)
    }

    @Test
    fun onlyAnAcknowledgedRouteMaySteerAndStop() = runTest {
        val initial = LocationState(origin, running = true)
        val controller = LocationController(this, initial)
        val arrived = initial.copy(point = east, bearingDegrees = 90.0, running = false)
        controller.applyTick(arrived, routeActive = true, acknowledged = false)
        assertTrue(controller.state.value.running)
        controller.applyTick(arrived, routeActive = true, acknowledged = true)
        assertEquals(90.0, controller.state.value.bearingDegrees, 0.0)
        assertFalse(controller.state.value.running)
    }

    @Test
    fun singleCharacterSuggestionsRankPrefixesAndDeduplicate() {
        val a = PlaceSearchResult("市东站", origin)
        val b = PlaceSearchResult("东门", east)
        val all = listOf(a, b, b)
        assertEquals(listOf(b, a), localMatches("东", all))
        assertEquals(listOf(a), localMatches("东站", all))
        assertTrue(localMatches("", all).isEmpty())
        assertTrue(looksLikeCoordinate("－３２．４， 12"))
        assertFalse(looksLikeCoordinate("东门"))
    }

    @Test
    fun distanceIncludesIntermediateStopsAndKeepsItsUnitOnTheSameLine() {
        assertEquals("111\u00A0m", routeDistance(listOf(origin, east)))
        assertEquals("222\u00A0m", routeDistance(listOf(origin, east, origin)))
        assertEquals("1.11\u00A0km", routeDistance(listOf(origin, GeoPoint(0.0, 0.01))))
    }
}
