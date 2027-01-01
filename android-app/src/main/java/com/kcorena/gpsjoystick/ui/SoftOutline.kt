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

    fun trace(path: Path, radius: Float, depth: Float, growth: Float, wave: DragWave? = null, lag: Int = 0) {
        for (i in xs.indices) {
            val r = radius(i, radius, depth, growth) + (wave?.offset(i, lag) ?: 0f)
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

// A damped 2D oscillator driven only by actual window displacement in dp.
internal class DragWave {
    private var x = 0f
    private var y = 0f
    private var vx = 0f
    private var vy = 0f
    private var last = 0L
    val active get() = last != 0L

    fun push(dx: Float, dy: Float, now: Long) {
        if (dx == 0f && dy == 0f) return
        advance(now)
        last = now
        vx = (vx - dx * 2.2f).coerceIn(-58f, 58f)
        vy = (vy - dy * 2.2f).coerceIn(-58f, 58f)
    }

    fun advance(now: Long) {
        if (!active || now <= last) return
        val dt = (now - last) / 1000f
        last = now
        val decay = exp(-8.5f * dt)
        val c = cos(20f * dt) * decay
        val s = sin(20f * dt) * decay / 20f
        val oldX = x
        val oldY = y
        x = oldX * (c + 8.5f * s) + vx * s
        y = oldY * (c + 8.5f * s) + vy * s
        vx = vx * (c - 8.5f * s) - 472.25f * oldX * s
        vy = vy * (c - 8.5f * s) - 472.25f * oldY * s
        if (x*x + y*y + (vx*vx + vy*vy) / 400f < .0002f) reset()
    }

    fun offset(i: Int, lag: Int = 0): Float {
        if (!active) return 0f
        val a = (i * 3 + lag) % SAMPLES
        val b = (i * 2 + lag) % SAMPLES
        val ripple = x * xUnit[a] + y * yUnit[a] + .48f * (x * yUnit[b] - y * xUnit[b])
        return 1.88f * ripple / sqrt(1.55f + ripple * ripple)
    }

    fun reset() {
        x = 0f
        y = 0f
        vx = 0f
        vy = 0f
        last = 0L
    }
}
