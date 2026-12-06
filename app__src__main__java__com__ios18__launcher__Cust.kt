package com.ios18.launcher

import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.core.graphics.ColorUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.min

/** Личные настройки рабочего стола: порядок иконок, свои названия и свои иконки. */
object Cust {
    private fun p(c: Context) = c.getSharedPreferences("home_cust", Context.MODE_PRIVATE)

    fun order(c: Context): List<String> = try {
        val a = JSONArray(p(c).getString("order", "[]"))
        (0 until a.length()).map { a.getString(it) }
    } catch (e: Exception) { emptyList() }

    fun saveOrder(c: Context, ids: List<String>) {
        val a = JSONArray(); ids.forEach { a.put(it) }
        p(c).edit().putString("order", a.toString()).apply()
    }

    private fun map(c: Context, key: String): JSONObject = try { JSONObject(p(c).getString(key, "{}")) } catch (e: Exception) { JSONObject() }

    fun name(c: Context, id: String): String? = map(c, "names").optString(id, "").ifBlank { null }

    fun setName(c: Context, id: String, n: String?) {
        val m = map(c, "names")
        if (n.isNullOrBlank()) m.remove(id) else m.put(id, n)
        p(c).edit().putString("names", m.toString()).apply()
    }

    fun iconPath(c: Context, id: String): String? = map(c, "icons").optString(id, "").ifBlank { null }

    fun icon(c: Context, id: String): Drawable? {
        val path = iconPath(c, id) ?: return null
        val bmp = BitmapFactory.decodeFile(path) ?: return null
        return BitmapDrawable(c.resources, bmp)
    }

    fun resetIcon(c: Context, id: String) {
        iconPath(c, id)?.let { try { File(it).delete() } catch (e: Exception) {} }
        val m = map(c, "icons"); m.remove(id)
        p(c).edit().putString("icons", m.toString()).apply()
    }

    /** Угол поворота иконки в градусах (0..359). */
    fun rot(c: Context, id: String): Float = map(c, "rot").optDouble(id, 0.0).toFloat()

    fun setRot(c: Context, id: String, deg: Float) {
        val m = map(c, "rot")
        val d = ((deg % 360f) + 360f) % 360f
        if (d == 0f) m.remove(id) else m.put(id, d.toDouble())
        p(c).edit().putString("rot", m.toString()).apply()
    }

    fun isCustomized(c: Context, id: String) = name(c, id) != null || iconPath(c, id) != null || rot(c, id) != 0f

    fun reset(c: Context, id: String) { setName(c, id, null); resetIcon(c, id); setRot(c, id, 0f) }

    /** Берёт картинку из галереи, обрезает до квадрата 256x256 и запоминает как иконку. */
    fun saveIcon(c: Context, id: String, u: Uri): Boolean {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2
            val src = c.contentResolver.openInputStream(u)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return false
            val side = min(src.width, src.height)
            val sq = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            val out = Bitmap.createScaledBitmap(sq, 256, 256, true)
            val dir = File(c.filesDir, "icons").apply { mkdirs() }
            val f = File(dir, "i${abs(id.hashCode())}_${System.currentTimeMillis()}.png")
            FileOutputStream(f).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
            resetIcon(c, id)
            val m = map(c, "icons"); m.put(id, f.absolutePath)
            p(c).edit().putString("icons", m.toString()).apply()
            return true
        } catch (e: Exception) {
            return false
        }
    }

    /** Иконка из эмодзи на цветном фоне - для своих приложений. */
    fun emojiIcon(c: Context, emoji: String, color: Int): Drawable {
        val s = 192
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, s.toFloat(), ColorUtils.blendARGB(color, Color.WHITE, 0.3f), color, Shader.TileMode.CLAMP)
        }
        cv.drawRect(0f, 0f, s.toFloat(), s.toFloat(), bg)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 110f; textAlign = Paint.Align.CENTER }
        cv.drawText(emoji.ifBlank { "🚀" }, s / 2f, s / 2f - (tp.descent() + tp.ascent()) / 2f, tp)
        return BitmapDrawable(c.resources, b)
    }

    val COLORS = listOf(
        "Синий" to 0xFF0A84FF.toInt(), "Зелёный" to 0xFF30D158.toInt(), "Красный" to 0xFFFF453A.toInt(),
        "Оранжевый" to 0xFFFF9F0A.toInt(), "Фиолетовый" to 0xFFBF5AF2.toInt(), "Розовый" to 0xFFFF375F.toInt(),
        "Серый" to 0xFF636366.toInt(), "Чёрный" to 0xFF1C1C1E.toInt()
    )
}
