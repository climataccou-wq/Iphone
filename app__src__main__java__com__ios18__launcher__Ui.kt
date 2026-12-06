package com.ios18.launcher

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

const val MATCH = -1
const val WRAP = -2

/** Инверсия: чёрный логотип на белом -> белый на чёрном. */
val INVERT = ColorMatrixColorFilter(
    floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)
)

fun Context.px(v: Int) = (v * resources.displayMetrics.density).toInt()
fun roundBg(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = r.toFloat() }
fun lp(w: Int, h: Int, wt: Float = 0f) = LinearLayout.LayoutParams(w, h, wt)

fun Activity.edgeToEdge(root: View, pad: View) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.statusBarColor = Color.TRANSPARENT
    window.navigationBarColor = Color.TRANSPARENT
    WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
    ViewCompat.setOnApplyWindowInsetsListener(root) { _, i ->
        val b = i.getInsets(WindowInsetsCompat.Type.systemBars())
        pad.setPadding(0, b.top, 0, b.bottom); i
    }
}
