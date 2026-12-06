package com.ios18.launcher

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/** Служба, которая нажимает и листает за пользователя (нужна для касаний в сценариях). */
class GestureService : AccessibilityService() {
    companion object {
        @Volatile var instance: GestureService? = null
        fun perform(s: Step): Boolean = instance?.doGesture(s) ?: false
    }

    override fun onServiceConnected() { super.onServiceConnected(); instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    @Suppress("DEPRECATION")
    private fun screen(): Pair<Float, Float> {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.maximumWindowMetrics.bounds
            return b.width().toFloat() to b.height().toFloat()
        }
        val m = DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(m)
        return m.widthPixels.toFloat() to m.heightPixels.toFloat()
    }

    private fun doGesture(s: Step): Boolean {
        if (s.pts.isEmpty()) return false
        val (w, h) = screen()
        val p = Path()
        p.moveTo(s.pts[0].first * w, s.pts[0].second * h)
        for (k in 1 until s.pts.size) p.lineTo(s.pts[k].first * w, s.pts[k].second * h)
        val d = s.dur.coerceIn(50L, 5000L)
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0L, d)).build()
        return dispatchGesture(g, null, null)
    }
}
