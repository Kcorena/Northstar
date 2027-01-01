package com.kcorena.gpsjoystick.ui

import android.animation.ValueAnimator
import android.content.Context
import android.os.SystemClock
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.kcorena.gpsjoystick.domain.JoystickMath
import com.kcorena.gpsjoystick.domain.JoystickMath.CENTER_RADIUS
import com.kcorena.gpsjoystick.domain.JoystickMath.INNER_RADIUS
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/** The face and hit regions share the same 120-unit coordinate system. */
class JoystickView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    var onBearingChanged: ((Double) -> Unit)? = null
    var onRunningToggle: (() -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val face = LinearGradient(
        -30f, -55f, 23f, 55f, 0xfcffffff.toInt(), 0xe5ebf7f1.toInt(), Shader.TileMode.CLAMP,
    )
    private val play = Path().apply {
        moveTo(-5f, -8f)
        quadTo(-5f, -10f, -3f, -9f)
        lineTo(10f, -1f)
        quadTo(12f, 0f, 10f, 1f)
        lineTo(-3f, 9f)
        quadTo(-5f, 10f, -5f, 8f)
        close()
    }
    private val chevron = Path().apply {
        moveTo(-5f, -42f)
        lineTo(0f, -47f)
        lineTo(5f, -42f)
    }
    private var steering = false
    var routeLocked = false
        set(value) {
            if (field == value) return
            field = value
            if (value) holdRim(false)
            invalidate()
        }
    private var pressing = false
    private var touchBearing = 0.0
    private val edgePath = Path()
    private val outline = SoftOutline()
    private val wave = DragWave()

    internal fun onWindowDrag(dx: Float, dy: Float) {
        if (confirming || !ValueAnimator.areAnimatorsEnabled()) return
        wave.push(dx, dy, SystemClock.uptimeMillis())
        postInvalidateOnAnimation()
    }

    internal fun onDragEnd() {
        wave.release(SystemClock.uptimeMillis())
        if (wave.active) postInvalidateOnAnimation()
    }

    private val depthPaint = DiscLighting()
    private val centerPressure = ViewSpring { invalidate() }
    private val rimPressure = ViewSpring { invalidate() }
    internal var onMorph: ((Float) -> Unit)? = null
    private val morph = ViewSpring {
        onMorph?.invoke(it)
        invalidate()
    }
    private var confirming = false

    internal fun showConfirmation(open: Boolean) {
        confirming = open
        if (open) {
            wave.reset()
            press(false)
            holdRim(false)
        }
        importantForAccessibility = if (open) IMPORTANT_FOR_ACCESSIBILITY_NO else IMPORTANT_FOR_ACCESSIBILITY_YES
        morph.animate(open, ElasticMotion.shape)
    }

    private val scale get() = (min(width, height) / 120f).coerceAtLeast(.01f)

    var bearingDegrees = 0.0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var running = false
        set(value) {
            field = value
            val description = if (value) "摇杆，移动中，点按暂停" else "摇杆，已暂停，点按继续"
            if (contentDescription != description) {
                contentDescription = description
                invalidate()
            }
        }

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        running = false
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val side = (120 * resources.displayMetrics.density).roundToInt()
        setMeasuredDimension(resolveSize(side, widthMeasureSpec), resolveSize(side, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) = with(canvas) {
        super.onDraw(canvas)
        save()
        translate(this@JoystickView.width / 2f, this@JoystickView.height / 2f)
        scale(this@JoystickView.scale, this@JoystickView.scale)
        val shape = ElasticMotion.faceProgress(morph.value)
        val w = ElasticMotion.halfWidth(shape)
        val h = ElasticMotion.halfHeight(shape)
        translate(0f, ElasticMotion.centerY(shape))
        val rim = rimPressure.value
        val direction = (if (steering) touchBearing else bearingDegrees).toFloat()
        wave.advance(SystemClock.uptimeMillis())
        if (wave.active) postInvalidateOnAnimation()
        val moving = wave.active && shape == 0f
        if (moving) outline.trace(edgePath, w, 0f, 0f, wave)
        paint.style = Paint.Style.FILL
        paint.color = 0x21114235
        save()
        translate(0f, 1.7f)
        if (moving) drawPath(edgePath, paint) else drawRoundRect(-w, -h, w, h, h, h, paint)
        restore()
        paint.color = Color.WHITE
        paint.shader = face
        if (moving) drawPath(edgePath, paint) else drawRoundRect(-w, -h, w, h, h, h, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = if (shape > 0f) Color.argb(255, 255 - (49 * shape).toInt(),
            255 - (27 * shape).toInt(), 255 - (38 * shape).toInt()) else Color.WHITE
        if (moving) drawPath(edgePath, paint)
        else drawRoundRect(-w + .5f, -h + .5f, w - .5f, h - .5f, h, h, paint)
        val progress = shape.coerceIn(0f, 1f)
        val opacity = (1f - progress / .58f).coerceIn(0f, 1f)
        if (opacity <= 0f) {
            restore()
            return@with
        }
        if (opacity < 1f) saveLayerAlpha(-61f, -66f, 61f, 66f, (opacity * 255).roundToInt())
        scale(1f - progress * .35f + shape.coerceAtMost(0f) * .31f, 1f - shape * .42f)
        save()
        repeat(48) { index ->
            val major = index % 12 == 0
            paint.color = if (major) 0xff105e50.toInt() else 0xff90b8ab.toInt()
            paint.strokeWidth = if (major) 2.5f else 1.25f
            val start = when {
                major -> -40f
                index % 4 == 0 -> -44f
                else -> -47f
            }
            val drift = if (moving) wave.offset(index, 2) * .52f else 0f
            drawLine(0f, -50f - drift, 0f, start - drift, paint)
            rotate(7.5f)
        }
        restore()
        paint.color = 0xff087259.toInt()
        paint.style = Paint.Style.FILL
        drawCircle(0f, -54f - wave.offset(0) * .82f, 1.45f, paint)
        save()
        rotate(direction)
        // Extend the arc symmetrically around the selected bearing. The compass
        // behind it and the touch coordinates do not change while steering.
        val sweep = 38f + 32f * rim
        if (moving) translate(0f, -wave.offset(JoystickMath.displayDegrees(bearingDegrees) * 48 / 360, 4) * .53f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 16f
        paint.color = 0xff066553.toInt()
        drawArc(-44f, -44f, 44f, 44f, -90f - sweep / 2, sweep, false, paint)
        val arrow = 1f + .42f * rim
        scale(arrow, arrow, 0f, -44f)
        paint.strokeWidth = 2.6f
        paint.color = Color.WHITE
        drawPath(chevron, paint)
        restore()
        val depth = centerPressure.value.coerceIn(-.35f, 1f)
        paint.style = Paint.Style.FILL
        outline.trace(edgePath, CENTER_RADIUS, depth, CENTER_GROWTH, wave, 9, .32f)
        depthPaint.draw(this, edgePath, CENTER_RADIUS, 0xff075e50.toInt(), depth)
        translate(0f, 1.5f * depth)
        val icon = 1f - .26f * depth
        scale(icon, icon)
        paint.color = Color.WHITE
        if (running) {
            drawRoundRect(-8f, -9f, -2.5f, 9f, 2f, 2f, paint)
            drawRoundRect(2.5f, -9f, 8f, 9f, 2f, 2f, paint)
        } else drawPath(play, paint)
        if (opacity < 1f) restore()
        restore()
    }

    private fun press(down: Boolean) {
        if (pressing == down) return
        if (down) outline.renew()
        pressing = down
        centerPressure.press(down)
    }

    private fun holdRim(active: Boolean) {
        steering = active
        rimPressure.press(active)
    }

    override fun onDetachedFromWindow() {
        wave.reset()
        centerPressure.reset()
        rimPressure.reset()
        morph.reset()
        steering = false
        pressing = false
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (confirming || morph.value > .28f) return true
        val dx = (event.x - width / 2f) / scale
        val dy = (event.y - height / 2f) / scale
        val radius = hypot(dx, dy)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (routeLocked && radius > CENTER_RADIUS) return true
                holdRim(JoystickMath.isRing(radius))
                press(radius <= CENTER_RADIUS)
                if (!steering && !pressing) return false
                controlPress()
                if (steering) turn(dx, dy)
            }
            MotionEvent.ACTION_MOVE -> {
                if (steering && radius >= CENTER_RADIUS) turn(dx, dy)
                if (pressing && radius > INNER_RADIUS) press(false)
            }
            MotionEvent.ACTION_UP -> {
                if (steering && radius >= CENTER_RADIUS) turn(dx, dy)
                if (pressing || steering) controlRelease()
                val toggle = pressing && radius <= CENTER_RADIUS
                holdRim(false)
                press(false)
                invalidate()
                if (toggle) performClick()
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
                holdRim(false)
                press(false)
                invalidate()
            }
        }
        return true
    }

    private fun turn(dx: Float, dy: Float) {
        if (routeLocked || confirming) return
        touchBearing = JoystickMath.bearingFromScreenVector(dx, dy)
        // Keep the released frame at the finger's bearing even before the service replies.
        bearingDegrees = touchBearing
        onBearingChanged?.invoke(touchBearing)
        invalidate()
    }

    override fun performClick(): Boolean {
        if (confirming || morph.value > .28f) return false
        super.performClick()
        onRunningToggle?.invoke()
        return true
    }
}
