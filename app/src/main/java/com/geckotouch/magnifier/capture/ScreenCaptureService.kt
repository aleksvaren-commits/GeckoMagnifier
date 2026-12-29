package com.geckotouch.magnifier.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import kotlin.math.max
import kotlin.math.min

/** MediaProjection -> sampled crop -> floating circular/rectangular magnifier.
 * This 0.3.1 milestone intentionally uses a bounded CPU RGBA sampling path as a
 * compatibility baseline. It is not yet the final GLES zero-copy renderer.
 */
class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var lens: LensOverlay? = null
    private var lensParams: WindowManager.LayoutParams? = null
    private var frameBitmap: Bitmap? = null
    private var framePixels: IntArray? = null
    private var frameCount = 0L
    private var lastBroadcastAt = 0L
    private var lastRenderedAt = 0L
    // A frame captured while the lens window is visible contains the overlay itself.
    // Drop that frame, hide the overlay, then render the next clean frame.
    private var waitingForCleanFrame = false
    private var screenWidth = 0
    private var screenHeight = 0
    private var densityDpi = 0
    private var zoom = 2.0f
    private var centerX = 0.5f
    private var centerY = 0.5f
    private val lensWidthPx by lazy { (420f * resources.displayMetrics.density).toInt().coerceAtLeast(320) }
    private val lensHeightPx by lazy { (236f * resources.displayMetrics.density).toInt().coerceAtLeast(180) }
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopCapture(); stopSelf(); return START_NOT_STICKY }
            ACTION_ZOOM_2 -> { setZoom(2f); return START_NOT_STICKY }
            ACTION_ZOOM_3 -> { setZoom(3f); return START_NOT_STICKY }
            ACTION_ZOOM_4 -> { setZoom(4f); return START_NOT_STICKY }
        }
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val resultData = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
            else @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        if (resultCode == 0 || resultData == null) {
            broadcastStatus("Нет разрешения MediaProjection", false); stopSelf(); return START_NOT_STICKY
        }
        try {
            startAsForeground()
            startCapture(resultCode, resultData)
        } catch (t: Throwable) {
            Log.e(TAG, "Unable to start magnifier", t)
            broadcastStatus("Ошибка запуска: ${t.javaClass.simpleName}: ${t.message}", false)
            stopCapture(); stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Gecko Magnifier", NotificationManager.IMPORTANCE_LOW))
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID)
            else @Suppress("DEPRECATION") Notification.Builder(this)
        val notification = builder.setContentTitle("Gecko Magnifier")
            .setContentText("Экранная лупа активна")
            .setSmallIcon(android.R.drawable.ic_menu_search).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(NOTIFICATION_ID, notification)
    }

    private fun startCapture(resultCode: Int, resultData: Intent) {
        if (!android.provider.Settings.canDrawOverlays(this)) throw IllegalStateException("Не выдано разрешение отображения поверх окон")
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(resultCode, resultData)
        val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            ?: throw IllegalStateException("Default display not found")
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION") display.getRealMetrics(metrics)
        screenWidth = metrics.widthPixels; screenHeight = metrics.heightPixels; densityDpi = metrics.densityDpi
        createLensOverlay()
        imageReader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 2).also { reader ->
            reader.setOnImageAvailableListener({ source -> onFrame(source) }, Handler(Looper.getMainLooper()))
        }
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                broadcastStatus("Системный захват остановлен", false)
                stopCapture(); stopSelf()
            }
        }, mainHandler)
        virtualDisplay = projection?.createVirtualDisplay("GeckoMagnifierCapture", screenWidth, screenHeight, densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader!!.surface, null, mainHandler)
            ?: throw IllegalStateException("VirtualDisplay was not created")
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_RUNNING, true).apply()
        broadcastStatus("Лупа запущена: ${screenWidth}×${screenHeight}, ${zoom}×. Нажмите на линзу для смены формы.", true)
        Log.i(TAG, "Magnifier started ${screenWidth}x${screenHeight} @ $densityDpi dpi")
    }

    private fun createLensOverlay() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val params = WindowManager.LayoutParams(lensWidthPx, lensHeightPx,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenWidth * 0.62f).toInt().coerceAtLeast(0)
            y = (screenHeight * 0.18f).toInt().coerceAtLeast(0)
        }
        val view = LensOverlay(this, wm, params, { rawX, rawY ->
            centerX = (rawX / screenWidth.toFloat()).coerceIn(0f, 1f)
            centerY = (rawY / screenHeight.toFloat()).coerceIn(0f, 1f)
        }, { circular -> broadcastStatus("Форма линзы: ${if (circular) "круглая" else "прямоугольная"}; увеличение ${zoom}×", true) })
        wm.addView(view, params)
        lensParams = params; lens = view
    }

    private fun onFrame(reader: ImageReader) {
        val image = try { reader.acquireLatestImage() } catch (_: IllegalStateException) { null } ?: return
        image.use { frame ->
            frameCount++
            val now = android.os.SystemClock.elapsedRealtime()
            val activeLens = lens
            if (activeLens != null && !waitingForCleanFrame) {
                // This image was composed while the overlay was visible. Never feed it
                // back into the magnifier: hide the window and wait for a fresh frame.
                waitingForCleanFrame = true
                activeLens.setCaptureVisible(false)
            } else if (activeLens != null && waitingForCleanFrame) {
                // The overlay has been absent for one full capture interval; this frame
                // contains the underlying screen. Render it, then show the lens again.
                waitingForCleanFrame = false
                if (now - lastRenderedAt >= 80L) {
                    lastRenderedAt = now
                    try { renderLensFrame(frame) } catch (t: Throwable) { Log.e(TAG, "Frame render failed", t) }
                }
                activeLens.setCaptureVisible(true)
            }
            if (now - lastBroadcastAt >= 1000L) {
                lastBroadcastAt = now
                broadcastStatus("Лупа работает · ${screenWidth}×${screenHeight} · ${zoom}× · кадров: $frameCount", true)
            }
        }
    }

    private fun renderLensFrame(image: Image) {
        val plane = image.planes.firstOrNull() ?: return
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val outW = 480; val outH = 270
        val bitmap = frameBitmap?.takeIf { !it.isRecycled && it.width == outW && it.height == outH }
            ?: Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also { frameBitmap = it }
        val pixels = framePixels?.takeIf { it.size == outW * outH } ?: IntArray(outW * outH).also { framePixels = it }
        val cropW = (screenWidth / zoom).coerceAtLeast(1f)
        val cropH = (screenHeight / zoom).coerceAtLeast(1f)
        val left = (centerX * screenWidth - cropW / 2f).coerceIn(0f, max(0f, screenWidth - cropW))
        val top = (centerY * screenHeight - cropH / 2f).coerceIn(0f, max(0f, screenHeight - cropH))
        val base = buffer.position()
        for (y in 0 until outH) {
            val sy = (top + (y + 0.5f) * cropH / outH).toInt().coerceIn(0, image.height - 1)
            val row = base + sy * rowStride
            for (x in 0 until outW) {
                val sx = (left + (x + 0.5f) * cropW / outW).toInt().coerceIn(0, image.width - 1)
                val i = row + sx * pixelStride
                val r = buffer.get(i).toInt() and 0xff
                val g = buffer.get(i + 1).toInt() and 0xff
                val b = buffer.get(i + 2).toInt() and 0xff
                val a = if (pixelStride >= 4) buffer.get(i + 3).toInt() and 0xff else 255
                pixels[y * outW + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        bitmap.setPixels(pixels, 0, outW, 0, 0, outW, outH)
        lens?.setFrame(bitmap)
    }

    private fun setZoom(value: Float) {
        zoom = value.coerceIn(2f, 4f)
        broadcastStatus("Увеличение ${zoom}×", true)
    }

    private fun stopCapture() {
        try { virtualDisplay?.release() } catch (_: Throwable) {}; virtualDisplay = null
        try { imageReader?.setOnImageAvailableListener(null, null); imageReader?.close() } catch (_: Throwable) {}; imageReader = null
        try { lens?.let { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } } catch (_: Throwable) {}
        lens = null; lensParams = null; waitingForCleanFrame = false
        frameBitmap?.let { if (!it.isRecycled) it.recycle() }; frameBitmap = null; framePixels = null
        val active = projection; projection = null
        try { active?.stop() } catch (_: Throwable) {}
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_RUNNING, false).apply()
        broadcastStatus("Захват и линза остановлены", false)
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else {
            @Suppress("DEPRECATION") stopForeground(true)
        }
    }

    private fun broadcastStatus(message: String, running: Boolean) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_STATUS, message)
            .putBoolean(KEY_RUNNING, running).putLong(KEY_FRAMES, frameCount).apply()
        sendBroadcast(Intent(ACTION_STATUS).setPackage(packageName).putExtra(EXTRA_STATUS, message).putExtra(EXTRA_RUNNING, running))
    }

    override fun onDestroy() { stopCapture(); super.onDestroy() }

    companion object {
        const val ACTION_STATUS = "com.geckotouch.magnifier.CAPTURE_STATUS"
        const val ACTION_STOP = "com.geckotouch.magnifier.STOP_CAPTURE"
        const val ACTION_ZOOM_2 = "com.geckotouch.magnifier.ZOOM_2"
        const val ACTION_ZOOM_3 = "com.geckotouch.magnifier.ZOOM_3"
        const val ACTION_ZOOM_4 = "com.geckotouch.magnifier.ZOOM_4"
        fun zoomAction(scale: Int): String = when (scale) {
            2 -> ACTION_ZOOM_2
            3 -> ACTION_ZOOM_3
            else -> ACTION_ZOOM_4
        }
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_STATUS = "status"
        const val EXTRA_RUNNING = "running"
        const val PREFS = "capture_test"
        const val KEY_STATUS = "status"
        const val KEY_RUNNING = "running"
        const val KEY_FRAMES = "frames"
        private const val CHANNEL_ID = "gecko_capture"
        private const val NOTIFICATION_ID = 301
        private const val TAG = "GeckoMagnifier"
    }
}
