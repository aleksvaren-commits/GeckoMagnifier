package com.geckotouch.magnifier.nativezoom

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.MagnificationConfig
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent

/** Experimental bridge to Android's compositor-backed magnification controller. */
class NativeMagnificationService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(TAG, "Connected; window feature=${packageManager.hasSystemFeature(PackageManager.FEATURE_WINDOW_MAGNIFICATION)}")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    fun enableFullscreen(scale: Float = 2f): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        val config = MagnificationConfig.Builder()
            .setMode(MagnificationConfig.MAGNIFICATION_MODE_FULLSCREEN)
            .setActivated(true)
            .setScale(scale.coerceIn(2f, 5f))
            .build()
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
