package com.geckotouch.magnifier

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.MagnificationConfig
import android.graphics.Color
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

/**
 * Uses Android's native accessibility magnification pipeline. This avoids copying
 * 4K frames through CPU bitmaps and lets SurfaceFlinger/GPU perform the zoom.
 */
class MagnifierAccessibilityService : AccessibilityService() {
    private var windowManager: WindowManager? = null
    private var rootOverlay: LinearLayout? = null
    private var panel: LinearLayout? = null
    private var status: TextView? = null
    private var diagnosticsText: TextView? = null
    private val diagnosticLines = ArrayDeque<String>()
    private var isZoomed = false
    private var scale = 2.0f
    private var centerX = 0f
    private var centerY = 0f
    private var screenWidth = 3840f
    private var screenHeight = 2160f
    private var overlayParams: WindowManager.LayoutParams? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val metrics = resources.displayMetrics
        screenWidth = metrics.widthPixels.toFloat()
        screenHeight = metrics.heightPixels.toFloat()
        centerX = screenWidth / 2f
        centerY = screenHeight / 2f
        createOverlay()
    }

    private fun createOverlay() {
        if (rootOverlay != null) return
        val wm = windowManager ?: return
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = null
            setPadding(0, 0, 0, 0)
            elevation = dp(8).toFloat()
        }
        // The detective gecko is the single floating entry point. Tapping it
        // opens/closes the controls directly; there is no secondary G button.
        val bubble = android.widget.ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            contentDescription = "Открыть панель Gecko Magnifier"
            isClickable = true
            isFocusable = true
            elevation = dp(8).toFloat()
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("GECKO MAGNIFIER", 16f, 0xFF245A18.toInt(), true, Gravity.START))
        brand.addView(label("Управление увеличением", 13f, 0xFF65705C.toInt(), false, Gravity.START))
        header.addView(brand, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val close = TextView(this).apply {
            text = "×"
            textSize = 28f
            setTextColor(0xFF245A18.toInt())
            gravity = Gravity.CENTER
            isClickable = true
            setPadding(dp(8), 0, dp(4), 0)
            contentDescription = "Свернуть панель"
            setOnClickListener { togglePanel() }
        }
        header.addView(close, LinearLayout.LayoutParams(dp(40), dp(40)))
        controls.addView(header, LinearLayout.LayoutParams(dp(320), LinearLayout.LayoutParams.WRAP_CONTENT))

        status = label("ВЫКЛ · 2.0×", 23f, 0xFF24321D.toInt(), true, Gravity.CENTER).apply {
            setPadding(0, dp(12), 0, dp(12))
        }
        controls.addView(status, LinearLayout.LayoutParams(dp(320), LinearLayout.LayoutParams.WRAP_CONTENT))

        val toggle = actionButton("ВКЛЮЧИТЬ ЛУПУ", true) { toggleZoom() }
        controls.addView(toggle, LinearLayout.LayoutParams(dp(320), dp(54)))

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val minus = actionButton("−  УМЕНЬШИТЬ", false) { changeScale(-0.5f) }
        val plus = actionButton("+  УВЕЛИЧИТЬ", false) { changeScale(0.5f) }
        row.addView(minus, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
        row.addView(plus, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
        val rowParams = LinearLayout.LayoutParams(dp(320), dp(48)).apply { topMargin = dp(8) }
        controls.addView(row, rowParams)

        val reset = actionButton("↻  СБРОС", false, true) { resetZoom() }
        val resetParams = LinearLayout.LayoutParams(dp(320), dp(46)).apply { topMargin = dp(8) }
        controls.addView(reset, resetParams)

        val diagnosticToggle = actionButton("ДИАГНОСТИКА ПУЛЬТА", false, true) {
            diagnosticsText?.visibility = if (diagnosticsText?.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        val diagnosticToggleParams = LinearLayout.LayoutParams(dp(320), dp(42)).apply { topMargin = dp(8) }
        controls.addView(diagnosticToggle, diagnosticToggleParams)

        val diagnosticActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val clearLog = actionButton("ОЧИСТИТЬ", false, true) { diagnosticLines.clear(); refreshDiagnosticText() }
        val copyLog = actionButton("КОПИРОВАТЬ", false, true) {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Gecko remote diagnostics", diagnosticLines.joinToString("\n")))
        }
        diagnosticActions.addView(clearLog, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(5) })
        diagnosticActions.addView(copyLog, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(5) })
        controls.addView(diagnosticActions, LinearLayout.LayoutParams(dp(320), dp(40)).apply { topMargin = dp(4) })

        diagnosticsText = label("Нажмите любую кнопку пульта…", 12f, 0xFF24321D.toInt(), false, Gravity.START).apply {
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = rounded(0xFFF2F6E8.toInt(), 10f)
            visibility = View.GONE
            maxLines = 10
        }
        controls.addView(diagnosticsText, LinearLayout.LayoutParams(dp(320), dp(150)).apply { topMargin = dp(6) })

        root.addView(bubble, LinearLayout.LayoutParams(dp(68), dp(68)))
        root.addView(controls, LinearLayout.LayoutParams(dp(352), LinearLayout.LayoutParams.WRAP_CONTENT))

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(24)
            y = dp(160)
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        var dragged = false
        bubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (kotlin.math.abs(dx) > dp(5) || kotlin.math.abs(dy) > dp(5)) dragged = true
                    if (dragged) {
                        params.x = (startX - dx.toInt()).coerceAtLeast(0)
                        params.y = (startY + dy.toInt()).coerceAtLeast(0)
                        wm.updateViewLayout(root, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) togglePanel()
                    true
                }
                else -> true
            }
        }
        rootOverlay = root
        panel = controls
        overlayParams = params
        wm.addView(root, params)
    }

    private fun actionButton(label: String, primary: Boolean, neutral: Boolean = false, action: () -> Unit) = TextView(this).apply {
        text = label
        textSize = if (primary) 16f else 13f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        setTextColor(if (neutral) 0xFF245A18.toInt() else 0xFF17220C.toInt())
        gravity = Gravity.CENTER
        background = if (neutral) rounded(0xFFFFFFFF.toInt(), 12f) else rounded(if (primary) 0xFF60D812.toInt() else 0xFFB7ED78.toInt(), 12f)
        setPadding(dp(8), dp(4), dp(8), dp(4))
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean, gravityValue: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        gravity = gravityValue
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun cardBackground() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(0xFFFFFDF4.toInt(), 0xFFEAF5D5.toInt())
    ).apply {
        cornerRadius = dp(18).toFloat()
        setStroke(dp(1), 0xFFD8E8B8.toInt())
    }

    private fun togglePanel() {
        val root = rootOverlay ?: return
        val expanded = panel?.visibility != View.VISIBLE
        panel?.visibility = if (expanded) View.VISIBLE else View.GONE
        // Show either the gecko launcher bubble OR the expanded control card, never both.
        root.getChildAt(0)?.visibility = if (expanded) View.GONE else View.VISIBLE
        root.background = if (expanded) cardBackground() else null
        val inset = if (expanded) dp(8) else 0
        root.setPadding(inset, inset, inset, inset)
        root.requestLayout()
        overlayParams?.let { params ->
            runCatching { windowManager?.updateViewLayout(root, params) }
        }
    }

    private fun toggleZoom() {
        if (isZoomed) resetZoom() else applyZoom()
    }

    private fun applyZoom() {
        if (Build.VERSION.SDK_INT < 30) return
        val config = MagnificationConfig.Builder()
            .setMode(MagnificationConfig.MAGNIFICATION_MODE_FULLSCREEN)
            .setScale(scale)
            .setCenterX(centerX)
            .setCenterY(centerY)
            .build()
        isZoomed = magnificationController.setMagnificationConfig(config, true)
        updateStatus()
    }

    private fun changeScale(delta: Float) {
        scale = (scale + delta).coerceIn(2.0f, 5.0f)
        if (isZoomed) applyZoom() else updateStatus()
    }

    private fun moveCenter(dx: Float, dy: Float) {
        centerX = (centerX + dx).coerceIn(0f, screenWidth)
        centerY = (centerY + dy).coerceIn(0f, screenHeight)
        if (isZoomed) applyZoom()
    }

    private fun resetZoom() {
        magnificationController.reset(true)
        isZoomed = false
        centerX = screenWidth / 2f
        centerY = screenHeight / 2f
        updateStatus()
    }

    private fun updateStatus() {
        status?.text = (if (isZoomed) "ВКЛ" else "ВЫКЛ") + " · ${"%.1f".format(scale)}×"
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        recordKeyEvent(event)
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val step = 100f
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { moveCenter(-step, 0f); isZoomed }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { moveCenter(step, 0f); isZoomed }
            KeyEvent.KEYCODE_DPAD_UP -> { moveCenter(0f, -step); isZoomed }
            KeyEvent.KEYCODE_DPAD_DOWN -> { moveCenter(0f, step); isZoomed }
            KeyEvent.KEYCODE_PLUS, KeyEvent.KEYCODE_EQUALS, KeyEvent.KEYCODE_NUMPAD_ADD,
            KeyEvent.KEYCODE_ZOOM_IN -> { changeScale(0.5f); true }
            KeyEvent.KEYCODE_MINUS, KeyEvent.KEYCODE_NUMPAD_SUBTRACT,
            KeyEvent.KEYCODE_ZOOM_OUT -> { changeScale(-0.5f); true }
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> { toggleZoom(); true }
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                if (isZoomed) { resetZoom(); true } else false
            }
            else -> false
        }
    }


    private fun recordKeyEvent(event: KeyEvent) {
        val actionName = when (event.action) {
            KeyEvent.ACTION_DOWN -> "DOWN"
            KeyEvent.ACTION_UP -> "UP"
            KeyEvent.ACTION_MULTIPLE -> "MULTIPLE"
            else -> event.action.toString()
        }
        val line = "${KeyEvent.keyCodeToString(event.keyCode)} | code=${event.keyCode} | scan=${event.scanCode} | $actionName | device=${event.deviceId} | repeat=${event.repeatCount} | source=0x${event.source.toString(16)}"
        diagnosticLines.addFirst(line)
        while (diagnosticLines.size > 20) diagnosticLines.removeLast()
        refreshDiagnosticText()
    }

    private fun refreshDiagnosticText() {
        diagnosticsText?.text = if (diagnosticLines.isEmpty()) "Нажмите любую кнопку пульта…" else diagnosticLines.joinToString("\n")
    }

    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) = Unit

    override fun onInterrupt() = resetZoom()

    override fun onDestroy() {
        rootOverlay?.let { runCatching { windowManager?.removeView(it) } }
        rootOverlay = null
        super.onDestroy()
    }

    private fun rounded(color: Int, radiusDp: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp.toInt()).toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
