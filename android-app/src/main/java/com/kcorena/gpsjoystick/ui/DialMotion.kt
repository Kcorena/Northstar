package com.kcorena.gpsjoystick.ui

import kotlin.math.*

// The original SVG has a 220-unit viewBox. Convert at the input and drawing
// boundaries so the timing and travel stay the same at every overlay size.
internal const val UNIT = 120f / 220f
private const val RAD = (PI / 180).toFloat()
private const val DRAW_GAIN = 4f
private const val RIDE_GAIN = 2f

private class Spring(val rate: Float, val damping: Float, val tolerance: Float = .0002f) {
    var x = 0f
    var v = 0f
    var target = 0f
    // Stop scheduling frames once the remaining travel is subpixel.
    val moving get() = abs(x - target) + abs(v) / rate > tolerance

    fun advance(dt: Float) {
        v += ((target - x) * rate * rate - 2 * damping * rate * v) * dt
        x += v * dt
        if (!moving) { x = target; v = 0f }
    }

    fun reset() { x = 0f; v = 0f; target = 0f }
}

private class Axis {
    val pull = Spring(31f, .68f)
    val trail = Spring(16f, .58f)
    val hub = Spring(12.4f, .245f, .012f)
    val glyph = Spring(11.6f, .264f, .012f)
    val disc = Spring(14.6f, .19f, .012f)
    val ticks = Spring(13.7f, .33f, .012f)
    val arrow = Spring(14.1f, .244f, .012f)
    val springs = arrayOf(pull, trail, hub, glyph, disc, ticks, arrow)
    var inertia = 0f

    fun push(d: Float, dt: Float) {
        ticks.x = (ticks.x - .065f * d).coerceIn(-9f, 9f)
        ticks.v = (ticks.v - 2.8f * d).coerceIn(-126f, 126f)
        glyph.x = (glyph.x - .1f * d).coerceIn(-11f, 11f)
        glyph.v = (glyph.v - 2.65f * d).coerceIn(-130f, 130f)
        hub.x = (hub.x - .083f * d).coerceIn(-11f, 11f)
        hub.v = (hub.v - 3.45f * d).coerceIn(-132f, 132f)
        disc.v = (disc.v - 3.85f * d).coerceIn(-173f, 173f)
        arrow.v = (arrow.v - 1.35f * d).coerceIn(-100f, 100f)
        inertia += ((d / dt * .71f).coerceIn(-334f, 334f) - inertia) * dt / (dt + .012f)
    }

    fun coast() {
        ticks.v = .32f * ticks.v + .61f * inertia
        glyph.v = .39f * glyph.v + .63f * inertia
        hub.v = .36f * hub.v + .68f * inertia
        disc.v = .58f * disc.v + inertia
        arrow.v += .51f * inertia
        inertia = 0f
    }
}

internal class DialMotion {
    private val x = Axis()
    private val y = Axis()
    private val ccw = Spring(19f, .82f)
    private val cw = Spring(19f, .82f)
    private val springs = x.springs + y.springs + arrayOf(ccw, cw)
    private var clock = -1L
    private var moved = -1L
    private var previous: Float? = null
    val active get() = moved >= 0 || springs.any { it.moving }

    fun reset() {
        springs.forEach { it.reset() }
        x.inertia = 0f
        y.inertia = 0f
        previous = null
        clock = -1L
        moved = -1L
    }

    fun advance(now: Long) {
        if (clock < 0 || !active) { clock = now; return }
        if (moved >= 0 && now - moved >= 42) {
            integrate(moved + 42)
            coast()
        }
        integrate(now)
    }

    private fun integrate(now: Long) {
        if (now <= clock) return
        var ms = (now - clock).coerceAtMost(4000L)
        clock = now
        while (ms > 0) {
            val step = min(4L, ms)
            x.trail.target = x.pull.x
            y.trail.target = y.pull.x
            for (s in springs) s.advance(step * .001f)
            ms -= step
        }
    }

    fun push(dx: Float, dy: Float, now: Long) {
        if (dx == 0f && dy == 0f) return
        advance(now)
        val dt = if (moved < 0) .04f else (now - moved).coerceIn(8, 40) * .001f
        x.push(dx / UNIT, dt)
        y.push(dy / UNIT, dt)
        moved = now
    }

    fun release(now: Long) {
        advance(now)
        if (moved >= 0) coast()
    }

    private fun coast() {
        x.coast()
        y.coast()
        moved = -1L
    }

    // The first sample sets the bearing without a tail. Crossing north is a
    // small turn, and changing direction damps the old end of the arc.
    fun steer(angle: Float, now: Long) {
        advance(now)
        val last = previous
        previous = angle
        if (last == null) {
            ccw.reset()
            cw.reset()
            return
        }
        val delta = ((angle - last + 540f) % 360f - 180f) * RAD
        val trailing = if (delta > 0) ccw else cw
        val leading = if (delta > 0) cw else ccw
        val fade = exp(-abs(delta) * 6f)
        leading.x *= fade
        leading.v *= fade
        trailing.x = min(.92f, trailing.x + 1.05f * abs(delta))
    }

    fun endTurn() { previous = null }

    fun extent(left: Boolean, hold: Float): Float {
        val tail = 27f * tanh(2.8f * (if (left) ccw else cw).x)
        val other = 27f * tanh(2.8f * (if (left) cw else ccw).x)
        return max(13f, 19f + 5f * hold + tail - 4.25f * max(0f, hold) * tanh(4f * RAD * max(0f, other)))
    }

    fun pull(dx: Float, dy: Float, now: Long) {
        advance(now)
        val dist = hypot(dx, dy)
        val scale = tanh(max(0f, dist / UNIT - 1.5f) / 38f) / max(.001f, dist)
        x.pull.target = dx * scale
        y.pull.target = dy * scale
    }

    // Translate the entire tick ring once. A radial limit leaves room for
    // the longest marks even on a diagonal stop at maximum compression.
    private val tickScale: Float get() {
        val distance = hypot(x.ticks.x, y.ticks.x)
        return UNIT * 6.8f * tanh(distance / 8f) / max(.0001f, distance)
    }
    val tickX get() = x.ticks.x * tickScale
    val tickY get() = y.ticks.x * tickScale

    fun offset(a: Float): Float {
        val wave = x.disc.x * (.6f * sin(a) + .5f * sin(3*a) - .28f * cos(2*a)) +
            y.disc.x * (-.6f * cos(a) - .5f * cos(3*a) - .28f * sin(2*a))
        val oval = x.disc.x * cos(2*a) + y.disc.x * sin(2*a)
        return UNIT * (1.95f * tanh(.065f * oval) + .38f * tanh(1.45f * tanh(wave / 11.6f)))
    }

    fun arrowTurn(a: Float) = 5f * tanh((cos(a)*x.arrow.x + sin(a)*y.arrow.x) / 5f)
    fun arrowLift(a: Float) = 3.5f * UNIT * tanh((sin(a)*x.arrow.x - cos(a)*y.arrow.x) / 3.5f)

    var faceX = 0f
    var faceY = 0f
    var iconX = 0f
    var iconY = 0f
    var major = 0f
    var minor = 0f
    var rotation = 0f
    var crown = 0f

    // Only a direct pull rounds the nose and draws out the tail. Moving
    // the whole disc translates the hub, with less than 1% radial flex.
    fun measureHub(press: Float, clearance: Float) {
        val len = hypot(x.pull.x, y.pull.x)
        val lag = hypot(x.hub.x, y.hub.x)
        val drag = tanh(1.6f * len)
        val ride = tanh(lag / 7f) * (1 - drag)
        val dx = x.pull.x / max(len, .00001f)
        val dy = y.pull.x / max(len, .00001f)
        val cx = x.hub.x / max(lag, .00001f)
        val cy = y.hub.x / max(lag, .00001f)
        rotation = atan2(drag*dy + ride*cy, drag*dx + ride*cx) / RAD
        val r = 52f * (1f + .0644f * press)
        val pull = drag * (.55f + .45f * press.coerceIn(0f, 1f))
        val quick = tanh(1.8f * hypot(x.pull.x - x.trail.x, y.pull.x - y.trail.x))
        val length = (4.3f + 2.3f * quick) * pull
        val narrowing = (6.4f + 2f * quick) * pull
        val lead = (4.4f - 1.8f * quick) * drag
        crown = drag * .93f
        val slack = max(0f, clearance / UNIT - r - 2f)
        val fit = min(1f, slack / max(.001f, lead + length + ride * 6.7f))
        faceX = (lead*dx + ride*cx*6.1f) * fit * UNIT
        faceY = (lead*dy + ride*cy*6.1f) * fit * UNIT
        major = (r + fit * (length + .48f*ride)) * UNIT
        minor = (r - fit * (narrowing + .48f*ride)) * UNIT
        val direct = (lead + 2.5f*crown) * fit * DRAW_GAIN
        val gl = hypot(x.glyph.x, y.glyph.x)
        val swing = tanh(gl / 7f) * (1-drag) * (RIDE_GAIN-1) * 6.85f / max(gl, .00001f)
        val common = 6.85f * ride * fit
        iconX = (direct*dx + common*cx + swing*x.glyph.x) * UNIT
        iconY = (direct*dy + common*cy + swing*y.glyph.x) * UNIT
    }
}
