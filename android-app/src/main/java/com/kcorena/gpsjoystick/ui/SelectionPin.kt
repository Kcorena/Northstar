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
import android.widget.ImageView
import androidx.compose.animation.core.FloatSpringSpec
import kotlin.math.roundToInt

private val dialGreen = 0xFF066553.toInt()
private val mistWhite = 0xFFFAFFFC.toInt()

/** The bottom pixel is the selected coordinate, including at fractional display densities. */
internal fun selectionPin(resources: Resources, destination: Boolean = false): Bitmap {
    val d = resources.displayMetrics.density * if (destination) .78f else 1f
    val image = Bitmap.createBitmap(resources.displayMetrics, (48*d).roundToInt(), (54*d).roundToInt(), Bitmap.Config.ARGB_8888)
    PinFace().draw(Canvas(image), d, destination, 0f)
    return image
}

private class PinFace {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Path()
    private val glaze = LinearGradient(0f, -19f, 0f, 25f, Color.WHITE, 0xFFD9EFE6.toInt(), Shader.TileMode.CLAMP)
    private val star = Path().apply {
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

    fun draw(canvas: Canvas, d: Float, destination: Boolean, fold: Float) = with(canvas) {
        paint.style = Paint.Style.FILL
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        save()
        scale(d, d)
        // The head descends to the original tip. The two lower curves
        // lose their point and meet as a circle matching HeadingView.
        translate(24f, 22f + 31f * fold)
        val r = 20f - 9f * fold
        val h = 31f - 20f * fold
        val neck = 4f + 2.08f * fold
        val shoulder = 16f - 9.92f * fold
        outline.apply {
            rewind()
            moveTo(0f, h)
            cubicTo(-neck, 21f - 10f * fold, -r, shoulder, -r, 0f)
            cubicTo(-r, -1.33f*r, r, -1.33f*r, r, 0f)
            cubicTo(r, shoulder, neck, 21f - 10f * fold, 0f, h)
            close()
        }
        paint.color = mistWhite
        paint.setShadowLayer(2f, 0f, 1.4f, 0x570A493E)
        drawPath(outline, paint)
        paint.clearShadowLayer()
        val detailAlpha = (255f * (1f - fold)).roundToInt()
        paint.shader = glaze
        paint.alpha = detailAlpha
        drawPath(outline, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .9f
        paint.color = 0xFF609B89.toInt()
        paint.alpha = detailAlpha
        drawPath(outline, paint)
        save()
        scale(r / 20f, r / 20f)
        repeat(24) {
            val major = it % 6 == 0
            paint.color = if (major) dialGreen else 0xFF86AC9F.toInt()
            paint.alpha = detailAlpha
            paint.strokeWidth = if (major) 1.6f else 1f
            drawLine(0f, -17f, 0f, if (major) -14f else -15.5f, paint)
            rotate(15f)
        }
        restore()
        paint.style = Paint.Style.FILL
        paint.color = dialGreen
        drawCircle(0f, 0f, 11.5f - 3.5f * fold, paint)
        paint.color = mistWhite
        if (destination) {
            drawRoundRect(-4f, -4f, 4f, 4f, 1.3f, 1.3f, paint)
        } else {
            paint.alpha = detailAlpha
            scale(1f - fold, 1f - fold)
            drawPath(star, paint)
        }
        restore()
    }
}

/** A screen-space heading cone. Rotation and translation do not rebuild map sources. */
internal class HeadingView(context: Context) : View(context) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cone = RadialGradient(
        0f, 0f, 68f, intArrayOf(0xCA087960.toInt(), 0x70099978, 0x00099978),
        floatArrayOf(0f, .46f, 1f), Shader.TileMode.CLAMP,
    )
    private val blueCone = RadialGradient(
        0f, 0f, 68f, intArrayOf(0xCA2267BF.toInt(), 0x703388E4, 0x003388E4),
        floatArrayOf(0f, .46f, 1f), Shader.TileMode.CLAMP,
    )
    private var real = false
    private var hasDirection = true

    fun display(device: Boolean, bearing: Float?) {
        real = device
        hasDirection = bearing != null
        rotation = bearing ?: 0f
        visibility = VISIBLE
        invalidate()
    }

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
        val color = if (real) 0xFF276FCC.toInt() else dialGreen
        ink.shader = if (real) blueCone else cone
        // Feather both edges of the sector without a software blur pass.
        if (hasDirection) for (i in 0..8) {
            ink.alpha = 35
            drawArc(-68f, -68f, 68f, 68f, -114f - i * 2, 48f + i * 4, true, ink)
        }
        ink.shader = null
        ink.color = if (real) 0x26276FCC else 0x26065545
        drawCircle(0f, 0f, 17f, ink)
        ink.color = mistWhite
        drawCircle(0f, 0f, 11f, ink)
        ink.color = color
        drawCircle(0f, 0f, 8f, ink)
        if (!hasDirection) return@with
        ink.style = Paint.Style.STROKE
        ink.strokeCap = Paint.Cap.ROUND
        ink.strokeJoin = Paint.Join.ROUND
        ink.strokeWidth = 4.5f
        ink.color = 0xD9FFFFFF.toInt()
        drawPath(arrow, ink)
        ink.strokeWidth = 2.5f
        ink.color = color
        drawPath(arrow, ink)
    }
}

/** The pivot stays on the selected coordinate while the head grows upward. */
internal class GrowingPin(context: Context) : ImageView(context) {
    private val morph = PinFace()
    private var progress = 0f
    private val face = selectionPin(resources)
    private val tipX = face.width / 2f
    private val tipY = face.height * 53f / 54f
    private val rise = ViewSpring { f ->
        scaleY = f.coerceAtLeast(0f)
        scaleX = if (f <= 1f) kotlin.math.sqrt(f.coerceAtLeast(0f)) else 1f - (f - 1f) * .32f
    }
    private val spring = FloatSpringSpec(.54f, 405f, .002f)

    init {
        setImageBitmap(face)
        // Leave room for the dot below the former tip.
        setPadding(0, 0, 0, (12f * resources.displayMetrics.density).roundToInt())
        visibility = INVISIBLE
        pivotX = tipX
        pivotY = tipY
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun anchor(x: Float, y: Float) {
        translationX = x - tipX - left
        translationY = y - tipY - top
    }

    fun hidePin() {
        rise.reset()
        visibility = INVISIBLE
    }

    fun fold(value: Float) {
        progress = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (progress == 0f) super.onDraw(canvas)
        else morph.draw(canvas, resources.displayMetrics.density, false, progress)
    }

    fun reveal(animate: Boolean) {
        rise.reset()
        fold(0f)
        visibility = VISIBLE
        scaleX = if (animate) 0f else 1f
        scaleY = scaleX
        if (animate) rise.animate(true, spring)
    }

    override fun onDetachedFromWindow() {
        rise.reset()
        super.onDetachedFromWindow()
    }
}
