package com.kcorena.gpsjoystick

import com.kcorena.gpsjoystick.ui.ElasticMotion
import org.junit.Assert.*
import org.junit.Test

class ElasticMotionTest {
    @Test
    fun dialAndCapsuleShareOneSurfaceWithinTheOverlay() {
        assertEquals(57.5f, ElasticMotion.halfHeight(0f), .01f)
        assertEquals(58f, ElasticMotion.halfWidth(1f), .01f)
        assertEquals(30f, ElasticMotion.halfHeight(1f), .01f)
        assertEquals(-24f, ElasticMotion.centerY(1f), .01f)
        for (frame in -50..150) {
            val p = ElasticMotion.faceProgress(frame / 100f)
            val y = ElasticMotion.centerY(p)
            val h = ElasticMotion.halfHeight(p)
            assertTrue(y - h >= -60f && y + h + 1.7f <= 60f)
            assertTrue(ElasticMotion.halfWidth(p) in 50f..59f)
            if (p > 0f) {
                val offset = 28f + ElasticMotion.buttonOffset(p)
                val radius = 24f * ElasticMotion.buttonWidth(p)
                assertTrue(offset >= radius)
                assertTrue(offset + radius + 3f <= ElasticMotion.halfWidth(p))
                assertTrue(24f * ElasticMotion.buttonHeight(p) + 3f <= h)
            }
        }
    }

    @Test
    fun springsReboundAndReverseWithoutJumping() {
        val shape = ElasticMotion.shape
        val t = 72_000_000L
        val value = shape.getValueFromNanos(t, 0f, 1f, 0f)
        val speed = shape.getVelocityFromNanos(t, 0f, 1f, 0f)
        assertTrue(value in .2f..1f && speed > 0f)
        assertEquals(value, shape.getValueFromNanos(0L, value, 0f, speed), .001f)
        assertEquals(speed, shape.getVelocityFromNanos(0L, value, 0f, speed), .001f)
        assertTrue(shape.getValueFromNanos(165_000_000L, 0f, 1f, 0f) > 1.1f)
        assertTrue(shape.getValueFromNanos(165_000_000L, 1f, 0f, 0f) < -.1f)
        val release = ElasticMotion.release
        val rebound = (100..225 step 5).minOf { release.getValueFromNanos(it * 1_000_000L, 1f, 0f, 0f) }
        assertTrue(rebound in -.22f..-.1f)
        assertTrue(release.getValueFromNanos(45_000_000L, 0f, 0f, 22f) > .3f)
    }
}
