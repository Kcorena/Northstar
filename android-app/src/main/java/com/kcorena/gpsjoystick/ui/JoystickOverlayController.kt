package com.kcorena.gpsjoystick.ui

import com.kcorena.gpsjoystick.tr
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
    private var percent = DialSize.clamp(preferences.getInt("size_percent", 100))
    private var sizing = false
    private var resizeCenter = 0
    private var resizeTop = 0
    private val side get() = dp(DialSize.diameter(percent))
    private val span get() = maxOf(side + dp(12), dp(when {
        sizing -> 224
        (joystick?.routeLocked ?: app.activeRoute.value.isNotEmpty()) -> 172
        else -> 132
    }))
    private val size get() = side + dp(52)
    private var stopPrompt: LinearLayout? = null
    private var closingPrompt = false
    private val dismissStop = Runnable { dismissStopPrompt() }
    private var parameters: WindowManager.LayoutParams? = null
    val joystick: JoystickView?
        get() = container?.findViewById(R.id.virtual_joystick)

    fun show(): Boolean {
        if (container != null) return true
        if (!Settings.canDrawOverlays(context)) return false

        sizing = false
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
                    android.widget.Toast.makeText(context, tr(R.string.location_not_ready), android.widget.Toast.LENGTH_SHORT).show()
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
        joystickView.layoutParams = joystickView.layoutParams.apply { width = side; height = side }
        layout.findViewById<View>(R.id.overlay_resize).setOnClickListener {
            if (stopPrompt == null) setSizing(true)
        }
        layout.findViewById<View>(R.id.size_smaller).setOnClickListener { changeSize(percent - 10) }
        layout.findViewById<View>(R.id.size_larger).setOnClickListener { changeSize(percent + 10) }
        layout.findViewById<View>(R.id.size_restore).setOnClickListener { changeSize(100) }
        layout.findViewById<View>(R.id.size_done).setOnClickListener { setSizing(false) }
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
        installDragHandler(dragHandle, params)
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

    private fun setSizing(open: Boolean) {
        val layout = container ?: return
        val params = parameters ?: return
        if (open) {
            resizeCenter = params.x + params.width / 2
            resizeTop = params.y
        }
        sizing = open
        layout.findViewById<View>(R.id.overlay_tools).visibility = if (open) View.GONE else View.VISIBLE
        layout.findViewById<View>(R.id.size_tools).visibility = if (open) View.VISIBLE else View.GONE
        refreshSize(keepAnchor = true)
    }

    private fun changeSize(value: Int) {
        if (!sizing || stopPrompt != null) return
        percent = DialSize.clamp(value)
        refreshSize()
        preferences.edit { putInt("size_percent", percent) }
    }

    private fun refreshSize(keepAnchor: Boolean = sizing) {
        val layout = container ?: return
        val params = parameters ?: return
        val metrics = context.resources.displayMetrics
        val nextWidth = span
        val nextHeight = size
        params.x = if (keepAnchor) DialSize.anchor(resizeCenter, 0, nextWidth, metrics.widthPixels)
            else DialSize.anchor(params.x, params.width, nextWidth, metrics.widthPixels)
        params.y = (if (keepAnchor) resizeTop else params.y).coerceIn(0, maxOf(0, metrics.heightPixels - nextHeight))
        params.width = nextWidth
        params.height = nextHeight
        joystick?.let { dial ->
            dial.layoutParams = dial.layoutParams.apply { width = side; height = side }
        }
        layout.findViewById<TextView>(R.id.size_value).text = "$percent%"
        fun enabled(id: Int, active: Boolean) {
            layout.findViewById<View>(id).apply {
                isEnabled = active
                alpha = if (active) 1f else .32f
            }
        }
        enabled(R.id.size_smaller, percent > DialSize.MIN)
        enabled(R.id.size_larger, percent < DialSize.MAX)
        enabled(R.id.size_restore, percent != 100)
        windowManager.updateViewLayout(layout, params)
        if (!sizing) preferences.edit { putInt("x", params.x); putInt("y", params.y) }
    }

    // The confirm target is below the stop key, so a double tap cannot end a route.
    private fun confirmRouteStop(layout: FrameLayout) {
        val route = app.activeRoute.value
        if (route.isEmpty() || stopPrompt != null || sizing) return
        fun scaled(units: Int) = (side * units / 120f).roundToInt()
        val dial = joystick ?: return
        val prompt = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            isClickable = true
            clipChildren = false
            clipToPadding = false
        }
        fun action(icon: Int, label: Int, fill: Int, click: () -> Unit): ElasticButton {
            val button = ElasticButton(context, toolbar = false).apply {
                setImageResource(icon)
                setTag(R.id.overlay_label, label)
                contentDescription = tr(label)
                discColor = fill
                setPadding(scaled(11), scaled(11), scaled(11), scaled(11))
                scaleType = ImageView.ScaleType.FIT_CENTER
                setOnClickListener { click() }
            }
            prompt.addView(button, LinearLayout.LayoutParams(scaled(48), scaled(48)))
            return button
        }
        val cancel = action(R.drawable.ic_close, R.string.cancel_end, 0xFFE5F1EA.toInt()) { dismissStopPrompt() }
        prompt.addView(View(context), scaled(8), 1)
        val confirm = action(R.drawable.ic_confirm, R.string.confirm_end, 0xFFB13E30.toInt()) {
            if (!closingPrompt && stopPrompt === prompt && route === app.activeRoute.value) app.cancelRoute()
            dismissStopPrompt()
        }
        stopPrompt = prompt
        closingPrompt = false
        layout.findViewById<View>(R.id.overlay_resize).isEnabled = false
        layout.findViewById<View>(R.id.overlay_end_route).isEnabled = false
        layout.addView(prompt, FrameLayout.LayoutParams(scaled(116), scaled(60), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(46) + scaled(6)
        })
        // The background is always the dial itself. Only the button faces split
        // apart as the circular face flattens into a capsule.
        dial.onMorph = { value ->
            val p = ElasticMotion.faceProgress(value)
            val spread = ElasticMotion.buttonOffset(p) * side / 120f
            prompt.alpha = ((value - .32f) / .53f).coerceIn(0f, 1f)
            prompt.translationY = scaled(24) * (1f - p)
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
        container?.findViewById<View>(R.id.overlay_resize)?.isEnabled = true
        stopPrompt = null
    }

    fun refreshLanguage() {
        fun update(view: View) {
            (view.getTag(R.id.overlay_label) as? Int)?.let { view.contentDescription = tr(it) }
            if (view is android.view.ViewGroup) {
                for (index in 0 until view.childCount) update(view.getChildAt(index))
            }
        }
        container?.let(::update)
        joystick?.let { it.running = it.running }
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
        val changed = joystick?.routeLocked != active
        joystick?.routeLocked = active
        container?.findViewById<View>(R.id.overlay_end_route)?.visibility = if (active) View.VISIBLE else View.GONE
        if (changed) refreshSize()
    }

    fun updateState(bearingDegrees: Double, running: Boolean) {
        joystick?.apply {
            this.bearingDegrees = bearingDegrees
            this.running = running
        }
    }

    private fun installDragHandler(handle: View, params: WindowManager.LayoutParams) {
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
                    joystick?.onWindowDrag((params.x - oldX) * 120f / side, (params.y - oldY) * 120f / side)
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
    fun toolbar(viewId: Int) = LinearLayout(context).apply {
        id = viewId
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(Color.argb(238, 250, 255, 252))
            setStroke(dp(1), Color.argb(150, 182, 207, 198))
        }
    }
    val tools = toolbar(R.id.overlay_tools)
    val sizing = toolbar(R.id.size_tools).apply { visibility = View.GONE }
    fun control(viewId: Int, icon: Int, label: Int, bar: LinearLayout = tools) = ElasticButton(context, toolbar = true).apply {
        id = viewId
        setImageResource(icon)
        scaleType = ImageView.ScaleType.CENTER
        setTag(R.id.overlay_label, label)
        contentDescription = tr(label)
        bar.addView(this, LinearLayout.LayoutParams(dp(41), dp(44)))
    }
    control(R.id.overlay_return_to_app, R.drawable.ic_return_map, R.string.back_map)
        .setOnClickListener { onReturn() }
    control(R.id.overlay_end_route, R.drawable.ic_end_route, R.string.end_route).apply {
        visibility = if (joystickView.routeLocked) View.VISIBLE else View.GONE
    }
    control(R.id.overlay_resize, R.drawable.ic_dial_size, R.string.resize)
    control(R.id.joystick_drag_handle, R.drawable.ic_drag, R.string.move_dial)
    control(R.id.size_smaller, R.drawable.ic_dial_minus, R.string.smaller, sizing)
    sizing.addView(TextView(context).apply {
        id = R.id.size_value
        gravity = Gravity.CENTER
        setTextColor(0xff12594c.toInt())
        setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
        setSingleLine()
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }, LinearLayout.LayoutParams(dp(52), dp(44)))
    control(R.id.size_larger, R.drawable.ic_dial_plus, R.string.larger, sizing)
    control(R.id.size_restore, R.drawable.ic_dial_reset, R.string.default_size, sizing)
    control(R.id.size_done, R.drawable.ic_dial_done, R.string.finish_size, sizing)
    layout.addView(sizing, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, dp(44), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
    layout.addView(tools, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, dp(44), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
    return layout
}

internal object DialSize {
    const val MIN = 80
    const val MAX = 160
    fun clamp(value: Int) = value.coerceIn(MIN, MAX)
    fun diameter(percent: Int) = 120 * clamp(percent) / 100
    fun anchor(x: Int, oldWidth: Int, width: Int, screen: Int) =
        (x + oldWidth / 2 - width / 2).coerceIn(0, maxOf(0, screen - width))
}
