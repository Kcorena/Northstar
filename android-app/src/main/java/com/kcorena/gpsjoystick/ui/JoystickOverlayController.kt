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
    private var stopPrompt: LinearLayout? = null
    private var closingPrompt = false
    private val dismissStop = Runnable { dismissStopPrompt() }
    private var parameters: WindowManager.LayoutParams? = null
    val joystick: JoystickView?
        get() = container?.findViewById(R.id.virtual_joystick)

    fun show(): Boolean {
        if (container != null) return true
        if (!Settings.canDrawOverlays(context)) return false

        val size = dp(172)
        val span = dp(132)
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
        val dial = joystick ?: return
        val prompt = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            isClickable = true
            clipChildren = false
            clipToPadding = false
        }
        fun action(icon: Int, label: String, fill: Int, click: () -> Unit): ElasticButton {
            val button = ElasticButton(context, toolbar = false).apply {
                setImageResource(icon)
                contentDescription = label
                discColor = fill
                setPadding(dp(11), dp(11), dp(11), dp(11))
                scaleType = ImageView.ScaleType.FIT_CENTER
                setOnClickListener { click() }
            }
            prompt.addView(button, LinearLayout.LayoutParams(dp(48), dp(48)))
            return button
        }
        val cancel = action(R.drawable.ic_close, "取消结束路线", 0xFFE5F1EA.toInt()) { dismissStopPrompt() }
        prompt.addView(View(context), dp(8), 1)
        val confirm = action(R.drawable.ic_confirm, "确认结束路线", 0xFFB13E30.toInt()) {
            if (!closingPrompt && stopPrompt === prompt && route === app.activeRoute.value) app.cancelRoute()
            dismissStopPrompt()
        }
        stopPrompt = prompt
        closingPrompt = false
        layout.findViewById<View>(R.id.overlay_end_route).isEnabled = false
        layout.addView(prompt, FrameLayout.LayoutParams(dp(116), dp(60), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(52)
        })
        // The background is always the dial itself. Only the button faces split
        // apart as the circular face flattens into a capsule.
        dial.onMorph = { value ->
            val p = ElasticMotion.faceProgress(value)
            val spread = ElasticMotion.buttonOffset(p) * context.resources.displayMetrics.density
            prompt.alpha = ((value - .32f) / .53f).coerceIn(0f, 1f)
            prompt.translationY = dp(24) * (1f - p)
            cancel.translationX = -spread
            confirm.translationX = spread
            cancel.scaleX = ElasticMotion.buttonWidth(p)
            cancel.scaleY = ElasticMotion.buttonHeight(p)
            confirm.scaleX = cancel.scaleX
            confirm.scaleY = cancel.scaleY
            val ready = !closingPrompt && value >= .86f
            cancel.isEnabled = ready
            confirm.isEnabled = ready
            if (closingPrompt && value <= .25f) clearPrompt()
        }
        dial.showConfirmation(true)
        prompt.postDelayed(dismissStop, 8000L)
    }

    private fun dismissStopPrompt() {
        val prompt = stopPrompt ?: return
        if (closingPrompt) return
        closingPrompt = true
        prompt.removeCallbacks(dismissStop)
        joystick?.showConfirmation(false) ?: clearPrompt()
    }

    private fun clearPrompt() {
        val prompt = stopPrompt ?: return
        prompt.removeCallbacks(dismissStop)
        joystick?.onMorph = null
        container?.removeView(prompt)
        container?.findViewById<View>(R.id.overlay_end_route)?.isEnabled = true
        stopPrompt = null
    }

    fun hide() {
        clearPrompt()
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
                    val oldX = params.x
                    val oldY = params.y
                    params.x = (startX + (event.rawX - downRawX).roundToInt())
                        .coerceIn(0, (metrics.widthPixels - span).coerceAtLeast(0))
                    params.y = (startY + (event.rawY - downRawY).roundToInt())
                        .coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
                    joystick?.onWindowDrag((params.x - oldX) / metrics.density, (params.y - oldY) / metrics.density)
                    container?.let { windowManager.updateViewLayout(it, params) }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    joystick?.onDragEnd()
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
            bottomMargin = dp(6)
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
    fun control(viewId: Int, icon: Int, label: String) = ElasticButton(context, toolbar = true).apply {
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
