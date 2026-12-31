package com.kcorena.gpsjoystick.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.kcorena.gpsjoystick.domain.JoystickMath
import com.kcorena.gpsjoystick.domain.JoystickMath.CENTER_RADIUS
import com.kcorena.gpsjoystick.domain.JoystickMath.INNER_RADIUS
import com.kcorena.gpsjoystick.domain.JoystickMath.OUTER_RADIUS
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
    private var pressing = false
    private var touchBearing = 0.0
    private var tickIndex = -1
    private var lastTick = 0L
    private var depth = 0f
    private var feedback: ValueAnimator? = null
    private val ease = DecelerateInterpolator()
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
        paint.style = Paint.Style.FILL
        paint.color = 0x21114235
        drawCircle(0f, 1.7f, 58f, paint)
        paint.color = Color.WHITE
        paint.shader = face
        drawCircle(0f, 0f, OUTER_RADIUS, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        drawCircle(0f, 0f, 57f, paint)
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
            drawLine(0f, -50f, 0f, start, paint)
            rotate(7.5f)
        }
        restore()
        paint.color = 0xff087259.toInt()
        paint.style = Paint.Style.FILL
        drawCircle(0f, -54f, 1.45f, paint)
        save()
        rotate((if (steering) touchBearing else bearingDegrees).toFloat())
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = if (steering) 19f else 16f
        paint.color = 0xff066553.toInt()
        drawArc(-44f, -44f, 44f, 44f, -109f, 38f, false, paint)
        paint.strokeWidth = 2.6f
        paint.color = Color.WHITE
        drawPath(chevron, paint)
        restore()
        val factor = 1f - depth * .075f
        scale(factor, factor)
        paint.style = Paint.Style.FILL
        paint.color = 0x2411372f
        drawCircle(0f, 1.4f, 29.6f, paint)
        paint.color = 0xff075e50.toInt()
        drawCircle(0f, 0f, CENTER_RADIUS, paint)
        paint.color = Color.WHITE
        if (running) {
            drawRoundRect(-8f, -9f, -2.5f, 9f, 2f, 2f, paint)
            drawRoundRect(2.5f, -9f, 8f, 9f, 2f, 2f, paint)
        } else drawPath(play, paint)
        restore()
    }

    private fun press(down: Boolean) {
        if (pressing == down) return
        pressing = down
        feedback?.cancel()
        val target = if (down) 1f else 0f
        if (!ValueAnimator.areAnimatorsEnabled()) {
            depth = target
            invalidate()
            return
        }
        feedback = ValueAnimator.ofFloat(depth, target).apply {
            duration = if (down) 90L else 150L
            interpolator = ease
            addUpdateListener { depth = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        feedback?.cancel()
        feedback = null
        depth = 0f
        steering = false
        pressing = false
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dx = (event.x - width / 2f) / scale
        val dy = (event.y - height / 2f) / scale
        val radius = hypot(dx, dy)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                steering = JoystickMath.isRing(radius)
                press(radius <= CENTER_RADIUS)
                if (!steering && !pressing) return false
                controlPress()
                tickIndex = -1
                lastTick = event.eventTime
                if (steering) turn(dx, dy, event.eventTime)
            }
            MotionEvent.ACTION_MOVE -> {
                if (steering && radius >= CENTER_RADIUS) turn(dx, dy, event.eventTime)
                if (pressing && radius > INNER_RADIUS) press(false)
            }
            MotionEvent.ACTION_UP -> {
                if (steering && radius >= CENTER_RADIUS) turn(dx, dy, event.eventTime, releasing = true)
                if (pressing || steering) controlRelease()
                val toggle = pressing && radius <= CENTER_RADIUS
                steering = false
                press(false)
                invalidate()
                if (toggle) performClick()
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
                steering = false
                press(false)
                invalidate()
            }
        }
        return true
    }

    private fun turn(dx: Float, dy: Float, time: Long, releasing: Boolean = false) {
        touchBearing = JoystickMath.bearingFromScreenVector(dx, dy)
        val next = JoystickMath.dialTick(touchBearing)
        if (!releasing && tickIndex >= 0 && tickIndex != next && time - lastTick >= 28L) {
            controlTick()
            lastTick = time
        }
        tickIndex = next
        // Keep the released frame at the finger's bearing even before the service replies.
        bearingDegrees = touchBearing
        onBearingChanged?.invoke(touchBearing)
        invalidate()
    }

    override fun performClick(): Boolean {
        super.performClick()
        onRunningToggle?.invoke()
        return true
    }
}
