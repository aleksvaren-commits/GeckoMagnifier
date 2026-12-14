package com.geckotouch.magnifier

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 32, 48, 32)
            setBackgroundColor(0xFF474747.toInt())
        }
        val title = TextView(this).apply {
            text = "Gecko Magnifier"
            textSize = 34f
            setTextColor(0xFF60D812.toInt())
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        }
        val subtitle = TextView(this).apply {
            text = "Экранная лупа для интерактивных панелей Geckotouch"
            textSize = 20f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 28)
        }
        val steps = TextView(this).apply {
            text = "Для работы включите службу Gecko Magnifier в настройках специальных возможностей Android.\n\nПосле включения на экране появится плавающая кнопка. Нажмите её, чтобы открыть управление увеличением."
            textSize = 18f
            setTextColor(0xFFF2F2F2.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 28)
        }
        val enable = Button(this).apply {
            text = "ОТКРЫТЬ НАСТРОЙКИ ДОСТУПНОСТИ"
            setTextColor(0xFF202020.toInt())
            setBackgroundColor(0xFF60D812.toInt())
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val note = TextView(this).apply {
            text = "MVP 0.1.1 · Android 14 · 4K UHD · Landscape"
            textSize = 13f
            setTextColor(0xFFBDBDBD.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 0)
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(steps)
        root.addView(enable)
        root.addView(note)
        setContentView(root)
    }
}
