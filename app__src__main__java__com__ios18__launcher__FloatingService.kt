package com.ios18.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs

/** Маленькое летающее меню, всегда поверх всех приложений. */
class FloatingService : Service() {
    private lateinit var wm: WindowManager
    private var root: LinearLayout? = null

    companion object {
        fun start(c: Context) = ContextCompat.startForegroundService(c, Intent(c, FloatingService::class.java))
        fun stop(c: Context) { c.stopService(Intent(c, FloatingService::class.java)) }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()
        if (root == null) showBubble()
        return START_STICKY
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("ios18", "iOS 18 меню", NotificationManager.IMPORTANCE_MIN))
        val n: Notification = Notification.Builder(this, "ios18")
            .setContentTitle("iOS 18 Launcher")
            .setContentText("Плавающее меню активно")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .build()
        ServiceCompat.startForeground(
            this, 1, n,
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
    }

    private fun menuButton(text: String, color: Int, onClick: () -> Unit) = TextView(this).apply {
        this.text = text
        setTextColor(color)
        textSize = 14f
        setPadding(dp(14), dp(10), dp(14), dp(10))
        setOnClickListener { onClick() }
    }

    private fun showBubble() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = dp(8); y = dp(220) }

        val bubble = TextView(this).apply {
            text = "iOS"; setTextColor(Color.WHITE); textSize = 12f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xCC1C1C1E.toInt()); setStroke(dp(1), 0x66FFFFFF) }
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply { setColor(0xEE2C2C2E.toInt()); cornerRadius = dp(16).toFloat() }
            (layoutParams as? LinearLayout.LayoutParams)
        }
        panel.addView(menuButton("🏠  Домой iOS", Color.WHITE) {
            panel.visibility = View.GONE; wm.updateViewLayout(root, lp)
            startActivity(Intent().setComponent(IosMode.alias(this)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        panel.addView(menuButton("⏻  Выйти из iOS 18", 0xFFFF453A.toInt()) { IosMode.exit(this) })

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(bubble); addView(panel)
        }
        root = container

        bubble.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - sx; val dy = e.rawY - sy
                        if (abs(dx) > 12 || abs(dy) > 12) moved = true
                        if (moved) { lp.x = ox + dx.toInt(); lp.y = oy + dy.toInt(); wm.updateViewLayout(container, lp) }
                    }
                    MotionEvent.ACTION_UP -> if (!moved) {
                        panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                        wm.updateViewLayout(container, lp)
                    }
                }
                return true
            }
        })
        wm.addView(container, lp)
    }

    override fun onDestroy() {
        try { root?.let { wm.removeView(it) } } catch (_: Exception) {}
        root = null
        super.onDestroy()
    }
}
