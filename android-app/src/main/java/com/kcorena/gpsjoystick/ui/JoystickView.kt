package com.kcorena.gpsjoystick.ui

import com.kcorena.gpsjoystick.tr
import com.kcorena.gpsjoystick.R
import android.animation.ValueAnimator
import android.content.Context
import android.os.SystemClock
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.kcorena.gpsjoystick.domain.JoystickMath
import com.kcorena.gpsjoystick.domain.JoystickMath.CENTER_RADIUS
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.PI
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
    private val wave = DialMotion()
    private var canToggle = false
    private var downX = 0f
    private var downY = 0f
    private val rimPress = androidx.compose.animation.core.FloatSpringSpec(.84f, 1024f, .002f)
    private val rimRelease = androidx.compose.animation.core.FloatSpringSpec(.84f, 529f, .002f)

    internal fun onWindowDrag(dx: Float, dy: Float) {
        if (confirming || !ValueAnimator.areAnimatorsEnabled()) return
        wave.push(dx, dy, SystemClock.uptimeMillis())
        postInvalidateOnAnimation()
    }

    internal fun onDragEnd() {
        wave.release(SystemClock.uptimeMillis())
        if (wave.active) postInvalidateOnAnimation()
    }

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
            press(false)
            wave.reset()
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
            val description = if (value) tr(R.string.joystick_moving) else tr(R.string.joystick_paused)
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
        if (moving) {
            edgePath.rewind()
            repeat(144) { i ->
                val a = (i * PI / 72).toFloat()
                val radius = w + wave.offset(a)
                val x = radius * sin(a)
                val y = -radius * cos(a)
                if (i == 0) edgePath.moveTo(x, y) else edgePath.lineTo(x, y)
            }
            edgePath.close()
        }
        paint.style = Paint.Style.FILL
        paint.color = 0xfffbfffc.toInt()
        if (moving) drawPath(edgePath, paint) else drawRoundRect(-w, -h, w, h, h, h, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = 0xffcde4da.toInt()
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
        if (moving) translate(wave.tickX, wave.tickY)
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
        drawCircle(0f, -54f - wave.offset(0f) * .82f, 1.45f, paint)
        save()
        val a = Math.toRadians(direction.toDouble()).toFloat()
        val tangent = if (steering) 0f else wave.arrowTurn(a)
        val lift = wave.arrowLift(a)
        val left = wave.extent(true, rim)
        val right = wave.extent(false, rim)
        val arcRadius = 44f + .54f * wave.offset(a) + .76f * lift + .63f * rim
        rotate(direction + .86f * tangent)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 16f + 1.5f * rim
        paint.color = 0xff066553.toInt()
        drawArc(-arcRadius, -arcRadius, arcRadius, arcRadius, -90f - left, left + right, false, paint)
        val clearance = arcRadius - paint.strokeWidth / 2
        rotate(.46f * tangent)
        translate(0f, 44f - arcRadius - .27f * lift)
        rotate(.85f * tangent, 0f, -44f)
        val arrow = 1f + .4f * rim
        scale(arrow, arrow, 0f, -44f)
        paint.strokeWidth = 2.6f
        paint.color = Color.WHITE
        drawPath(chevron, paint)
        restore()
        val depth = centerPressure.value.coerceIn(-.24f, 1.02f)
        wave.measureHub(depth, clearance)
        paint.style = Paint.Style.FILL
        paint.color = 0xff066553.toInt()
        save()
        translate(wave.faceX, wave.faceY)
        rotate(wave.rotation)
        val rx = wave.major
        val ry = wave.minor
        if (wave.crown < .001f) {
            drawOval(-rx, -ry, rx, ry, paint)
        } else {
            val shoulder = (rx - ry) * wave.crown
            val front = rx - shoulder
            val handle = (rx + shoulder) * (.552285f - .025f * wave.crown)
            val tail = ry * (.552285f - .108f * wave.crown)
            edgePath.rewind()
            edgePath.arcTo(shoulder - front, -ry, rx, ry, -90f, 180f, true)
            edgePath.cubicTo(shoulder - handle, ry, -rx, tail, -rx, 0f)
            edgePath.cubicTo(-rx, -tail, shoulder - handle, -ry, shoulder, -ry)
            edgePath.close()
            drawPath(edgePath, paint)
        }
        restore()
        translate(wave.iconX, wave.iconY)
        val icon = ElasticMotion.iconScale(depth)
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
        if (!down) wave.pull(0f, 0f, SystemClock.uptimeMillis())
        pressing = down
        centerPressure.press(down)
    }

    private fun holdRim(active: Boolean) {
        steering = active
        if (!active) wave.endTurn()
        rimPressure.animate(active, if (active) rimPress else rimRelease)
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
                downX = dx
                downY = dy
                canToggle = radius <= CENTER_RADIUS
                press(canToggle)
                if (!steering && !pressing) return false
                controlPress()
                if (steering) turn(dx, dy)
            }
            MotionEvent.ACTION_MOVE -> {
                if (steering && radius >= CENTER_RADIUS) turn(dx, dy)
                if (radius > JoystickMath.INNER_RADIUS) canToggle = false
                if (pressing && ValueAnimator.areAnimatorsEnabled()) {
                    wave.pull(dx - downX, dy - downY, SystemClock.uptimeMillis())
                    postInvalidateOnAnimation()
                }
            }
            MotionEvent.ACTION_UP -> {
                if (steering && radius >= CENTER_RADIUS) turn(dx, dy)
                if (pressing || steering) controlRelease()
                val toggle = canToggle && pressing && radius <= CENTER_RADIUS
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
        if (ValueAnimator.areAnimatorsEnabled()) wave.steer(touchBearing.toFloat(), SystemClock.uptimeMillis())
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
