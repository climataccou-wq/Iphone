package com.ios18.launcher

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Панель управления: открывается с обычного рабочего стола. */
class ControlActivity : Activity() {
    private lateinit var status: TextView

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun btn(text: String, color: Int, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        isAllCaps = false
        textSize = 17f
        background = GradientDrawable().apply { setColor(color); cornerRadius = dp(16).toFloat() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply { topMargin = dp(14) }
        setOnClickListener { onClick() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xFF111114.toInt())
            setPadding(dp(28), dp(28), dp(28), dp(28))
        }
        root.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.apple_logo); colorFilter = INVERT
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(72)).apply { bottomMargin = dp(12) }
        })
        root.addView(TextView(this).apply {
            text = "iOS 18 Launcher"; textSize = 30f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        })
        status = TextView(this).apply {
            textSize = 15f; setTextColor(0xFFAAAAAA.toInt()); gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(20))
        }
        root.addView(status)

        root.addView(btn("Включить iOS 18", 0xFF0A84FF.toInt()) {
            if (!IosMode.canOverlay(this)) {
                Toast.makeText(this, "Разреши показ поверх других окон и нажми снова", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                IosMode.enable(this)
            }
        })
        root.addView(btn("Выйти из iOS 18", 0xFFFF453A.toInt()) {
            IosMode.exit(this)
            Toast.makeText(this, "iOS 18 выключен", Toast.LENGTH_SHORT).show()
        })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        status.text = (if (IosMode.isEnabled(this)) "iOS 18: включён" else "iOS 18: выключен") +
            "\nПлавающее меню: " + (if (IosMode.canOverlay(this)) "разрешено" else "нужно разрешение")
    }
}
