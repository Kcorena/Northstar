package com.kcorena.gpsjoystick.ui

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import kotlin.math.roundToInt

private val dialGreen = 0xFF066553.toInt()
private val mistWhite = 0xFFFAFFFC.toInt()

/** The bottom pixel is the selected coordinate, including at fractional display densities. */
internal fun selectionPin(resources: Resources, destination: Boolean = false): Bitmap {
    val d = resources.displayMetrics.density * if (destination) .78f else 1f
    val image = Bitmap.createBitmap(resources.displayMetrics, (48*d).roundToInt(), (54*d).roundToInt(), Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    Canvas(image).apply {
        scale(d, d)
        translate(24f, 22f)
        val outline = Path().apply {
            moveTo(0f, 31f)
            cubicTo(-4f, 21f, -20f, 16f, -20f, 0f)
            cubicTo(-20f, -26.6f, 20f, -26.6f, 20f, 0f)
            cubicTo(20f, 16f, 4f, 21f, 0f, 31f)
            close()
        }
        paint.color = mistWhite
        paint.setShadowLayer(2f, 0f, 1.4f, 0x570A493E)
        drawPath(outline, paint)
        paint.clearShadowLayer()
        paint.shader = LinearGradient(0f, -19f, 0f, 25f, Color.WHITE, 0xFFD9EFE6.toInt(), Shader.TileMode.CLAMP)
        drawPath(outline, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .9f
        paint.color = 0xFF609B89.toInt()
        drawPath(outline, paint)
        save()
        repeat(24) {
            val major = it % 6 == 0
            paint.color = if (major) dialGreen else 0xFF86AC9F.toInt()
            paint.strokeWidth = if (major) 1.6f else 1f
            drawLine(0f, -17f, 0f, if (major) -14f else -15.5f, paint)
            rotate(15f)
        }
        restore()
        paint.style = Paint.Style.FILL
        paint.color = dialGreen
        drawCircle(0f, 0f, 11.5f, paint)
        paint.color = mistWhite
        if (destination) {
            drawRoundRect(-4f, -4f, 4f, 4f, 1.3f, 1.3f, paint)
        } else {
            val star = Path().apply {
                moveTo(0f, -8.5f)
                lineTo(2.2f, -2.2f)
                lineTo(7f, 0f)
                lineTo(2.2f, 2.2f)
                lineTo(0f, 8.5f)
                lineTo(-2.2f, 2.2f)
                lineTo(-7f, 0f)
                lineTo(-2.2f, -2.2f)
                close()
            }
            drawPath(star, paint)
        }
    }
    return image
}

/** A screen-space heading cone. Rotation and translation do not rebuild map sources. */
internal class HeadingView(context: Context) : View(context) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cone = RadialGradient(
        0f, 0f, 68f, intArrayOf(0xCA087960.toInt(), 0x70099978, 0x00099978),
        floatArrayOf(0f, .46f, 1f), Shader.TileMode.CLAMP,
    )
    private val arrow = Path().apply {
        moveTo(-5.5f, -16.5f)
        lineTo(0f, -22f)
        lineTo(5.5f, -16.5f)
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = INVISIBLE
    }

    override fun onDraw(canvas: Canvas) = with(canvas) {
        translate(this@HeadingView.width / 2f, this@HeadingView.height / 2f)
        scale(this@HeadingView.width / 140f, this@HeadingView.height / 140f)
        ink.style = Paint.Style.FILL
        ink.shader = cone
        // Feather both edges of the sector without a software blur pass.
        for (i in 0..8) {
            ink.alpha = 35
            drawArc(-68f, -68f, 68f, 68f, -114f - i * 2, 48f + i * 4, true, ink)
        }
        ink.shader = null
        ink.color = 0x26065545
        drawCircle(0f, 0f, 17f, ink)
        ink.color = mistWhite
        drawCircle(0f, 0f, 11f, ink)
        ink.color = dialGreen
        drawCircle(0f, 0f, 8f, ink)
        ink.style = Paint.Style.STROKE
        ink.strokeCap = Paint.Cap.ROUND
        ink.strokeJoin = Paint.Join.ROUND
        ink.strokeWidth = 4.5f
        ink.color = 0xD9FFFFFF.toInt()
        drawPath(arrow, ink)
        ink.strokeWidth = 2.5f
        ink.color = dialGreen
        drawPath(arrow, ink)
    }
}
