package com.kcorena.gpsjoystick.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.kcorena.gpsjoystick.domain.JoystickMath
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class JoystickView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var bearingDegrees: Double = 0.0
        set(value) {
            field = value
            invalidate()
        }

    var running: Boolean = false
        set(value) {
            field = value
            contentDescription = if (value) {
                "Virtual location joystick, moving"
            } else {
                "Virtual location joystick, paused"
            }
            invalidate()
        }

    var onBearingChanged: ((Double) -> Unit)? = null
    var onRunningToggle: (() -> Unit)? = null

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private var directionGesture = false
    private val centerButtonRadiusPx = 72f
    private val directionInnerRadiusPx = 82f
    private val directionOuterRadiusPx = 132f

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        running = false
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desired = (120f * resources.displayMetrics.density).toInt()
        val width = resolveSize(desired, widthMeasureSpec)
        val height = resolveSize(desired, heightMeasureSpec)
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val availableRadius = min(width, height) / 2f - 5f
        val outerRadius = min(availableRadius, 140f)

        fillPaint.color = Color.argb(232, 26, 43, 49)
        canvas.drawCircle(cx, cy, outerRadius, fillPaint)

        strokePaint.color = Color.argb(140, 187, 218, 211)
        canvas.drawCircle(cx, cy, directionInnerRadiusPx, strokePaint)
        canvas.drawCircle(cx, cy, min(directionOuterRadiusPx, outerRadius), strokePaint)

        drawCardinal(canvas, cx, cy, outerRadius - 13f)
        drawBearingPointer(canvas, cx, cy)

        fillPaint.color = if (running) Color.rgb(207, 89, 78) else Color.rgb(21, 111, 101)
        canvas.drawCircle(cx, cy, centerButtonRadiusPx, fillPaint)
        drawPauseOrPlay(canvas, cx, cy)
    }

    private fun drawCardinal(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 235, 244, 241)
            textAlign = Paint.Align.CENTER
            textSize = 20f
            isFakeBoldText = true
        }
        canvas.drawText("N", cx, cy - radius + 7f, textPaint)
        canvas.drawText("E", cx + radius, cy + 7f, textPaint)
        canvas.drawText("S", cx, cy + radius + 7f, textPaint)
        canvas.drawText("W", cx - radius, cy + 7f, textPaint)
    }

    private fun drawBearingPointer(canvas: Canvas, cx: Float, cy: Float) {
        val radians = Math.toRadians(bearingDegrees)
        val pointerRadius = 108f
        val px = cx + sin(radians).toFloat() * pointerRadius
        val py = cy - cos(radians).toFloat() * pointerRadius
        fillPaint.color = Color.rgb(91, 219, 194)
        canvas.drawCircle(px, py, 12f, fillPaint)
    }

    private fun drawPauseOrPlay(canvas: Canvas, cx: Float, cy: Float) {
        if (running) {
            canvas.drawRoundRect(cx - 20f, cy - 25f, cx - 6f, cy + 25f, 4f, 4f, iconPaint)
            canvas.drawRoundRect(cx + 6f, cy - 25f, cx + 20f, cy + 25f, 4f, 4f, iconPaint)
        } else {
            val path = Path().apply {
                moveTo(cx - 17f, cy - 27f)
                lineTo(cx + 29f, cy)
                lineTo(cx - 17f, cy + 27f)
                close()
            }
            canvas.drawPath(path, iconPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dx = event.x - width / 2f
        val dy = event.y - height / 2f
        val radius = hypot(dx, dy)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                directionGesture = radius in directionInnerRadiusPx..directionOuterRadiusPx
                if (directionGesture) updateDirection(dx, dy)
                return radius <= directionOuterRadiusPx
            }

            MotionEvent.ACTION_MOVE -> {
                if (directionGesture) updateDirection(dx, dy)
                return directionGesture
            }

            MotionEvent.ACTION_UP -> {
                if (directionGesture) {
                    updateDirection(dx, dy)
                    directionGesture = false
                    return true
                }
                if (radius <= centerButtonRadiusPx) return performClick()
            }

            MotionEvent.ACTION_CANCEL -> directionGesture = false
        }
        return false
    }

    private fun updateDirection(dx: Float, dy: Float) {
        if (dx == 0f && dy == 0f) return
        onBearingChanged?.invoke(JoystickMath.bearingFromScreenVector(dx, dy))
    }

    override fun performClick(): Boolean {
        super.performClick()
        onRunningToggle?.invoke()
        return true
    }
}
