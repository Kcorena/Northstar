package com.kcorena.gpsjoystick.ui

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.edit
import com.kcorena.gpsjoystick.MainActivity
import com.kcorena.gpsjoystick.NorthstarApplication
import com.kcorena.gpsjoystick.R
import kotlin.math.roundToInt

class JoystickOverlayController(
    private val context: Context,
    private val app: NorthstarApplication,
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val preferences = context.getSharedPreferences("joystick_overlay", Context.MODE_PRIVATE)
    private var container: FrameLayout? = null
    private var parameters: WindowManager.LayoutParams? = null
    val joystick: JoystickView?
        get() = container?.findViewById(R.id.virtual_joystick)

    fun show(): Boolean {
        if (container != null) return true
        if (!Settings.canDrawOverlays(context)) return false

        val size = dp(156)
        val layout = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
        }
        val joystickView = JoystickView(context).apply {
            id = R.id.virtual_joystick
            alpha = 0.72f
            bearingDegrees = app.controller.state.value.bearingDegrees
            running = app.controller.state.value.running
            onBearingChanged = { bearing ->
                app.cancelRoute()
                app.controller.setBearing(bearing)
            }
            onRunningToggle = app.controller::toggleRunning
        }
        layout.addView(
            joystickView,
            FrameLayout.LayoutParams(dp(120), dp(120)).apply {
                gravity = Gravity.START or Gravity.BOTTOM
            },
        )
        val returnButton = TextView(context).apply {
            id = R.id.overlay_return_to_app
            text = "↩"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.argb(220, 235, 244, 241))
            contentDescription = "Return to Northstar app"
            background = overlayButtonBackground()
            setOnClickListener {
                PendingIntent.getActivity(
                    context,
                    42,
                    Intent(context, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    ),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ).send()
            }
        }
        layout.addView(
            returnButton,
            FrameLayout.LayoutParams(dp(36), dp(36)).apply {
                gravity = Gravity.START or Gravity.TOP
            },
        )
        val dragHandle = TextView(context).apply {
            id = R.id.joystick_drag_handle
            text = "✥"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.argb(210, 235, 244, 241))
            contentDescription = "Move virtual location joystick"
            background = overlayButtonBackground()
        }
        layout.addView(
            dragHandle,
            FrameLayout.LayoutParams(dp(36), dp(36)).apply {
                gravity = Gravity.END or Gravity.TOP
            },
        )

        val metrics = context.resources.displayMetrics
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.START or Gravity.TOP
            x = preferences.getInt("x", (metrics.widthPixels - size - dp(16)).coerceAtLeast(0))
            y = preferences.getInt("y", (metrics.heightPixels / 2 - size / 2).coerceAtLeast(0))
        }
        installDragHandler(dragHandle, params, size)
        try {
            windowManager.addView(layout, params)
        } catch (_: SecurityException) {
            app.updateOverlayVisible(false)
            return false
        } catch (_: WindowManager.BadTokenException) {
            app.updateOverlayVisible(false)
            return false
        }
        container = layout
        parameters = params
        app.updateOverlayVisible(true)
        return true
    }

    fun hide() {
        container?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (_: IllegalArgumentException) {
                // The system may already have detached the overlay window.
            }
        }
        container = null
        parameters = null
        app.updateOverlayVisible(false)
    }

    fun updateState(bearingDegrees: Double, running: Boolean) {
        joystick?.apply {
            this.bearingDegrees = bearingDegrees
            this.running = running
        }
    }

    private fun installDragHandler(handle: View, params: WindowManager.LayoutParams, size: Int) {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val metrics = context.resources.displayMetrics
                    params.x = (startX + (event.rawX - downRawX).roundToInt())
                        .coerceIn(0, (metrics.widthPixels - size).coerceAtLeast(0))
                    params.y = (startY + (event.rawY - downRawY).roundToInt())
                        .coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
                    container?.let { windowManager.updateViewLayout(it, params) }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (event.actionMasked == MotionEvent.ACTION_UP) handle.performClick()
                    preferences.edit {
                        putInt("x", params.x)
                        putInt("y", params.y)
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()

    private fun overlayButtonBackground() = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.argb(150, 26, 43, 49))
        setStroke(dp(1), Color.argb(120, 187, 218, 211))
    }
}
