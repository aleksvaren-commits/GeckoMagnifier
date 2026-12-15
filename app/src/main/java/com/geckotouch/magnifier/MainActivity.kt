package com.geckotouch.magnifier

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.geckotouch.magnifier.capture.ScreenCaptureService
import com.geckotouch.magnifier.nativezoom.NativeMagnificationService
import android.accessibilityservice.AccessibilityService
import android.content.pm.PackageManager

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var overlayStatus: TextView
    private var overlayView: View? = null
    private var receiverRegistered = false

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ScreenCaptureService.ACTION_STATUS) return
            status.text = intent.getStringExtra(ScreenCaptureService.EXTRA_STATUS) ?: "Нет данных"
            status.setTextColor(if (intent.getBooleanExtra(ScreenCaptureService.EXTRA_RUNNING, false)) GREEN_DARK else DARK)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.statusBarColor = CREAM
        window.navigationBarColor = CREAM
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val scroll = ScrollView(this).apply { setBackgroundColor(CREAM); isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(18), dp(28), dp(22))
        }

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(WHITE, 22)
            setPadding(dp(22), dp(18), dp(22), dp(18))
            elevation = dp(3).toFloat()
        }
        hero.addView(text("GECKO MAGNIFIER 0.4.1 · REMOTE SCREEN ZOOM", 27, GREEN_DARK, true))
        hero.addView(text("Native Magnification Prototype · Amlogic A311D2 · Android 14", 16, MUTED, false).apply { setPadding(0, dp(6), 0, 0) })
        hero.addView(text("RAM 8 ГБ · накопитель 128 ГБ · целевой экран 4K UHD", 14, MUTED, false).apply { setPadding(0, dp(4), 0, 0) })
        root.addView(hero, matchWrap().apply { bottomMargin = dp(12) })

        val note = card()
        note.addView(text("ЦЕЛЬ ЭТОЙ ВЕРСИИ", 13, GREEN_DARK, true))
        note.addView(text("Проверить настоящую плавающую экранную лупу: MediaProjection захватывает изображение, а отдельное Overlay-окно показывает увеличенную область. Accessibility Service не используется.", 16, DARK, false).apply { setPadding(0, dp(7), 0, 0) })
        root.addView(note, matchWrap().apply { bottomMargin = dp(12) })

        val captureCard = card()
        captureCard.addView(text("ТЕСТ 1 · MEDIA PROJECTION", 14, GREEN_DARK, true))
        captureCard.addView(text("Запрашивает системное согласие, запускает захват и выводит поверх любых обычных приложений круглую линзу. Нажмите на линзу, чтобы переключить её в прямоугольную; перетаскивайте линзу пальцем.", 15, DARK, false).apply { setPadding(0, dp(6), 0, dp(10)) })
        captureCard.addView(actionButton("ЗАПРОСИТЬ ЗАХВАТ ЭКРАНА") { requestScreenCapture() })
        captureCard.addView(actionButton("УВЕЛИЧИТЬ  +0,5×", secondary = true) { sendLensCommand(ScreenCaptureService.ACTION_ZOOM_IN) }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        captureCard.addView(actionButton("УМЕНЬШИТЬ  −0,5×", secondary = true) { sendLensCommand(ScreenCaptureService.ACTION_ZOOM_OUT) }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        captureCard.addView(actionButton("ОСТАНОВИТЬ ЗАХВАТ", secondary = true) { stopCapture() }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        status = text("Захват ещё не запускался", 15, DARK, true).apply { setPadding(0, dp(10), 0, 0) }
        captureCard.addView(status)
        root.addView(captureCard, matchWrap().apply { bottomMargin = dp(12) })

        val overlayCard = card()
        overlayCard.addView(text("ТЕСТ 2 · OVERLAY WINDOW", 14, GREEN_DARK, true))
        overlayCard.addView(text("Проверяет разрешение на отображение поверх других приложений. После выдачи разрешения можно показать тестовый плавающий индикатор.", 15, DARK, false).apply { setPadding(0, dp(6), 0, dp(10)) })
        overlayCard.addView(actionButton("ОТКРЫТЬ НАСТРОЙКУ OVERLAY") { requestOverlayPermission() })
        overlayCard.addView(actionButton("ПОКАЗАТЬ / СКРЫТЬ ТЕСТОВОЕ ОКНО", secondary = true) { toggleOverlayTest() }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        overlayStatus = text("Разрешение: ${if (Settings.canDrawOverlays(this)) "выдано" else "не выдано"}", 15, DARK, true).apply { setPadding(0, dp(10), 0, 0) }
        overlayCard.addView(overlayStatus)
        root.addView(overlayCard, matchWrap().apply { bottomMargin = dp(12) })

        val nativeCard = card()
        nativeCard.addView(text("ТЕСТ 3 · NATIVE ANDROID MAGNIFICATION", 14, GREEN_DARK, true))
        nativeCard.addView(text("Основной режим: полноэкранное системное увеличение Android. Кнопки ниже проверяют масштаб и перемещение области просмотра; служба также пробует принимать D-pad и +/- с пульта. Требуется включить службу Gecko Magnifier в специальных возможностях. Сначала проверяем полноэкранный режим, затем оконный, если прошивка его поддерживает.", 15, DARK, false).apply { setPadding(0, dp(6), 0, dp(10)) })
        nativeCard.addView(actionButton("ОТКРЫТЬ НАСТРОЙКИ СПЕЦИАЛЬНЫХ ВОЗМОЖНОСТЕЙ") {
            try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            catch (t: Throwable) { status.text = "Не удалось открыть настройки: ${t.message}" }
        })
        nativeCard.addView(actionButton("ВКЛЮЧИТЬ СИСТЕМНОЕ УВЕЛИЧЕНИЕ 2×", secondary = true) {
            val service = NativeMagnificationService.instance
            status.text = when {
                service == null -> "Служба не подключена. Включите Gecko Magnifier в специальных возможностях и вернитесь сюда."
                service.enableFullscreen(2f) -> "Системное полноэкранное увеличение включено (2×)."
                else -> "Android не принял конфигурацию увеличения."
            }
        }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        nativeCard.addView(actionButton("ОКОННАЯ ЛУПА 2× (ЕСЛИ ПОДДЕРЖИВАЕТСЯ)", secondary = true) {
            val supported = packageManager.hasSystemFeature(PackageManager.FEATURE_WINDOW_MAGNIFICATION)
            val service = NativeMagnificationService.instance
            status.text = when {
                !supported -> "Прошивка не объявляет FEATURE_WINDOW_MAGNIFICATION. Оконный режим недоступен через публичный API."
                service == null -> "Сначала включите службу Gecko Magnifier в специальных возможностях."
                service.enableWindow(2f) -> "Системная оконная лупа включена."
                else -> "Не удалось включить оконную лупу."
            }
        }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        nativeCard.addView(actionButton("УВЕЛИЧИТЬ / УМЕНЬШИТЬ", secondary = true) {
            val service = NativeMagnificationService.instance
            val current = service?.magnificationController?.magnificationConfig?.scale ?: 2f
            val next = if (current >= 5f) 2f else current + 0.5f
            status.text = if (service?.setZoom(next) == true) "Системный масштаб: ${next}×" else "Служба не подключена или API недоступен."
        }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        nativeCard.addView(actionButton("ВЫКЛЮЧИТЬ СИСТЕМНОЕ УВЕЛИЧЕНИЕ", secondary = true) {
            status.text = if (NativeMagnificationService.instance?.disableMagnification() == true) "Системное увеличение выключено." else "Служба не подключена."
        }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        val windowFeature = packageManager.hasSystemFeature(PackageManager.FEATURE_WINDOW_MAGNIFICATION)
        nativeCard.addView(text("Поддержка оконной лупы в прошивке: ${if (windowFeature) "объявлена" else "не обнаружена"}", 14, MUTED, true).apply { setPadding(0, dp(9), 0, 0) })
        nativeCard.addView(actionButton("УВЕЛИЧИТЬ +0,5×", secondary = true) { NativeMagnificationService.instance?.zoomBy(0.5f); status.text = "Команда увеличения отправлена" }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        nativeCard.addView(actionButton("УМЕНЬШИТЬ −0,5×", secondary = true) { NativeMagnificationService.instance?.zoomBy(-0.5f); status.text = "Команда уменьшения отправлена" }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        nativeCard.addView(actionButton("← ПЕРЕМЕСТИТЬ ВЛЕВО", secondary = true) { NativeMagnificationService.instance?.moveBy(-160f, 0f) }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        nativeCard.addView(actionButton("ВВЕРХ ↑", secondary = true) { NativeMagnificationService.instance?.moveBy(0f, -160f) }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        nativeCard.addView(actionButton("ВНИЗ ↓", secondary = true) { NativeMagnificationService.instance?.moveBy(0f, 160f) }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        nativeCard.addView(actionButton("ВПРАВО →", secondary = true) { NativeMagnificationService.instance?.moveBy(160f, 0f) }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        nativeCard.addView(actionButton("СБРОСИТЬ МАСШТАБ И ПОЗИЦИЮ", secondary = true) { NativeMagnificationService.instance?.disableMagnification(); status.text = "Масштаб сброшен" }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(7) })
        root.addView(nativeCard, matchWrap().apply { bottomMargin = dp(12) })

        val limits = card()
        limits.addView(text("ВАЖНО", 13, GREEN_DARK, true))
        limits.addView(text("Это прототип реальной линзы. Рендеринг пока выполняется через CPU и ограничен примерно 12,5 обновлениями/с; это не финальная GPU-версия. Защищённые окна и DRM могут быть недоступны. MediaProjection нужно подтверждать для каждой новой сессии. Проверяйте, не попадает ли сама линза повторно в захват.", 14, MUTED, false).apply { setPadding(0, dp(6), 0, 0) })
        root.addView(limits, matchWrap())

        scroll.addView(root)
        setContentView(scroll)
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        if (!receiverRegistered) {
            val filter = IntentFilter(ScreenCaptureService.ACTION_STATUS)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(statusReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(statusReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    override fun onPause() {
        if (receiverRegistered) {
            unregisterReceiver(statusReceiver)
            receiverRegistered = false
        }
        super.onPause()
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CAPTURE) {
            if (resultCode == RESULT_OK && data != null) {
                val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
                    putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
                }
                try {
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
                    status.text = "Запрос передан службе. Ожидаем первые кадры…"
                } catch (t: Throwable) {
                    status.text = "Не удалось запустить сервис: ${t.javaClass.simpleName}: ${t.message}"
                }
            } else {
                status.text = "Согласие на захват не предоставлено"
            }
        }
    }

    private fun sendLensCommand(action: String) {
        startService(Intent(this, ScreenCaptureService::class.java).setAction(action))
    }

    private fun requestScreenCapture() {
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CAPTURE)
        } catch (t: Throwable) {
            status.text = "Не удалось открыть MediaProjection: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    private fun stopCapture() {
        startService(Intent(this, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP))
        status.text = "Отправлена команда остановки"
    }

    private fun requestOverlayPermission() {
        if (Settings.canDrawOverlays(this)) {
            overlayStatus.text = "Разрешение уже выдано"
            return
        }
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (t: Throwable) {
            overlayStatus.text = "Не удалось открыть разрешения: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    private fun toggleOverlayTest() {
        if (overlayView != null) {
            try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(overlayView) } catch (_: Throwable) {}
            overlayView = null
            overlayStatus.text = "Тестовое окно скрыто"
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            overlayStatus.text = "Сначала выдайте разрешение Overlay"
            return
        }
        try {
            val badge = TextView(this).apply {
                text = "GECKO · OVERLAY TEST"
                textSize = 16f
                setTextColor(Color.BLACK)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(12), dp(18), dp(12))
                background = rounded(LIME, 18)
                elevation = dp(8).toFloat()
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.END; x = dp(24); y = dp(80) }
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(badge, params)
            overlayView = badge
            overlayStatus.text = "Тестовое окно отображается поверх приложения"
        } catch (t: Throwable) {
            overlayStatus.text = "Ошибка Overlay: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    private fun refreshStatus() {
        val prefs = getSharedPreferences(ScreenCaptureService.PREFS, MODE_PRIVATE)
        status.text = prefs.getString(ScreenCaptureService.KEY_STATUS, "Захват ещё не запускался")
        overlayStatus.text = "Разрешение: ${if (Settings.canDrawOverlays(this)) "выдано" else "не выдано"}"
    }

    override fun onDestroy() {
        overlayView?.let { try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } catch (_: Throwable) {} }
        overlayView = null
        super.onDestroy()
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(WHITE, 18)
        setPadding(dp(18), dp(14), dp(18), dp(14))
        elevation = dp(1).toFloat()
    }

    private fun actionButton(label: String, secondary: Boolean = false, action: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(if (secondary) GREEN_DARK else Color.BLACK)
        background = rounded(if (secondary) PALE_GREEN else LIME, 14)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun matchWrap() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQUEST_CAPTURE = 4103
        private const val DARK = 0xFF24321D.toInt()
        private const val GREEN_DARK = 0xFF245A18.toInt()
        private const val MUTED = 0xFF65705C.toInt()
        private const val LIME = 0xFF60D812.toInt()
        private const val PALE_GREEN = 0xFFEAF5D5.toInt()
        private const val CREAM = 0xFFF8F7EC.toInt()
        private const val WHITE = 0xFFFFFFFF.toInt()
    }
}
