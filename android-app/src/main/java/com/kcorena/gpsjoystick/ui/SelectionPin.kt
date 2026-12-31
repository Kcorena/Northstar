package com.kcorena.gpsjoystick.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.roundToInt

internal fun selectionPin(resources: Resources): Bitmap {
    val d = resources.displayMetrics.density
    val image = Bitmap.createBitmap(resources.displayMetrics, (36*d).roundToInt(), (46*d).roundToInt(), Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    Canvas(image).apply {
        scale(d, d)
        val drop = Path().apply {
            moveTo(18f, 44f)
            cubicTo(15f, 38f, 3f, 28f, 3f, 17f)
            cubicTo(3f, -3f, 33f, -3f, 33f, 17f)
            cubicTo(33f, 28f, 21f, 38f, 18f, 44f)
            close()
        }
        paint.color = Color.WHITE
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        drawPath(drop, paint)
        paint.style = Paint.Style.FILL
        paint.color = 0xFF103D33.toInt()
        drawPath(drop, paint)
        paint.color = 0xFF89EDC4.toInt()
        drawCircle(18f, 17f, 7f, paint)
        paint.color = Color.WHITE
        drawCircle(18f, 17f, 3.5f, paint)
    }
    return image
}
