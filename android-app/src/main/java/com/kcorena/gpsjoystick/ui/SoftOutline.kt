package com.kcorena.gpsjoystick.ui

import android.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val SAMPLES = 48
// Keep a 1 dp gap to the green arc even at the fullest part of a press.
internal const val CENTER_GROWTH = .105f
private val xUnit = FloatArray(SAMPLES) { sin(it * 2 * PI / SAMPLES).toFloat() }
private val yUnit = FloatArray(SAMPLES) { -cos(it * 2 * PI / SAMPLES).toFloat() }

// Choose a continuous contour once per press. Holding still never produces noise.
internal class SoftOutline {
    private val bulge = FloatArray(SAMPLES)
    private val xs = FloatArray(SAMPLES)
    private val ys = FloatArray(SAMPLES)

    fun renew(random: Random = Random.Default) {
        val a = random.nextDouble() * 2 * PI
        val b = random.nextDouble() * 2 * PI
        val c = random.nextDouble() * 2 * PI
        val d = random.nextDouble() * 2 * PI
        for (i in bulge.indices) {
            val t = i * 2 * PI / SAMPLES
            bulge[i] = (.55 * sin(3*t+a) + .45 * sin(4*t+b) +
                .35 * cos(5*t+c) + .22 * sin(7*t+d)).toFloat().coerceIn(-1f, 1f)
        }
    }

    fun radius(i: Int, radius: Float, depth: Float, growth: Float): Float =
        radius * (1f + growth * depth.coerceIn(-.35f, 1f) * (1f + .76f * bulge[i]))

    fun trace(path: Path, radius: Float, depth: Float, growth: Float, wave: DragWave? = null, lag: Int = 0, strength: Float = 1f) {
        for (i in xs.indices) {
            val r = radius(i, radius, depth, growth) + (wave?.offset(i, lag) ?: 0f) * strength
            xs[i] = r * xUnit[i]
            ys[i] = r * yUnit[i]
        }
        path.rewind()
        path.moveTo((xs.last() + xs[0]) / 2, (ys.last() + ys[0]) / 2)
        for (i in xs.indices) {
            val next = (i + 1) % SAMPLES
            path.quadTo(xs[i], ys[i], (xs[i] + xs[next]) / 2, (ys[i] + ys[next]) / 2)
        }
        path.close()
    }
}

// Model the rim as a spring relative to the moving window. When the handle
// stops, its last velocity carries the rim forward before it swings back.
internal class DragWave {
    private var x = 0f
    private var y = 0f
    private var vx = 0f
    private var vy = 0f
    private var last = 0L
    private var moved = 0L
    private var driveX = 0f
    private var driveY = 0f
    val active get() = last != 0L

    fun push(dx: Float, dy: Float, now: Long) {
        if (dx == 0f && dy == 0f) return
        advance(now)
        val dt = if (moved == 0L) 16f else (now - moved).coerceIn(5L, 48L).toFloat()
        val blend = dt / (dt + 22f)
        driveX += ((dx / dt * 280f).coerceIn(-165f, 165f) - driveX) * blend
        driveY += ((dy / dt * 280f).coerceIn(-165f, 165f) - driveY) * blend
        vx = (vx - dx * 2.8f).coerceIn(-96f, 96f)
        vy = (vy - dy * 2.8f).coerceIn(-96f, 96f)
        moved = now
        last = now
    }

    fun release(now: Long) {
        advance(now)
        if (moved != 0L) coast()
    }

    private fun coast() {
        vx += driveX
        vy += driveY
        moved = 0L
        driveX = 0f
        driveY = 0f
    }

    fun advance(now: Long) {
        if (!active || now <= last) return
        // A finger can stop moving without lifting off the drag handle.
        if (moved != 0L && now >= moved + 48L) {
            integrate(moved + 48L)
            coast()
        }
        integrate(now)
        if (moved == 0L && x*x + y*y + (vx*vx + vy*vy) / 400f < .0004f) reset()
    }

    private fun integrate(now: Long) {
        val dt = (now - last) / 1000f
        last = now
        val decay = exp(-5.8f * dt)
        val c = cos(20f * dt) * decay
        val s = sin(20f * dt) * decay / 20f
        val oldX = x
        val oldY = y
        x = oldX * (c + 5.8f * s) + vx * s
        y = oldY * (c + 5.8f * s) + vy * s
        vx = vx * (c - 5.8f * s) - 433.64f * oldX * s
        vy = vy * (c - 5.8f * s) - 433.64f * oldY * s
    }

    fun offset(i: Int, lag: Int = 0): Float {
        if (!active) return 0f
        val a = (i * 3 + lag) % SAMPLES
        val b = (i * 2 + lag) % SAMPLES
        val ripple = .54f * (x * xUnit[i] + y * yUnit[i]) +
            .56f * (x * xUnit[a] + y * yUnit[a]) + .32f * (x * yUnit[b] - y * xUnit[b])
        return 5.6f * ripple / sqrt(12f + ripple * ripple)
    }

    fun reset() {
        x = 0f
        y = 0f
        vx = 0f
        vy = 0f
        last = 0L
        moved = 0L
        driveX = 0f
        driveY = 0f
    }
}
