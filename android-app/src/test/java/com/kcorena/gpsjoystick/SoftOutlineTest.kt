package com.kcorena.gpsjoystick

import com.kcorena.gpsjoystick.domain.searchDuration
import com.kcorena.gpsjoystick.ui.CENTER_GROWTH
import com.kcorena.gpsjoystick.ui.DragWave
import com.kcorena.gpsjoystick.ui.SoftOutline
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class SoftOutlineTest {
    @Test
    fun aPressKeepsItsOwnShapeUntilReleased() {
        val outline = SoftOutline()
        fun shape() = List(48) { outline.radius(it, 29.5f, 1f, CENTER_GROWTH) }
        outline.renew(Random(5))
        val a = shape()
        assertEquals(a, shape())
        assertTrue(a.all { it > 29.5f && it <= 35f })
        assertTrue(a.max() - a.min() > 3f)
        outline.renew(Random(6))
        assertNotEquals(a, shape())
        for (i in 0..47) {
            assertEquals(29.5f, outline.radius(i, 29.5f, 0f, CENTER_GROWTH), .001f)
            assertTrue(outline.radius(i, 24f, 1f, .083f) < 28f)
        }
    }

    @Test
    fun draggingExcitesBoundedWavesThatSettleWithoutIdleFrames() {
        val wave = DragWave()
        wave.push(0f, 0f, 10L)
        assertFalse(wave.active)
        wave.push(25f, -35f, 100L)
        wave.advance(150L)
        assertTrue(wave.active)
        assertTrue((0..47).any { wave.offset(it) > 1f })
        assertTrue((0..47).all { kotlin.math.abs(wave.offset(it)) <= 5.6f })
        wave.advance(1600L)
        assertFalse(wave.active)
        assertEquals(0f, wave.offset(0), .001f)
    }

    @Test
    fun stoppingWithoutLiftingAlsoProducesASwingAndDecay() {
        for (lift in listOf(true, false)) {
            val wave = DragWave()
            for (i in 1..30) wave.push(9f, 0f, i * 16L)
            if (lift) wave.release(480L)
            val peaks = (0..80).map { frame ->
                wave.advance(480L + frame * 16L)
                wave.offset(5)
            }
            assertTrue(peaks.max() > 2f)
            assertTrue(peaks.drop(12).min() < -.6f)
            assertFalse(wave.active)
        }
    }

    @Test
    fun cameraFlightIsLongerForDistantSearchesButCapped() {
        assertEquals(420, searchDuration(0.0))
        assertTrue(searchDuration(100.0) < searchDuration(3000.0))
        assertEquals(1050, searchDuration(19_000_000.0))
    }
}
