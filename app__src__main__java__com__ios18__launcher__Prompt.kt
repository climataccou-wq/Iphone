package com.ios18.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.*

/** Передаёт шаг сценария (код / ввод текста) окну PromptActivity и ждёт ответ. */
object Prompt {
    @Volatile var step: Step? = null
    @Volatile var cb: ((Boolean, String) -> Unit)? = null

    fun start(c: Context, s: Step, done: (Boolean, String) -> Unit) {
        step = s
        cb = done
        c.startActivity(Intent(c, PromptActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }

    fun finish(ok: Boolean, text: String) {
        val f = cb
        cb = null; step = null
        f?.invoke(ok, text)
    }
}

/** Прозрачное окно поверх любого приложения: экран ввода кода или окно ввода текста. */
class PromptActivity : Activity() {
    private var delivered = false
    private lateinit var root: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val s = Prompt.step
        if (s == null) { delivered = true; finish(); return }
        root = FrameLayout(this)
        setContentView(root)
        if (s.type == "code") codeUi(s) else inputUi(s)
    }

    private fun deliver(ok: Boolean, text: String) {
        if (delivered) return
        delivered = true
        finish()
        overridePendingTransition(0, 0)
        Prompt.finish(ok, text)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { deliver(false, "") }

    override fun onDestroy() {
        if (!delivered) { delivered = true; Prompt.finish(false, "") }
        super.onDestroy()
    }

    // ---------- ввод кода ----------
    private fun codeUi(s: Step) {
        val code = s.body
        if (code.isEmpty()) { deliver(true, ""); return }
        root.setBackgroundColor(0xF2000000.toInt())
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        val title = TextView(this).apply {
            text = s.title.ifBlank { "Введите код" }; textSize = 20f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(px(24), 0, px(24), px(20))
        }
        val dots = LinearLayout(this).apply { gravity = Gravity.CENTER }
        val err = TextView(this).apply { textSize = 14f; setTextColor(0xFFFF453A.toInt()); gravity = Gravity.CENTER; setPadding(0, px(10), 0, px(10)); text = " " }
        val sb = StringBuilder()

        fun redraw() {
            dots.removeAllViews()
            for (i in code.indices) dots.addView(View(this).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    if (i < sb.length) setColor(Color.WHITE) else { setColor(0x00000000); setStroke(px(2), Color.WHITE) }
                }
                layoutParams = lp(px(14), px(14)).apply { setMargins(px(7), 0, px(7), 0) }
            })
        }

        fun press(d: String) {
            if (sb.length >= code.length) return
            sb.append(d); redraw()
            if (sb.length == code.length) {
                if (sb.toString() == code) {
                    root.postDelayed({ deliver(true, "") }, 150)
                } else {
                    err.text = "Неверный код. Попробуйте снова"
                    dots.animate().translationX(px(16).toFloat()).setDuration(60).withEndAction {
                        dots.animate().translationX(-px(16).toFloat()).setDuration(80).withEndAction {
                            dots.animate().translationX(0f).setDuration(60).start()
                        }.start()
                    }.start()
                    sb.setLength(0)
                    dots.postDelayed({ redraw() }, 250)
                }
            }
        }

        fun key(label: String, big: Boolean, fn: () -> Unit) = TextView(this).apply {
            text = label; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            textSize = if (big) 30f else 16f
            if (big) background = roundBg(0x33FFFFFF, px(40))
            layoutParams = lp(px(80), px(80)).apply { setMargins(px(10), px(6), px(10), px(6)) }
            setOnClickListener { fn() }
        }

        col.addView(title); col.addView(dots); col.addView(err)
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
        for (r in rows) col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            for (d in r) addView(key(d, true) { press(d) })
        })
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            addView(key("Отмена", false) { deliver(false, "") })
            addView(key("0", true) { press("0") })
            addView(key("⌫", false) { if (sb.isNotEmpty()) { sb.setLength(sb.length - 1); redraw() } })
        })
        redraw()
        root.addView(col, FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER))
    }

    // ---------- ввод текста ----------
    private fun inputUi(s: Step) {
        root.setBackgroundColor(0x99000000.toInt())
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(22), px(20), px(14))
            background = roundBg(0xFF2C2C2E.toInt(), px(22))
        }
        card.addView(TextView(this).apply {
            text = s.title; textSize = 19f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, px(14))
        })
        val et = EditText(this).apply {
            hint = s.hint.ifBlank { "Введите текст" }; setHintTextColor(0x99FFFFFF.toInt()); setTextColor(Color.WHITE)
            textSize = 17f; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setPadding(px(14), px(12), px(14), px(12)); background = roundBg(0x33FFFFFF, px(12))
        }
        card.addView(et, lp(MATCH, WRAP))
        card.addView(TextView(this).apply {
            text = s.btn.ifBlank { "Отправить" }; textSize = 17f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0, px(13), 0, px(13))
            background = roundBg(0xFF0A84FF.toInt(), px(14))
            setOnClickListener { deliver(true, et.text.toString().trim()) }
        }, lp(MATCH, WRAP).apply { topMargin = px(14) })
        card.addView(TextView(this).apply {
            text = "Отмена"; textSize = 15f; setTextColor(0xFF8E8E93.toInt()); gravity = Gravity.CENTER
            setPadding(0, px(12), 0, px(4)); setOnClickListener { deliver(false, "") }
        }, lp(MATCH, WRAP))
        root.addView(card, FrameLayout.LayoutParams(resources.displayMetrics.widthPixels * 85 / 100, WRAP, Gravity.CENTER))
        et.requestFocus()
        et.postDelayed({
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
        }, 200)
    }
}

/** Сообщение-баннер сверху экрана в стиле iOS (поверх любых приложений). */
object Banner {
    private val h = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var wm: WindowManager? = null

    private fun hide() {
        val v = view ?: return
        try { wm?.removeView(v) } catch (e: Exception) {}
        view = null
    }

    fun show(c: Context, title: String, text: String, ms: Long) {
        h.post {
            hide()
            if (!Settings.canDrawOverlays(c)) { Toast.makeText(c, text, Toast.LENGTH_SHORT).show(); return@post }
            val w = c.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val card = LinearLayout(c).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(c.px(14), c.px(12), c.px(14), c.px(12))
                background = roundBg(0xF22C2C2E.toInt(), c.px(22))
            }
            card.addView(ImageView(c).apply { setImageResource(R.drawable.ic_launcher) }, lp(c.px(36), c.px(36)).apply { rightMargin = c.px(12) })
            val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(c).apply { this.text = title; textSize = 13f; setTextColor(0xFFAEAEB2.toInt()) })
            col.addView(TextView(c).apply { this.text = text; textSize = 17f; setTextColor(Color.WHITE); typeface = android.graphics.Typeface.DEFAULT_BOLD })
            card.addView(col, lp(0, WRAP, 1f))
            val sbId = c.resources.getIdentifier("status_bar_height", "dimen", "android")
            val top = (if (sbId > 0) c.resources.getDimensionPixelSize(sbId) else c.px(24)) + c.px(6)
            val lpw = WindowManager.LayoutParams(
                c.resources.displayMetrics.widthPixels - c.px(20), WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = top }
            try {
                w.addView(card, lpw)
                wm = w; view = card
                card.translationY = -c.px(140).toFloat()
                card.animate().translationY(0f).setDuration(220).start()
                h.postDelayed({
                    if (view === card) card.animate().translationY(-c.px(140).toFloat()).setDuration(180).withEndAction { if (view === card) hide() }.start()
                }, (ms - 200).coerceAtLeast(300L))
            } catch (e: Exception) {
                Toast.makeText(c, text, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
