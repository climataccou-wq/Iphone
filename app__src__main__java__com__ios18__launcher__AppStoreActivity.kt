package com.ios18.launcher

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import java.text.SimpleDateFormat
import java.util.*

/** App Store в стиле iOS. Каталог — подборка популярных приложений; «Получить» открывает страницу в магазине (Google Play). */
class AppStoreActivity : Activity() {
    private class E(val name: String, val pkg: String, val sub: String, val color: Long, val game: Boolean = false)

    private val all = listOf(
        E("Telegram", "org.telegram.messenger", "Мессенджер", 0xFF2AABEE),
        E("WhatsApp", "com.whatsapp", "Звонки и сообщения", 0xFF25D366),
        E("Instagram", "com.instagram.android", "Фото и видео", 0xFFE1306C),
        E("YouTube", "com.google.android.youtube", "Видео для всех", 0xFFFF0000),
        E("Spotify", "com.spotify.music", "Музыка и подкасты", 0xFF1DB954),
        E("ВКонтакте", "com.vkontakte.android", "Общение и музыка", 0xFF0077FF),
        E("TikTok", "com.zhiliaoapp.musically", "Короткие видео", 0xFF111111),
        E("Яндекс Карты", "ru.yandex.yandexmaps", "Карты и навигация", 0xFFFC3F1D),
        E("Google Карты", "com.google.android.apps.maps", "Навигация", 0xFF34A853),
        E("Chrome", "com.android.chrome", "Браузер", 0xFF4285F4),
        E("Gmail", "com.google.android.gm", "Почта", 0xFFEA4335),
        E("Google Фото", "com.google.android.apps.photos", "Фото и видео", 0xFFFBBC04),
        E("Netflix", "com.netflix.mediaclient", "Фильмы и сериалы", 0xFFE50914),
        E("Discord", "com.discord", "Чаты и голос", 0xFF5865F2),
        E("Viber", "com.viber.voip", "Звонки и чаты", 0xFF7360F2),
        E("Яндекс Музыка", "ru.yandex.music", "Музыка", 0xFFFFCC00),
        E("Duolingo", "com.duolingo", "Изучение языков", 0xFF58CC02),
        E("Zoom", "us.zoom.videomeetings", "Видеовстречи", 0xFF2D8CFF),
        E("Minecraft", "com.mojang.minecraftpe", "Строй и выживай", 0xFF62A03F, true),
        E("Roblox", "com.roblox.client", "Миллионы миров", 0xFFE2231A, true),
        E("Genshin Impact", "com.miHoYo.GenshinImpact", "Приключенческая RPG", 0xFF6C8CD5, true),
        E("Brawl Stars", "com.supercell.brawlstars", "Бои 3 на 3", 0xFFFFB400, true),
        E("Clash Royale", "com.supercell.clashroyale", "Карточные дуэли", 0xFF1E88E5, true),
        E("PUBG MOBILE", "com.tencent.ig", "Королевская битва", 0xFFF2A900, true),
        E("Among Us", "com.innersloth.spacemafia", "Найди предателя", 0xFFC51111, true),
        E("Subway Surfers", "com.kiloo.subwaysurf", "Бесконечный бег", 0xFF2AB3E5, true),
        E("Standoff 2", "com.axlebolt.standoff2", "Экшен-шутер", 0xFF444444, true),
        E("Candy Crush Saga", "com.king.candycrushsaga", "Три в ряд", 0xFFFF6FA5, true)
    )
    private lateinit var body: LinearLayout
    private lateinit var tabs: LinearLayout
    private val blue = 0xFF0A84FF.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK) }
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(16), px(8), px(16), px(24)) }
        content.addView(ScrollView(this).apply { addView(body); layoutParams = lp(MATCH, 0, 1f) })
        tabs = LinearLayout(this).apply { setBackgroundColor(0xFF1C1C1E.toInt()); setPadding(0, px(6), 0, px(6)) }
        content.addView(tabs)
        edgeToEdge(content, content)
        setContentView(content)
        show(0)
    }

    private fun show(t: Int) {
        tabs.removeAllViews()
        listOf("🌅" to "Сегодня", "🎮" to "Игры", "🧩" to "Приложения", "🔍" to "Поиск").forEachIndexed { i, (e, n) ->
            tabs.addView(TextView(this).apply {
                text = "$e\n$n"; textSize = 11f; gravity = Gravity.CENTER
                setTextColor(if (i == t) blue else 0xFF8E8E93.toInt()); layoutParams = lp(0, WRAP, 1f)
                setOnClickListener { show(i) }
            })
        }
        body.removeAllViews()
        when (t) {
            0 -> today()
            1 -> { title("Игры"); all.filter { it.game }.forEach { body.addView(row(it)) } }
            2 -> { title("Приложения"); all.filter { !it.game }.forEach { body.addView(row(it)) } }
            else -> search()
        }
    }

    private fun title(s: String, small: String? = null) {
        small?.let { body.addView(TextView(this).apply { text = it; textSize = 13f; setTextColor(0xFF8E8E93.toInt()); typeface = Typeface.DEFAULT_BOLD }) }
        body.addView(TextView(this).apply { text = s; textSize = 34f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, px(12)) })
    }

    private fun today() {
        title("Сегодня", SimpleDateFormat("EEEE, d MMMM", Locale("ru")).format(Date()).uppercase())
        val f = all[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % all.size]
        val c = f.color.toInt()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.BOTTOM; setPadding(px(20), px(20), px(20), px(20))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c, darken(c))).apply { cornerRadius = px(22).toFloat() }
            layoutParams = lp(MATCH, px(300)).apply { bottomMargin = px(20) }
            setOnClickListener { open(f.pkg) }
        }
        card.addView(TextView(this).apply { text = if (f.game) "ИГРА ДНЯ" else "ПРИЛОЖЕНИЕ ДНЯ"; textSize = 13f; setTextColor(0xCCFFFFFF.toInt()); typeface = Typeface.DEFAULT_BOLD })
        card.addView(TextView(this).apply { text = f.name; textSize = 30f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD })
        card.addView(TextView(this).apply { text = f.sub; textSize = 15f; setTextColor(0xDDFFFFFF.toInt()) })
        body.addView(card)
        body.addView(TextView(this).apply { text = "Выбор редакции"; textSize = 22f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, px(8)) })
        all.shuffled(Random(Calendar.getInstance().get(Calendar.DAY_OF_YEAR).toLong())).take(8).forEach { body.addView(row(it)) }
    }

    private fun search() {
        title("Поиск")
        val et = EditText(this).apply {
            hint = "🔍  Игры, приложения и другое"; setHintTextColor(0xFF8E8E93.toInt()); setTextColor(Color.WHITE)
            isSingleLine = true; textSize = 16f; setPadding(px(14), px(10), px(14), px(10)); background = roundBg(0xFF1C1C1E.toInt(), px(12))
        }
        val res = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, px(12), 0, 0) }
        et.doAfterTextChanged { s ->
            val q = s?.toString()?.trim() ?: ""
            res.removeAllViews()
            if (q.isEmpty()) return@doAfterTextChanged
            all.filter { it.name.contains(q, true) || it.sub.contains(q, true) }.forEach { res.addView(row(it)) }
            res.addView(TextView(this).apply {
                text = "Искать «$q» в магазине приложений ›"; textSize = 16f; setTextColor(blue); setPadding(0, px(16), 0, px(16))
                setOnClickListener {
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${Uri.encode(q)}&c=apps"))) }
                    catch (e: Exception) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=${Uri.encode(q)}&c=apps"))) }
                }
            })
        }
        body.addView(et); body.addView(res)
    }

    private fun row(e: E): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(0, px(8), 0, px(8))
        addView(TextView(context).apply {
            text = e.name.take(1); textSize = 26f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            background = roundBg(e.color.toInt(), px(14)); layoutParams = lp(px(60), px(60)).apply { rightMargin = px(14) }
        })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; layoutParams = lp(0, WRAP, 1f)
            addView(TextView(context).apply { text = e.name; textSize = 17f; setTextColor(Color.WHITE); maxLines = 1 })
            addView(TextView(context).apply { text = e.sub; textSize = 13f; setTextColor(0xFF8E8E93.toInt()); maxLines = 1 })
        })
        addView(TextView(context).apply {
            text = "Получить"; textSize = 15f; setTextColor(blue); typeface = Typeface.DEFAULT_BOLD
            setPadding(px(18), px(7), px(18), px(7)); background = roundBg(0xFF2C2C2E.toInt(), px(20))
            setOnClickListener { open(e.pkg) }
        })
        setOnClickListener { open(e.pkg) }
        // долгое нажатие — открыть в Galaxy Store (Samsung)
        setOnLongClickListener {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("samsungapps://ProductDetail/${e.pkg}"))) }
            catch (x: Exception) { open(e.pkg) }
            true
        }
    }

    private fun darken(c: Int) = Color.rgb((Color.red(c) * 0.55f).toInt(), (Color.green(c) * 0.55f).toInt(), (Color.blue(c) * 0.55f).toInt())

    private fun open(pkg: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))) }
        catch (e: Exception) {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))) } catch (_: Exception) {}
        }
    }
}
