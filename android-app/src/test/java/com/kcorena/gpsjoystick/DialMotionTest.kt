package com.kcorena.gpsjoystick

import com.kcorena.gpsjoystick.domain.searchDuration
import com.kcorena.gpsjoystick.ui.DialMotion
import com.kcorena.gpsjoystick.ui.DialSize
import com.kcorena.gpsjoystick.ui.ElasticMotion
import com.kcorena.gpsjoystick.ui.SpeedScale
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test

class DialMotionTest {
    @Test fun turnAcrossNorthAndReverse() {
        val dial = DialMotion()
        dial.steer(358f, 100)
        assertEquals(24f, dial.extent(true, 1f), .001f)
        dial.steer(2f, 116)
        assertTrue(dial.extent(true, 1f) in 26f..31f)
        assertTrue(dial.extent(false, 1f) < 24f)
        dial.steer(315f, 132)
        assertTrue(dial.extent(false, 1f) > dial.extent(true, 1f))
        dial.advance(430)
        assertEquals(24f, dial.extent(false, 1f), .5f)
        dial.endTurn()
        dial.steer(125f, 460)
        assertEquals(24f, dial.extent(true, 1f), .001f)
        assertEquals(24f, dial.extent(false, 1f), .001f)
    }

    @Test fun directPullMovesTheIconWithoutTurning() {
        val dial = DialMotion()
        dial.pull(28f, 0f, 12L)
        dial.advance(380)
        dial.measureHub(1f, 36f)
        assertTrue(dial.iconX > 4f * dial.faceX)
        assertTrue(dial.iconX in 9f..15f)
        assertTrue(dial.faceX + dial.major < 36f)
        assertEquals(0f, dial.iconY, .001f)
        assertEquals(19f, dial.extent(true, 0f), .001f)
        dial.pull(0f, 0f, 380)
        dial.advance(2400)
        assertFalse(dial.active)
        assertTrue(ElasticMotion.discScale(1f) > 1f)
        assertTrue(ElasticMotion.iconScale(1f) < 1f)
    }

    @Test fun aStopWithOrWithoutLiftKeepsTheHubRound() {
        for (lift in listOf(true, false)) {
            val dial = DialMotion()
            dial.push(0f, 0f, 0L)
            assertFalse(dial.active)
            for (i in 1..30) dial.push(9f, 0f, i * 16L)
            if (lift) dial.release(480L)
            val peaks = (0..230).map { frame ->
                dial.advance(480L + frame * 16L)
                dial.measureHub(0f, 36f)
                assertTrue(abs(dial.major - dial.minor) < .54f)
                assertEquals(0f, dial.crown, .001f)
                assertTrue(abs(dial.offset(.65f)) < 1.28f)
                dial.iconX
            }
            assertTrue(peaks.max() > 3f)
            assertTrue(peaks.min() < -2f)
            assertFalse(dial.active)
        }
    }

    @Test fun tickRingStaysInsideTheDiscAndSwingsBackAfterADiagonalStop() {
        val dial = DialMotion()
        for (i in 1..20) dial.push(14f, -12f, i * 16L)
        dial.release(320L)
        val shifts = (0..240).map { frame ->
            dial.advance(320L + frame * 16L)
            val shift = kotlin.math.hypot(dial.tickX, dial.tickY)
            for (i in 0 until 48) {
                val edge = 57.5f + dial.offset((i * Math.PI / 24).toFloat())
                assertTrue(edge in 56.22f..58.78f)
                assertTrue(50f + shift + 1.25f < edge - .5f)
            }
            dial.tickX
        }
        assertTrue(shifts.max() > 1f && shifts.min() < -.5f)
        assertEquals(0f, shifts.last(), .001f)
    }

    @Test fun pullingPastAnEndDoesNotAddASpeedStep() {
        for (i in 0..9) {
            val speed = (i + 1) * .5f
            assertEquals(i, SpeedScale.step(speed))
            assertEquals(i / 9f, SpeedScale.fraction(speed), .0001f)
            assertEquals(0f, SpeedScale.stretch(i / 9f), 0f)
        }
        assertEquals(0, SpeedScale.step(-100f))
        assertEquals(9, SpeedScale.step(100f))
        assertTrue(SpeedScale.stretch(-.25f) in -12f..-10f)
        assertTrue(SpeedScale.stretch(1.25f) in 10f..12f)
    }

    @Test fun sizeChangesPreserveTheMiddleAndClampAtScreenEdges() {
        assertEquals(96, DialSize.diameter(-1))
        assertEquals(120, DialSize.diameter(100))
        assertEquals(192, DialSize.diameter(200))
        assertEquals(54, DialSize.anchor(100, 132, 224, 400))
        assertEquals(0, DialSize.anchor(0, 132, 224, 400))
        assertEquals(176, DialSize.anchor(268, 132, 224, 400))
    }

    @Test fun cameraFlightIsLongerForDistantSearchesButCapped() {
        assertEquals(420, searchDuration(0.0))
        assertTrue(searchDuration(100.0) < searchDuration(3000.0))
        assertEquals(1050, searchDuration(19_000_000.0))
    }
}
