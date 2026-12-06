package com.ios18.launcher

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/** Обои рабочего стола: по умолчанию как на iPhone (оранжевые с волнами) или своя картинка + размытая копия для «стекла». */
object Wall {
    @Volatile var blur: Bitmap? = null

    private fun file(c: Context) = File(c.filesDir, "home_wall.jpg")

    fun clear(c: Context) { try { file(c).delete() } catch (e: Exception) {} }

    /** Сохраняет картинку из галереи как обои рабочего стола. */
    fun saveFromUri(c: Context, u: android.net.Uri): Boolean {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > 2000 || bounds.outHeight / sample > 2000) sample *= 2
            val src = c.contentResolver.openInputStream(u)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return false
            FileOutputStream(file(c)).use { src.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            return true
        } catch (e: Exception) {
            return false
        }
    }

    /** Рисует обои на весь экран и готовит размытую копию. Возвращает картинку для фона. */
    fun build(c: Context): Bitmap {
        val dm = c.resources.displayMetrics
        val w = dm.widthPixels; val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        var drawn = false
        val f = file(c)
        if (f.exists()) try {
            val src = BitmapFactory.decodeFile(f.path)
            if (src != null) {
                val sc = max(w / src.width.toFloat(), h / src.height.toFloat())
                cv.translate((w - src.width * sc) / 2f, (h - src.height * sc) / 2f)
                cv.scale(sc, sc)
                cv.drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                drawn = true
            }
        } catch (e: Exception) {}
        if (!drawn) iosWallpaper(cv, w.toFloat(), h.toFloat())
        val small = Bitmap.createScaledBitmap(bmp, max(16, w / 18), max(16, h / 18), true)
        blur = boxBlur(small, 2)
        return bmp
    }

    private fun iosWallpaper(cv: Canvas, w: Float, h: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h * 0.8f,
            intArrayOf(0xFFFF9A2E.toInt(), 0xFFFF5A1F.toInt(), 0xFFE93A28.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = null
        fun wave(color: Int, y0: Float, a1: Float, a2: Float) {
            val path = Path().apply {
                moveTo(0f, h); lineTo(0f, y0)
                cubicTo(w * 0.3f, y0 - a1, w * 0.6f, y0 + a2, w, y0 - a1 / 2f)
                lineTo(w, h); close()
            }
            p.color = color
            cv.drawPath(path, p)
        }
        wave(0xD9E0408C.toInt(), h * 0.68f, h * 0.12f, h * 0.10f)
        wave(0xE68E24AA.toInt(), h * 0.78f, h * 0.10f, h * 0.13f)
        wave(0xF0B0176B.toInt(), h * 0.88f, h * 0.09f, h * 0.08f)
    }

    private fun boxBlur(b: Bitmap, r: Int): Bitmap {
        val w = b.width; val h = b.height
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        fun pass(src: IntArray, dst: IntArray, horizontal: Boolean) {
            for (y in 0 until h) for (x in 0 until w) {
                var a = 0; var rr = 0; var g = 0; var bb = 0; val n = 2 * r + 1
                for (k in -r..r) {
                    val xx = if (horizontal) (x + k).coerceIn(0, w - 1) else x
                    val yy = if (horizontal) y else (y + k).coerceIn(0, h - 1)
                    val q = src[yy * w + xx]
                    a += q ushr 24; rr += (q shr 16) and 255; g += (q shr 8) and 255; bb += q and 255
                }
                dst[y * w + x] = ((a / n) shl 24) or ((rr / n) shl 16) or ((g / n) shl 8) or (bb / n)
            }
        }
        repeat(3) { pass(px, tmp, true); pass(tmp, px, false) }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}

/** Матовое стекло как в iOS: размытые обои под панелью + лёгкий белый или тёмный оттенок + тонкая рамка. */
class GlassDrawable(private val host: View, private val radius: Float, private val tint: Int) : Drawable() {
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0x44FFFFFF; strokeWidth = host.resources.displayMetrics.density
    }
    private val path = Path()
    private val loc = IntArray(2)

    override fun draw(canvas: Canvas) {
        val b = bounds
        path.reset()
        path.addRoundRect(RectF(b), radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(path)
        val blur = Wall.blur
        if (blur != null && host.isAttachedToWindow) {
            host.getLocationOnScreen(loc)
            val dm = host.resources.displayMetrics
            canvas.drawBitmap(blur, null,
                RectF(-loc[0].toFloat(), -loc[1].toFloat(), -loc[0].toFloat() + dm.widthPixels, -loc[1].toFloat() + dm.heightPixels), bmpPaint)
        }
        canvas.drawPath(path, tintPaint)
        canvas.restore()
        canvas.drawPath(path, border)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Размытие того, что за окном (Android 12+). На старых версиях просто затемнение. */
fun blurBehind(w: Window) {
    if (Build.VERSION.SDK_INT >= 31) {
        w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        val a = w.attributes; a.blurBehindRadius = 30; w.attributes = a
    }
}
