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
import android.widget.ImageView
import android.widget.LinearLayout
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
    private var stopPrompt: View? = null
    private val dismissStop = Runnable { dismissStopPrompt() }
    private var parameters: WindowManager.LayoutParams? = null
    val joystick: JoystickView?
        get() = container?.findViewById(R.id.virtual_joystick)

    fun show(): Boolean {
        if (container != null) return true
        if (!Settings.canDrawOverlays(context)) return false

        val size = dp(166)
        val span = dp(124)
        val joystickView = JoystickView(context).apply {
            id = R.id.virtual_joystick
            bearingDegrees = app.controller.state.value.bearingDegrees
            running = app.controller.state.value.running
            routeLocked = app.activeRoute.value.isNotEmpty()
            onBearingChanged = { bearing ->
                if (app.activeRoute.value.isEmpty()) app.controller.setBearing(bearing)
            }
            onRunningToggle = {
                if (app.deliveryStatus.value == com.kcorena.gpsjoystick.location.DeliveryStatus.Publishing) {
                    app.controller.toggleRunning()
                    running = app.controller.state.value.running
                } else {
                    android.widget.Toast.makeText(context, "定位尚未就绪，请检查 Root 授权", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
        val layout = createOverlay(context, joystickView) {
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
        layout.findViewById<View>(R.id.overlay_end_route).setOnClickListener {
            confirmRouteStop(layout)
        }
        val dragHandle = layout.findViewById<View>(R.id.joystick_drag_handle)

        val metrics = context.resources.displayMetrics
        val params = WindowManager.LayoutParams(
            span,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.START or Gravity.TOP
            x = preferences.getInt("x", dp(16))
                .coerceIn(0, (metrics.widthPixels - span).coerceAtLeast(0))
            y = preferences.getInt("y", (metrics.heightPixels / 2 - size / 2).coerceAtLeast(0))
                .coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
        }
        installDragHandler(dragHandle, params, size, span)
        if (app.foregroundDialogs.value > 0) layout.visibility = View.GONE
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

    // The confirm target is below the stop key, so a double tap cannot end a route.
    private fun confirmRouteStop(layout: FrameLayout) {
        val route = app.activeRoute.value
        if (route.isEmpty() || stopPrompt != null) return
        fun pill(color: Int) = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(color)
        }
        val prompt = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            setPadding(dp(6), dp(12), dp(6), dp(7))
            background = pill(0xFFFAFFFC.toInt()).apply { setStroke(dp(1), 0xFFCEE4D9.toInt()) }
            elevation = dp(3).toFloat()
        }
        prompt.addView(TextView(context).apply {
            text = "结束路线？"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFF103D33.toInt())
            setPadding(0, 0, 0, dp(10))
        })
        val actions = LinearLayout(context).apply { gravity = Gravity.CENTER }
        fun action(label: String, fill: Int, ink: Int, click: () -> Unit) {
            val button = TextView(context).apply {
                text = label
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(ink)
                background = pill(fill)
                isFocusable = true
                setOnClickListener { click() }
            }
            actions.addView(button, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            })
        }
        action("取消", 0xFFE5F1EA.toInt(), 0xFF066553.toInt()) { dismissStopPrompt() }
        action("结束", 0xFFB13E30.toInt(), Color.WHITE) {
            if (stopPrompt === prompt && route === app.activeRoute.value) app.cancelRoute()
            dismissStopPrompt()
        }
        prompt.addView(actions, LinearLayout.LayoutParams(-1, -2))
        stopPrompt = prompt
        joystick?.visibility = View.INVISIBLE
        layout.findViewById<View>(R.id.overlay_end_route).isEnabled = false
        layout.addView(prompt, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        prompt.postDelayed(dismissStop, 8000L)
    }

    private fun dismissStopPrompt() {
        val prompt = stopPrompt ?: return
        prompt.removeCallbacks(dismissStop)
        container?.removeView(prompt)
        joystick?.visibility = View.VISIBLE
        container?.findViewById<View>(R.id.overlay_end_route)?.isEnabled = true
        stopPrompt = null
    }

    fun hide() {
        dismissStopPrompt()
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

    fun coveredByDialog(covered: Boolean) {
        if (covered) dismissStopPrompt()
        container?.visibility = if (covered) View.GONE else View.VISIBLE
    }

    fun updateRoute(active: Boolean) {
        dismissStopPrompt()
        joystick?.routeLocked = active
        container?.findViewById<View>(R.id.overlay_end_route)?.visibility = if (active) View.VISIBLE else View.GONE
    }

    fun updateState(bearingDegrees: Double, running: Boolean) {
        joystick?.apply {
            this.bearingDegrees = bearingDegrees
            this.running = running
        }
    }

    private fun installDragHandler(handle: View, params: WindowManager.LayoutParams, size: Int, span: Int) {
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
                        .coerceIn(0, (metrics.widthPixels - span).coerceAtLeast(0))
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
}

internal fun createOverlay(context: Context, joystickView: JoystickView, onReturn: () -> Unit): FrameLayout {
    fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()
    val layout = FrameLayout(context).apply {
        clipChildren = false
        clipToPadding = false
    }
    layout.addView(
        joystickView,
        FrameLayout.LayoutParams(dp(120), dp(120)).apply {
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
        },
    )
    val tools = LinearLayout(context).apply {
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(Color.argb(238, 250, 255, 252))
            setStroke(dp(1), Color.argb(150, 182, 207, 198))
        }
    }
    fun control(viewId: Int, icon: Int, label: String) = ImageView(context).apply {
        id = viewId
        setImageResource(icon)
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = label
        tools.addView(this, LinearLayout.LayoutParams(dp(41), dp(44)))
    }
    control(R.id.overlay_return_to_app, R.drawable.ic_return_map, "返回地图")
        .setOnClickListener { onReturn() }
    control(R.id.overlay_end_route, R.drawable.ic_end_route, "结束路线").apply {
        visibility = if (joystickView.routeLocked) View.VISIBLE else View.GONE
    }
    control(R.id.joystick_drag_handle, R.drawable.ic_drag, "拖动摇杆")
    layout.addView(tools, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, dp(44), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
    return layout
}
