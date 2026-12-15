package com.geckotouch.magnifier.nativezoom

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.MagnificationConfig
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.KeyEvent
import android.util.DisplayMetrics
import android.view.WindowManager

/** Experimental bridge to Android's compositor-backed magnification controller. */
class NativeMagnificationService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(TAG, "Connected; window feature=${packageManager.hasSystemFeature(PackageManager.FEATURE_WINDOW_MAGNIFICATION)}")
    }

    private var currentScale = 2f
    private var centerX = 0f
    private var centerY = 0f

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return false
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> moveBy(0f, -120f)
            KeyEvent.KEYCODE_DPAD_DOWN -> moveBy(0f, 120f)
            KeyEvent.KEYCODE_DPAD_LEFT -> moveBy(-120f, 0f)
            KeyEvent.KEYCODE_DPAD_RIGHT -> moveBy(120f, 0f)
            KeyEvent.KEYCODE_PLUS, KeyEvent.KEYCODE_EQUALS -> zoomBy(0.5f)
            KeyEvent.KEYCODE_MINUS -> zoomBy(-0.5f)
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> toggleMagnification()
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> { disableMagnification(); true }
            else -> false
        }
    }

    fun toggleMagnification(): Boolean {
        val active = magnificationController.magnificationConfig?.isActivated == true
        return if (active) disableMagnification() else enableFullscreen(currentScale)
    }

    fun zoomBy(delta: Float): Boolean {
        val current = magnificationController.magnificationConfig
        val next = ((current?.scale ?: currentScale) + delta).coerceIn(1f, 5f)
        if (next <= 1f) return disableMagnification()
        currentScale = next
        return if (current?.isActivated == true) setZoom(next) else enableFullscreen(next)
    }

    fun moveBy(dx: Float, dy: Float): Boolean {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        val current = magnificationController.magnificationConfig
        val scale = (current?.scale ?: currentScale).coerceIn(2f, 5f)
        val maxX = metrics.widthPixels.toFloat()
        val maxY = metrics.heightPixels.toFloat()
        val x = (if (current != null && current.centerX > 0f) current.centerX else maxX / 2f) + dx / scale
        val y = (if (current != null && current.centerY > 0f) current.centerY else maxY / 2f) + dy / scale
        centerX = x.coerceIn(0f, maxX)
        centerY = y.coerceIn(0f, maxY)
        val config = MagnificationConfig.Builder()
            .setMode(MagnificationConfig.MAGNIFICATION_MODE_FULLSCREEN)
            .setActivated(true).setScale(scale)
            .setCenterX(centerX).setCenterY(centerY).build()
        return magnificationController.setMagnificationConfig(config, false)
    }

    fun enableFullscreen(scale: Float = 2f): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        val config = MagnificationConfig.Builder()
            .setMode(MagnificationConfig.MAGNIFICATION_MODE_FULLSCREEN)
            .setActivated(true)
            .setScale(scale.coerceIn(2f, 5f))
            .build()
        currentScale = scale.coerceIn(2f, 5f)
        return magnificationController.setMagnificationConfig(config, false)
    }

    fun enableWindow(scale: Float = 2f): Boolean {
        if (Build.VERSION.SDK_INT < 33 || !packageManager.hasSystemFeature(PackageManager.FEATURE_WINDOW_MAGNIFICATION)) return false
        val config = MagnificationConfig.Builder()
            .setMode(MagnificationConfig.MAGNIFICATION_MODE_WINDOW)
            .setActivated(true)
            .setScale(scale.coerceIn(2f, 5f))
            .build()
        return magnificationController.setMagnificationConfig(config, false)
    }

    fun setZoom(scale: Float): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        val current = magnificationController.magnificationConfig
        val mode = current?.mode ?: MagnificationConfig.MAGNIFICATION_MODE_DEFAULT
        val config = MagnificationConfig.Builder()
            .setMode(mode)
            .setActivated(true)
            .setScale(scale.coerceIn(2f, 5f))
            .apply {
                if (current != null) {
                    setCenterX(current.centerX)
                    setCenterY(current.centerY)
                }
            }
            .build()
        return magnificationController.setMagnificationConfig(config, false)
    }

    fun moveCenter(x: Float, y: Float): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        val current = magnificationController.magnificationConfig
        val config = MagnificationConfig.Builder()
            .setMode(current?.mode ?: MagnificationConfig.MAGNIFICATION_MODE_DEFAULT)
            .setActivated(true)
            .setScale(current?.scale ?: 2f)
            .setCenterX(x.coerceAtLeast(0f))
            .setCenterY(y.coerceAtLeast(0f))
            .build()
        return magnificationController.setMagnificationConfig(config, false)
    }

    fun disableMagnification(): Boolean = magnificationController.reset(true)

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    companion object {
        @Volatile var instance: NativeMagnificationService? = null
            private set
        private const val TAG = "GeckoNativeZoom"
    }
}
