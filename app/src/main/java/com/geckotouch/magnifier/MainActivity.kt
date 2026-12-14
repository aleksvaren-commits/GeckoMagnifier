package com.geckotouch.magnifier

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable

class MainActivity : Activity() {
    private var serviceStatus: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.statusBarColor = Color.rgb(238, 244, 220)
        window.navigationBarColor = Color.rgb(238, 244, 220)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val scroll = ScrollView(this).apply {
            setBackgroundColor(CREAM)
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(18), dp(28), dp(18))
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(WHITE, 26)
            setPadding(dp(18), dp(12), dp(22), dp(12))
            elevation = dp(3).toFloat()
        }
        val mascot = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        hero.addView(mascot, LinearLayout.LayoutParams(dp(116), dp(116)))
        val heroText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), 0, 0, 0)
        }
        heroText.addView(text("GECKO MAGNIFIER", 30, DARK_GREEN, true))
        heroText.addView(text("Экранная лупа для интерактивных панелей", 17, MUTED, false).apply { setPadding(0, dp(4), 0, 0) })
        hero.addView(heroText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(hero, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(PALE_GREEN, 20)
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        statusCard.addView(text("СОСТОЯНИЕ СЛУЖБЫ", 13, DARK_GREEN, true))
        serviceStatus = text("Проверяем доступность…", 19, DARK, true).apply { setPadding(0, dp(5), 0, 0) }
        statusCard.addView(serviceStatus)
        val statusParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        statusParams.topMargin = dp(14)
        root.addView(statusCard, statusParams)

        val instruction = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(WHITE, 20)
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        instruction.addView(text("БЫСТРЫЙ ЗАПУСК", 13, DARK_GREEN, true))
        instruction.addView(text("1. Включите службу Gecko Magnifier в специальных возможностях Android.\n2. Вернитесь на рабочий стол — появится плавающий маскот-детектив.\n3. Нажмите на маскота, чтобы открыть панель управления, и включите увеличение.", 16, DARK, false).apply { setPadding(0, dp(8), 0, 0) })
        val instructionParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        instructionParams.topMargin = dp(12)
        root.addView(instruction, instructionParams)

        val enable = text("ОТКРЫТЬ НАСТРОЙКИ ДОСТУПНОСТИ", 16, Color.BLACK, true).apply {
            gravity = Gravity.CENTER
            background = rounded(LIME, 16)
            setPadding(dp(20), dp(15), dp(20), dp(15))
            isClickable = true
            isFocusable = true
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val enableParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        enableParams.topMargin = dp(12)
        root.addView(enable, enableParams)
        root.addView(text("Управление: сенсорный экран · USB HID-пульт · Android KeyEvent", 13, MUTED, false).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        })
        scroll.addView(root)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        updateServiceStatus()
    }

    private fun updateServiceStatus() {
        val expected = ComponentName(this, MagnifierAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')?.any { it.equals(expected, ignoreCase = true) } == true
        serviceStatus?.text = if (enabled) "Служба включена · можно пользоваться лупой" else "Служба выключена · нажмите кнопку ниже"
        serviceStatus?.setTextColor(if (enabled) DARK_GREEN else DARK)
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

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val DARK = 0xFF24321D.toInt()
        private const val DARK_GREEN = 0xFF245A18.toInt()
        private const val MUTED = 0xFF65705C.toInt()
        private const val LIME = 0xFF60D812.toInt()
        private const val PALE_GREEN = 0xFFEAF5D5.toInt()
        private const val CREAM = 0xFFF8F7EC.toInt()
        private const val WHITE = 0xFFFFFFFF.toInt()
    }
}
