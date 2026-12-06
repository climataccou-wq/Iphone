package com.ios18.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.hypot

/** Чёрный экран настройки сценария: нажми точку или проведи линию - лаунчер запомнит касание. */
class GestureRecordActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        val v = Rec(this)
        setContentView(v)
        val ic = WindowCompat.getInsetsController(window, v)
        ic.hide(WindowInsetsCompat.Type.systemBars())
        ic.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private inner class Rec(c: Context) : View(c) {
        private val pts = ArrayList<PointF>()
        private var t0 = 0L
        private var dur = 0L
        private var done = false
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; strokeWidth = 10f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF8E8E93.toInt(); textSize = 44f; textAlign = Paint.Align.CENTER }

        override fun onDraw(cv: Canvas) {
            cv.drawColor(Color.BLACK)
            if (pts.isEmpty()) {
                cv.drawText("Нажми точку или проведи линию", width / 2f, height / 2f - 30f, hint)
                cv.drawText("Лаунчер повторит это касание", width / 2f, height / 2f + 40f, hint)
                return
            }
            val p = Path()
            p.moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) p.lineTo(pts[i].x, pts[i].y)
            cv.drawPath(p, line)
            cv.drawCircle(pts[0].x, pts[0].y, 24f, dot)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (done) return true
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { pts.clear(); pts.add(PointF(e.x, e.y)); t0 = e.eventTime }
                MotionEvent.ACTION_MOVE -> {
                    if (pts.isNotEmpty()) {
                        val l = pts[pts.size - 1]
                        if (hypot(e.x - l.x, e.y - l.y) > 6f) pts.add(PointF(e.x, e.y))
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (pts.isNotEmpty()) {
                        pts.add(PointF(e.x, e.y)); dur = e.eventTime - t0; done = true
                        postDelayed({ finishWith() }, 450)
                    }
                }
                MotionEvent.ACTION_CANCEL -> pts.clear()
            }
            invalidate()
            return true
        }

        private fun sample(l: List<PointF>, n: Int): List<PointF> =
            if (l.size <= n) l else List(n) { i -> l[(i * (l.size - 1)) / (n - 1)] }

        private fun finishWith() {
            var len = 0f
            for (i in 1 until pts.size) len += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
            val tap = len < 30f
            val use = if (tap) listOf(pts[0]) else sample(pts, 24)
            val arr = JSONArray()
            for (p in use) arr.put(JSONArray().put((p.x / width).toDouble()).put((p.y / height).toDouble()))
            val d = if (tap) (if (dur > 450L) dur else 60L) else dur.coerceIn(120L, 3000L)
            setResult(Activity.RESULT_OK, Intent().putExtra("g", JSONObject().put("d", d).put("p", arr).toString()))
            finish()
        }
    }
}
