package com.kcorena.gpsjoystick.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.animation.LinearInterpolator
import android.widget.ImageButton
import androidx.compose.animation.core.FloatSpringSpec
import kotlin.math.roundToLong

internal object ElasticMotion {
    val press = FloatSpringSpec(.88f, 1650f, .002f)
    val release = FloatSpringSpec(.42f, 710f, .002f)
    val shape = FloatSpringSpec(.42f, 340f, .002f)

    // Both shapes share a top edge near the toolbar. Allow a little more bounce
    // when the dial reopens, where there is room for the face to stretch.
    fun faceProgress(value: Float) = when {
        value > 1f -> 1f + (value - 1f).coerceAtMost(.3f) * .52f
        else -> value.coerceAtLeast(-.24f)
    }
    // As the capsule overshoots, squeeze the discs along the same axis and
    // limit their outward travel so the white rim stays visible.
    fun buttonOffset(p: Float) = (p - 1f) * if (p > 1f) 10f else 28f
    fun buttonWidth(p: Float) = if (p > 1f) 1f + (p - 1f) * .16f else p.coerceAtLeast(0f)
    fun buttonHeight(p: Float) = if (p > 1f) 1f - (p - 1f) * .88f else p.coerceAtLeast(0f)
    fun centerY(p: Float) = -24f * p.coerceAtLeast(0f)
    fun halfHeight(p: Float) = 57.5f - 27.5f * p.coerceAtLeast(0f) - 3f * p.coerceAtMost(0f)
    fun halfWidth(p: Float): Float {
        val t = p.coerceIn(0f, 1f)
        return 57.5f + .5f * t - 13f * t * (1f - t) + 18f * p.coerceAtMost(0f)
    }
}

// Use the same spring solver as Compose. ValueAnimator supplies the device's
// frame clock and duration scale. Retargeting carries the current velocity.
internal class ViewSpring(private val change: (Float) -> Unit) {
    var value = 0f
        private set
    private var velocity = 0f
    private var target = 0f
    private var clock: ValueAnimator? = null

    fun press(down: Boolean) {
        if (down && target == 0f) velocity = maxOf(velocity, 22f * (1f - value))
        animate(down, if (down) ElasticMotion.press else ElasticMotion.release)
    }

    fun animate(open: Boolean, spec: FloatSpringSpec) {
        val end = if (open) 1f else 0f
        if (end == target) return
        target = end
        clock?.cancel()
        val start = value
        val speed = velocity
        if (!ValueAnimator.areAnimatorsEnabled()) {
            velocity = 0f
            value = end
            change(end)
            return
        }
        val nanos = spec.getDurationNanos(start, end, speed)
        clock = ValueAnimator.ofFloat(0f, 1f).apply {
            interpolator = LinearInterpolator()
            duration = (nanos / 1_000_000L).coerceAtLeast(1L)
            addUpdateListener { frame ->
                val f = frame.animatedFraction
                val t = (nanos * f.toDouble()).roundToLong()
                value = if (f >= 1f) end else spec.getValueFromNanos(t, start, end, speed)
                velocity = if (f >= 1f) 0f else spec.getVelocityFromNanos(t, start, end, speed)
                change(value)
            }
            start()
        }
    }

    fun reset() {
        clock?.cancel()
        clock = null
        value = 0f
        velocity = 0f
        target = 0f
    }
}

// Keep the highlight and the lower lip on the same contour as the face.
internal class DiscLighting {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private var size = 0f
    private lateinit var light: LinearGradient

    fun draw(canvas: Canvas, path: Path, radius: Float, fill: Int, pressure: Float) {
        if (size != radius) {
            size = radius
            light = LinearGradient(-.18f * radius, -radius, .18f * radius, radius,
                intArrayOf(0x60ffffff, 0x0cffffff, 0x0000241c, 0x66001d17),
                floatArrayOf(0f, .37f, .62f, 1f), Shader.TileMode.CLAMP)
        }
        val p = pressure.coerceIn(0f, 1f)
        canvas.save()
        ink.style = Paint.Style.FILL
        ink.color = 0xff09251c.toInt()
        for (i in 3 downTo 1) {
            canvas.save()
            canvas.translate(0f, radius * (.043f + .029f * i + .02f * p))
            val scale = 1f + i * .012f
            canvas.scale(scale, scale)
            ink.alpha = (12 + 18 * p).toInt()
            canvas.drawPath(path, ink)
            canvas.restore()
        }
        canvas.translate(0f, radius * .081f)
        ink.color = fill
        canvas.drawPath(path, ink)
        ink.color = 0x54001a15
        canvas.drawPath(path, ink)
        canvas.translate(0f, radius * (-.081f + .041f * pressure))
        ink.color = fill
        canvas.drawPath(path, ink)
        ink.shader = light
        ink.alpha = (104 + 135 * p).toInt()
        canvas.drawPath(path, ink)
        ink.shader = null
        ink.style = Paint.Style.STROKE
        ink.strokeWidth = radius * .034f
        ink.color = 0x42ffffff
        canvas.drawPath(path, ink)
        canvas.restore()
    }
}

// Deform only the drawing. The drag handle and the confirmation hit areas stay fixed.
internal class ElasticButton(context: Context, private val toolbar: Boolean) : ImageButton(context) {
    private val lighting = DiscLighting()
    private val pressure = ViewSpring { invalidate() }
    private val tint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = SoftOutline()
    private val path = Path()
    var discColor = 0xff066553.toInt()

    init {
        background = null
        setPadding(0, 0, 0, 0)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (isEnabled) {
                outline.renew()
                pressure.press(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> pressure.press(false)
        }
        return super.dispatchTouchEvent(event)
    }

    override fun draw(canvas: Canvas) {
        val p = pressure.value.coerceIn(-.35f, 1f)
        canvas.save()
        val cx = width / 2f
        val cy = height / 2f
        if (!toolbar || p > 0f) {
            tint.color = discColor
            canvas.translate(cx, cy)
            val radius = if (toolbar) cx * .76f else cx
            outline.trace(path, radius, p, if (toolbar) .16f else .083f)
            if (toolbar) {
                canvas.translate(0f, radius * .1f)
                tint.alpha = (40 * p).toInt()
                canvas.drawPath(path, tint)
                canvas.translate(0f, -radius * .1f)
                tint.alpha = (58 * p).toInt()
                canvas.drawPath(path, tint)
            } else lighting.draw(canvas, path, radius, discColor, p)
            canvas.translate(-cx, -cy)
        }
        val iconScale = 1f - .23f * p
        canvas.translate(0f, cy * .046f * p)
        canvas.scale(iconScale, iconScale, cx, cy)
        super.draw(canvas)
        canvas.restore()
    }

    override fun onDetachedFromWindow() {
        pressure.reset()
        super.onDetachedFromWindow()
    }
}
