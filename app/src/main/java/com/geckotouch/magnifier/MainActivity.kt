package com.geckotouch.magnifier

import android.app.Activity
import android.content.*
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.geckotouch.magnifier.capture.ScreenCaptureService

class MainActivity : Activity() {
    private lateinit var status: TextView
    private var registered = false
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ScreenCaptureService.ACTION_STATUS)
                status.text = intent.getStringExtra(ScreenCaptureService.EXTRA_STATUS) ?: "Нет данных"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.statusBarColor = BG; window.navigationBarColor = BG
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(20), dp(28), dp(20)); setBackgroundColor(BG)
        }
        root.addView(label("GECKO MAGNIFIER", 30, GREEN, true))
        root.addView(label("Экранная лупа · версия 0.5.0", 17, MUTED, false).apply { setPadding(0, dp(5), 0, dp(18)) })
        root.addView(label("ПЛАВАЮЩАЯ ПРЯМОУГОЛЬНАЯ ЛУПА", 17, GREEN, true))
        root.addView(label("Увеличивает выбранную область поверх обычных приложений. Перемещайте лупу пальцем. Для запуска потребуется разрешить отображение поверх окон и подтвердить захват экрана.", 16, DARK, false).apply { setPadding(0, dp(8), 0, dp(12)) })
        root.addView(button("РАЗРЕШИТЬ ОТОБРАЖЕНИЕ ПОВЕРХ ОКОН", false) { requestOverlay() })
        root.addView(button("ЗАПУСТИТЬ ЛУПУ", true) { requestCapture() })
        root.addView(label("МАСШТАБ", 15, GREEN, true).apply { setPadding(0, dp(15), 0, dp(7)) })
        val scales = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf(2, 3, 4).forEach { n -> scales.addView(button("${n}×", false) {
            send(ScreenCaptureService.zoomAction(n))
        }, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginEnd = dp(7) }) }
        root.addView(scales)
        root.addView(button("ОСТАНОВИТЬ ЛУПУ", false) { send(ScreenCaptureService.ACTION_STOP) })
        status = label("Готово к запуску", 16, DARK, true).apply { setPadding(0, dp(16), 0, 0) }
        root.addView(status)
        root.addView(label("Пульт будет подключён отдельным этапом. Защищённое видео и некоторые системные окна могут быть недоступны для захвата.", 13, MUTED, false).apply { setPadding(0, dp(12), 0, 0) })
        setContentView(ScrollView(this).apply { addView(root); isFillViewport = true })
    }

    override fun onResume() {
        super.onResume()
        if (!registered) {
            val f = IntentFilter(ScreenCaptureService.ACTION_STATUS)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, RECEIVER_NOT_EXPORTED)
            else @Suppress("DEPRECATION") registerReceiver(receiver, f)
            registered = true
        }
    }
    override fun onPause() {
        if (registered) { unregisterReceiver(receiver); registered = false }
        super.onPause()
    }
    @Deprecated("Deprecated Android callback retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_CAPTURE) return
        if (resultCode != RESULT_OK || data == null) { status.text = "Разрешение на захват не предоставлено"; return }
        val i = Intent(this, ScreenCaptureService::class.java).apply {
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
        }
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
            status.text = "Запускаем экранную лупу…"
        } catch (t: Throwable) { status.text = "Ошибка запуска: ${t.javaClass.simpleName}: ${t.message}" }
    }
    private fun requestCapture() {
        if (!Settings.canDrawOverlays(this)) { status.text = "Сначала разрешите отображение поверх окон"; requestOverlay(); return }
        try {
            val m = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(m.createScreenCaptureIntent(), REQUEST_CAPTURE)
        } catch (t: Throwable) { status.text = "Ошибка запроса захвата: ${t.message}" }
    }
    private fun requestOverlay() {
        if (Settings.canDrawOverlays(this)) { status.text = "Разрешение уже выдано"; return }
        try { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
        catch (t: Throwable) { status.text = "Не удалось открыть настройки: ${t.message}" }
    }
    private fun send(action: String) {
        try { startService(Intent(this, ScreenCaptureService::class.java).setAction(action)) }
        catch (t: Throwable) { status.text = "Команда не выполнена: ${t.message}" }
    }
    private fun button(caption: String, primary: Boolean, click: () -> Unit) = TextView(this).apply {
        text = caption; textSize = 16f; gravity = Gravity.CENTER
        setTextColor(if (primary) 0xff17200f.toInt() else GREEN)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(if (primary) LIME else WHITE); cornerRadius = dp(14).toFloat()
        }
        setPadding(dp(12), dp(13), dp(12), dp(13)); isClickable = true; isFocusable = true
        setOnClickListener { click() }
    }
    private fun label(value: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    companion object {
        private const val REQUEST_CAPTURE = 4102
        private const val BG = 0xfff3f5ef.toInt()
        private const val WHITE = 0xffffffff.toInt()
        private const val DARK = 0xff263126.toInt()
        private const val MUTED = 0xff687468.toInt()
        private const val GREEN = 0xff27652b.toInt()
        private const val LIME = 0xffb8e34b.toInt()
    }
}