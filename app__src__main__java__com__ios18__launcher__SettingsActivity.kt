package com.ios18.launcher

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.NotificationManager
import android.app.WallpaperManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.telephony.TelephonyManager
import android.text.InputType
import android.text.format.DateFormat
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.*
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.widget.doAfterTextChanged
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * «Настройки» iOS 18 внутри лаунчера. Все разделы открываются внутри приложения, системные настройки не показываются.
 * Настоящие функции: яркость, громкость, фонарик, «Не беспокоить», автоповорот, автоблокировка, размер текста,
 * обои, сведения об устройстве, хранилище, аккумулятор, сеть, приложения. Остальное - копия интерфейса iOS,
 * выбор сохраняется в лаунчере.
 */
class SettingsActivity : Activity() {
    // ---------- модель ----------
    private open class It
    private class Prof : It()
    private class Nav(val e: String, val c: Long, val t: String, val page: String, val v: () -> String = { "" }) : It()
    private class Sw(
        val e: String, val c: Long, val t: String, val key: String, val def: Boolean = false,
        val get: (() -> Boolean)? = null, val set: ((Boolean) -> Unit)? = null
    ) : It()
    private class Sl(
        val e: String, val c: Long, val t: String, val min: Int, val max: () -> Int,
        val get: () -> Int, val set: (Int) -> Unit, val label: (Int) -> String = { v -> v.toString() }
    ) : It()
    private class Pk(
        val e: String, val c: Long, val t: String, val key: String, val opts: List<String>, val def: Int = 0,
        val get: (() -> Int)? = null, val set: ((Int) -> Unit)? = null
    ) : It()
    private class Inf(val t: String, val v: () -> String) : It()
    private class Act(val e: String, val c: Long, val t: String, val red: Boolean = false, val fn: () -> Unit) : It()
    private class Bar(val frac: () -> Float, val color: Long) : It()
    private class Grp(val header: String?, val items: List<It>, val footer: String? = null)
    private class Pg(val title: String, val groups: List<Grp>)
    private class AR(val id: String, val t: String, val e: String, val c: Long, val grp: Int, val sw: List<String>)

    // ---------- цвета ----------
    private val gray = 0xFF8E8E93
    private val blue = 0xFF0A84FF
    private val green = 0xFF30D158
    private val red = 0xFFFF453A
    private val indigo = 0xFF5E5CE6
    private val orange = 0xFFFF9F0A
    private val pink = 0xFFFF375F
    private val teal = 0xFF32ADE6
    private val yellow = 0xFFFFD60A
    private val purple = 0xFFBF5AF2

    private var dark = true
    private val bg get() = if (dark) Color.BLACK else 0xFFF2F2F7.toInt()
    private val card get() = if (dark) 0xFF1C1C1E.toInt() else Color.WHITE
    private val fg get() = if (dark) Color.WHITE else Color.BLACK
    private val sep get() = if (dark) 0xFF38383A.toInt() else 0xFFC6C6C8.toInt()

    // ---------- состояние ----------
    private val sp by lazy { getSharedPreferences("ios_settings", MODE_PRIVATE) }
    private val am by lazy { getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    private val stack = ArrayList<String>()
    private lateinit var root: FrameLayout
    private lateinit var sv: ScrollView
    private lateinit var col: LinearLayout
    private var askedWrite = false
    private var pendingScn = ""
    private var pendingIconTarget = ""
    private val timeouts = listOf(15000, 30000, 60000, 120000, 300000, 600000)

    private fun gb(k: String, d: Boolean) = sp.getBoolean(k, d)
    private fun gi(k: String, d: Int) = sp.getInt(k, d)
    private fun gs(k: String, d: String) = sp.getString(k, d) ?: d
    private fun toast(m: String) { Toast.makeText(this, m, Toast.LENGTH_LONG).show() }
    private fun safe(f: () -> Unit) { try { f() } catch (e: Exception) { toast("Недоступно на этом устройстве") } }
    private fun sysInt(n: String, d: Int) = try { Settings.System.getInt(contentResolver, n, d) } catch (e: Exception) { d }
    private fun fmt(b: Long): String = if (b >= 1e9) "%.1f ГБ".format(b / 1e9) else "%.0f МБ".format(b / 1e6)

    // ---------- таблица простых разделов (копия интерфейса iOS) ----------
    private val ars = listOf(
        AR("appstore", "App Store", "🅰️", blue, 0, listOf("Автозагрузки приложений", "Обновления приложений", "Автовоспроизведение видео", "Оценки и отзывы")),
        AR("wallet", "Wallet и Apple Pay", "💳", gray, 0, listOf("Двойное нажатие боковой кнопки", "Пропуска и билеты", "Сохранять платёжные карты")),
        AR("passwords", "Пароли", "🔑", gray, 1, listOf("Автозаполнение паролей", "Определять утёкшие пароли", "Коды подтверждения")),
        AR("mail", "Почта", "✉️", blue, 1, listOf("Загружать картинки", "Организовать по темам", "Сворачивать прочитанное", "Спрашивать перед удалением", "Защита конфиденциальности")),
        AR("contacts", "Контакты", "👤", gray, 1, listOf("Показывать недавние", "Короткие имена", "Сначала фамилия")),
        AR("calendar", "Календарь", "🗓", red, 1, listOf("Номера недель", "Показывать приглашения", "Предупреждения о времени в пути")),
        AR("notes", "Заметки", "📝", yellow, 1, listOf("Сортировать по дате изменения", "Новые заметки с заголовка", "Проверка орфографии")),
        AR("remind", "Напоминания", "☑️", blue, 1, listOf("Показывать выполненные", "Умные предложения")),
        AR("voice", "Диктофон", "🎙", gray, 1, listOf("Высокое качество записи", "Удалять навсегда")),
        AR("phone", "Телефон", "📞", green, 1, listOf("Определение спама", "Переадресация", "Блокировка вызовов", "Показывать мой номер")),
        AR("msgs", "Сообщения", "💬", green, 1, listOf("Отчёт о прочтении", "Показывать тему", "Фильтр неизвестных отправителей")),
        AR("facetime", "FaceTime", "📹", green, 1, listOf("Live Photos", "Эффекты", "Центрирование кадра")),
        AR("safari", "Safari", "🧭", blue, 1, listOf("Блокировать всплывающие окна", "Запрет перекрёстного отслеживания", "Предупреждение о мошенничестве", "Частный режим")),
        AR("stocks", "Акции", "📈", gray, 1, listOf("Показывать валюты", "Бегущая строка")),
        AR("weather", "Погода", "⛅", teal, 1, listOf("Уведомления о дожде", "Температура в °C")),
        AR("translate", "Перевод", "🌐", blue, 1, listOf("Перевод на устройстве", "Автоопределение языка")),
        AR("maps", "Карты", "🗺", green, 1, listOf("Избегать платных дорог", "Избегать трасс", "Показывать пробки")),
        AR("compass", "Компас", "🧭", gray, 1, listOf("Истинный север", "Показывать уровень")),
        AR("measure", "Рулетка", "📏", gray, 1, listOf("Метрические единицы")),
        AR("shortcuts", "Быстрые команды", "⚡", indigo, 1, listOf("Синхронизация", "Разрешать ненадёжные команды")),
        AR("health", "Здоровье", "❤️", pink, 1, listOf("Данные о шагах", "Данные о сне", "Напоминания")),
        AR("fitness", "Фитнес", "🏃", green, 1, listOf("Напоминания о кольцах", "Звук прогресса")),
        AR("music", "Музыка", "🎵", pink, 1, listOf("Эквалайзер", "Нормализация громкости", "Показывать текст песни")),
        AR("tv", "TV", "📺", gray, 1, listOf("Автовоспроизведение", "Загрузка в высоком качестве")),
        AR("photos", "Фото", "🌸", orange, 1, listOf("Фото iCloud", "Воспоминания", "Показывать избранное")),
        AR("camera", "Камера", "📷", gray, 1, listOf("Сетка", "Зеркальная фронтальная камера", "Сканирование QR-кодов", "Сохранять настройки")),
        AR("books", "Книги", "📚", orange, 1, listOf("Синхронизация закладок", "Переворот по нажатию")),
        AR("podcasts", "Подкасты", "🎧", purple, 1, listOf("Автозагрузка", "Только по Wi-Fi")),
        AR("gamecenter", "Game Center", "🎮", gray, 1, listOf("Видимость профиля", "Друзья")),
        AR("idsec", "Пароль и безопасность", "🔐", gray, 3, listOf("Двухфакторная аутентификация", "Вход с Apple")),
        AR("idpay", "Оплата и доставка", "💳", gray, 3, listOf("Способ оплаты по умолчанию", "Адрес доставки")),
        AR("idsub", "Подписки", "🔄", gray, 3, listOf("Напоминания о продлении", "Семейные подписки")),
        AR("icloud", "iCloud", "☁️", teal, 3, listOf("Фото", "iCloud Drive", "Контакты", "Календари", "Заметки", "Связка ключей", "Резервная копия")),
        AR("idmedia", "Медиаматериалы и покупки", "🛍", blue, 3, listOf("Совместное использование покупок", "Автоматические загрузки")),
        AR("find", "Локатор", "📍", green, 3, listOf("Найти iPhone", "Сеть Локатора", "Отправлять последнюю геопозицию")),
        AR("family", "Семейный доступ", "👪", blue, 3, listOf("Делиться подписками", "Делиться геопозицией")),
        AR("airdrop", "AirDrop", "📡", blue, 4, listOf("Только контакты", "Принимать от всех 10 минут")),
        AR("airplay", "AirPlay и Continuity", "📺", blue, 4, listOf("Handoff", "Автоматически передавать звук")),
        AR("pip", "Картинка в картинке", "🖼", blue, 4, listOf("Автозапуск PiP")),
        AR("carplay", "CarPlay", "🚗", green, 4, listOf("Показывать значки", "Обои CarPlay")),
        AR("bgrefresh", "Обновление контента", "🔄", gray, 4, listOf("Обновлять в фоне", "Только по Wi-Fi"))
    )

    private val ids = listOf(
        "wifi", "bt", "cell", "hotspot", "vpn", "notif", "sounds", "focus", "screentime", "general", "about", "update", "storage",
        "datetime", "keyboard", "language", "vpnmgmt", "legal", "reset", "cc", "action", "display", "home", "access", "wall",
        "standby", "siri", "faceid", "sos", "expo", "battery", "privacy", "apps", "appleid", "voice"
    ) + ars.map { it.id }

    // ---------- жизненный цикл ----------
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this)
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(16), px(8), px(16), px(32)) }
        sv = ScrollView(this).apply { addView(col) }
        root.addView(sv)
        edgeToEdge(root, root)
        setContentView(root)
        stack.add("main")
        intent.getStringExtra("page")?.let { if (it.startsWith("ca:")) { stack.add("capps"); stack.add(it) } }
        render()
    }

    override fun onResume() { super.onResume(); askedWrite = false; render() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { back() }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        val u = data?.data
        if (rc == 1 && res == RESULT_OK && u != null) {
            try {
                val f = intArrayOf(1, 2, 3)[gi("wallwhere", 2)]
                contentResolver.openInputStream(u)?.use { WallpaperManager.getInstance(this).setStream(it, null, true, f) }
                toast("Обои установлены")
            } catch (e: Exception) { toast("Не удалось установить обои") }
        }
        if (rc == 11 && res == RESULT_OK && u != null) {
            try { contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) {}
            addStepTo(pendingScn, Step("music", name = fileName(u), uri = u.toString()))
        }
        if (rc == 13 && res == RESULT_OK && u != null && pendingIconTarget.isNotEmpty()) {
            if (!Cust.saveIcon(this, pendingIconTarget, u)) toast("Не удалось загрузить картинку")
        }
        if (rc == 12 && res == RESULT_OK) {
            val gj = data?.getStringExtra("g")
            if (gj != null) try { addStepTo(pendingScn, Scenarios.gesture(gj)) } catch (e: Exception) { toast("Не удалось сохранить касание") }
        }
        render()
    }

    override fun onRequestPermissionsResult(rc: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(rc, perms, results)
        if (rc == 3 && results.isNotEmpty() && results[0] == PackageManager.PERMISSION_GRANTED) btEnable(true)
        if (rc == 4) {
            if (results.isNotEmpty() && results[0] == PackageManager.PERMISSION_GRANTED) voiceToggle(true)
            else { sp.edit().putBoolean("voicelisten", false).apply(); toast("Без доступа к микрофону команды не работают") }
        }
        render()
    }

    private fun go(p: String) { stack.add(p); render(); sv.scrollTo(0, 0) }
    private fun back() {
        if (stack.size > 1) { stack.removeAt(stack.size - 1); render(); sv.scrollTo(0, 0) } else finish()
    }

    // ---------- отрисовка ----------
    private fun render() {
        dark = gb("dark", true)
        root.setBackgroundColor(bg)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !dark
        val id = stack[stack.size - 1]
        val pg = page(id)
        col.removeAllViews()
        if (stack.size > 1) {
            val prev = page(stack[stack.size - 2]).title
            col.addView(tx("‹ $prev", 17f, blue.toInt()).apply {
                setPadding(px(4), px(8), px(8), px(8)); setOnClickListener { back() }
            })
        }
        col.addView(tx(pg.title, if (stack.size > 1) 30f else 34f, fg, true).apply { setPadding(px(4), px(8), 0, px(8)) })
        if (id == "main") {
            val mainBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val resBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val search = EditText(this).apply {
                hint = "🔍  Поиск"; setHintTextColor(gray.toInt()); setTextColor(fg); isSingleLine = true
                textSize = 16f; setPadding(px(14), px(10), px(14), px(10)); background = roundBg(card, px(12))
            }
            search.doAfterTextChanged { s ->
                val q = s?.toString()?.trim() ?: ""
                resBox.removeAllViews()
                mainBox.visibility = if (q.isEmpty()) View.VISIBLE else View.GONE
                if (q.isNotEmpty()) {
                    val hits = ids.flatMap { pid -> page(pid).groups.flatMap { g -> g.items } }
                        .filter { x -> val t = titleOf(x); t.isNotEmpty() && t.contains(q, true) }
                    if (hits.isEmpty()) resBox.addView(tx("Ничего не найдено", 16f, gray.toInt()).apply { setPadding(px(8), px(20), 0, 0) })
                    else resBox.addView(group(Grp(null, hits)))
                }
            }
            col.addView(search)
            col.addView(resBox)
            col.addView(mainBox)
            pg.groups.forEach { mainBox.addView(group(it)) }
        } else {
            pg.groups.forEach { col.addView(group(it)) }
        }
    }

    private fun tx(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold || gb("bold", false)) typeface = Typeface.DEFAULT_BOLD
    }

    private fun row(h: Int = 52): LinearLayout = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; minimumHeight = px(h); setPadding(px(14), px(4), px(12), px(4))
    }

    private fun icon(e: String, c: Long): View = TextView(this).apply {
        text = e; textSize = 16f; gravity = Gravity.CENTER; background = roundBg(c.toInt(), px(7))
        layoutParams = lp(px(30), px(30)).apply { rightMargin = px(14) }
    }

    private fun chev(): View = tx("›", 24f, 0xFF636366.toInt())

    private fun titleOf(x: It): String = when (x) {
        is Nav -> x.t; is Sw -> x.t; is Sl -> x.t; is Pk -> x.t; is Inf -> x.t; is Act -> x.t; is Prof -> "Apple ID"; else -> ""
    }

    private fun emojiOf(x: It): String = when (x) {
        is Nav -> x.e; is Sw -> x.e; is Sl -> x.e; is Pk -> x.e; is Act -> x.e; is Prof -> "x"; else -> ""
    }

    private fun group(g: Grp): View {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutParams = lp(MATCH, WRAP).apply { topMargin = px(20) }
        }
        if (g.header != null) wrap.addView(tx(g.header.uppercase(), 13f, gray.toInt()).apply { setPadding(px(16), 0, px(8), px(6)) })
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundBg(card, px(12)) }
        g.items.forEachIndexed { i, x ->
            if (i > 0) {
                val left = if (emojiOf(x).isNotEmpty()) 58 else 14
                box.addView(View(this).apply { setBackgroundColor(sep); layoutParams = lp(MATCH, 1).apply { leftMargin = px(left) } })
            }
            box.addView(itemView(x))
        }
        wrap.addView(box)
        if (g.footer != null) wrap.addView(tx(g.footer, 13f, gray.toInt()).apply { setPadding(px(16), px(6), px(8), 0) })
        return wrap
    }

    private fun sw(on: Boolean, cb: (Boolean) -> Unit) = Switch(this).apply {
        isChecked = on
        trackTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(green.toInt(), 0xFF555559.toInt())
        )
        thumbTintList = ColorStateList.valueOf(Color.WHITE)
        setOnCheckedChangeListener { v, b ->
            if (gb("haptics", true)) v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            cb(b)
        }
    }

    private fun itemView(x: It): View = when (x) {
        is Prof -> {
            val r = row(80)
            val name = gs("name", Build.MODEL)
            r.addView(tx(name.take(1).uppercase(), 24f, Color.WHITE).apply {
                gravity = Gravity.CENTER; background = roundBg(gray.toInt(), px(30))
                layoutParams = lp(px(60), px(60)).apply { rightMargin = px(14) }
            })
            val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = lp(0, WRAP, 1f) }
            c.addView(tx(name, 20f, fg))
            c.addView(tx("Apple ID, iCloud, медиаматериалы и покупки", 13f, gray.toInt()))
            r.addView(c); r.addView(chev())
            r.setOnClickListener { go("appleid") }
            r
        }
        is Nav -> {
            val r = row()
            if (x.e.isNotEmpty()) r.addView(icon(x.e, x.c))
            r.addView(tx(x.t, 17f, fg).apply { layoutParams = lp(0, WRAP, 1f) })
            val v = x.v()
            if (v.isNotEmpty()) r.addView(tx(v, 16f, gray.toInt()).apply { setPadding(px(8), 0, px(6), 0) })
            r.addView(chev())
            r.setOnClickListener { go(x.page) }
            r
        }
        is Sw -> {
            val r = row()
            if (x.e.isNotEmpty()) r.addView(icon(x.e, x.c))
            r.addView(tx(x.t, 17f, fg).apply { layoutParams = lp(0, WRAP, 1f) })
            val on = x.get?.invoke() ?: gb(x.key, x.def)
            r.addView(sw(on) { b ->
                sp.edit().putBoolean(x.key, b).apply()
                x.set?.invoke(b)
            })
            r
        }
        is Sl -> {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(14), px(8), px(14), px(8)) }
            val top = row(40); top.setPadding(0, 0, 0, 0)
            if (x.e.isNotEmpty()) top.addView(icon(x.e, x.c))
            top.addView(tx(x.t, 17f, fg).apply { layoutParams = lp(0, WRAP, 1f) })
            val lab = tx(x.label(x.get()), 16f, gray.toInt())
            top.addView(lab)
            val sb = SeekBar(this)
            sb.max = (x.max() - x.min).coerceAtLeast(1)
            sb.progress = (x.get() - x.min).coerceIn(0, sb.max)
            sb.progressTintList = ColorStateList.valueOf(blue.toInt())
            sb.thumbTintList = ColorStateList.valueOf(Color.WHITE)
            sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) { x.set(p + x.min); lab.text = x.label(p + x.min) }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
            box.addView(top); box.addView(sb)
            box
        }
        is Pk -> {
            val cur = (x.get?.invoke() ?: gi(x.key, x.def)).coerceIn(0, x.opts.size - 1)
            val r = row()
            if (x.e.isNotEmpty()) r.addView(icon(x.e, x.c))
            r.addView(tx(x.t, 17f, fg).apply { layoutParams = lp(0, WRAP, 1f) })
            r.addView(tx(x.opts[cur], 16f, gray.toInt()).apply { setPadding(px(8), 0, px(6), 0) })
            r.addView(chev())
            r.setOnClickListener {
                val items = Array<CharSequence>(x.opts.size) { i -> x.opts[i] }
                AlertDialog.Builder(this).setTitle(x.t)
                    .setSingleChoiceItems(items, cur) { d, w ->
                        sp.edit().putInt(x.key, w).apply()
                        x.set?.invoke(w)
                        d.dismiss(); render()
                    }
                    .setNegativeButton("Отмена", null).show()
            }
            r
        }
        is Inf -> {
            val r = row(44)
            r.addView(tx(x.t, 17f, fg).apply { layoutParams = lp(0, WRAP, 1f) })
            r.addView(tx(x.v(), 16f, gray.toInt()).apply { gravity = Gravity.END; maxWidth = px(200) })
            r
        }
        is Act -> {
            val r = row()
            if (x.e.isNotEmpty()) r.addView(icon(x.e, x.c))
            r.addView(tx(x.t, 17f, if (x.red) red.toInt() else blue.toInt()).apply { layoutParams = lp(0, WRAP, 1f) })
            r.setOnClickListener { x.fn() }
            r
        }
        is Bar -> ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000; progress = (x.frac() * 1000).toInt()
            progressTintList = ColorStateList.valueOf(x.color.toInt())
            layoutParams = lp(MATCH, px(8)).apply { setMargins(px(14), px(12), px(14), px(12)) }
        }
        else -> View(this)
    }

    // ---------- настоящие функции ----------
    private fun wm() = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private fun wifiOn() = try { wm().isWifiEnabled } catch (e: Exception) { false }
    private fun btOn() = try { (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter?.isEnabled == true } catch (e: Exception) { false }
    private fun airOn() = try { Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 } catch (e: Exception) { false }
    private fun onOff(b: Boolean) = if (b) "Вкл." else "Выкл."

    private fun hasTransport(t: Int): Boolean = try {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(t) == true
    } catch (e: Exception) { false }

    @Suppress("DEPRECATION")
    private fun ssid(): String = try {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) "—"
        else (wm().connectionInfo.ssid ?: "—").trim('"')
    } catch (e: Exception) { "—" }

    @Suppress("DEPRECATION")
    private fun linkSpeed(): String = try { "${wm().connectionInfo.linkSpeed} Мбит/с" } catch (e: Exception) { "—" }

    /** Android не даёт приложениям переключать сеть сам - открывается маленькая системная панель поверх лаунчера. */
    private fun panelNet(wifiOnly: Boolean) {
        try {
            val a = if (wifiOnly && Build.VERSION.SDK_INT >= 30) Settings.Panel.ACTION_WIFI else Settings.Panel.ACTION_INTERNET_CONNECTIVITY
            startActivityForResult(Intent(a), 9)
        } catch (e: Exception) { toast("Панель недоступна"); render() }
    }

    private fun btEnable(on: Boolean) {
        if (!on) { toast("Выключить Bluetooth Android разрешает только из шторки"); render(); return }
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 3)
        } else safe { startActivityForResult(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), 3) }
    }

    private fun needWrite(): Boolean {
        if (Settings.System.canWrite(this)) return true
        toast("Один раз разреши лаунчеру менять системные настройки")
        safe { startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))) }
        return false
    }

    private fun canWriteOnce(): Boolean {
        if (Settings.System.canWrite(this)) return true
        if (!askedWrite) { askedWrite = true; needWrite() }
        return false
    }

    private fun setBrightness(v: Int) {
        window.attributes = window.attributes.also { it.screenBrightness = v / 255f }
        if (Settings.System.canWrite(this)) {
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, v)
        } else canWriteOnce()
    }

    private fun vol(e: String, c: Long, t: String, stream: Int) = Sl(
        e, c, t, 0, { am.getStreamMaxVolume(stream) }, { am.getStreamVolume(stream) },
        { v -> try { am.setStreamVolume(stream, v, 0) } catch (ex: Exception) { toast("Нужен доступ к «Не беспокоить»") } }
    )

    private fun torch(on: Boolean) {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            if (id == null) { toast("Нет вспышки"); sp.edit().putBoolean("torch", false).apply(); render(); return }
            cm.setTorchMode(id, on)
        } catch (e: Exception) { toast("Фонарик недоступен"); sp.edit().putBoolean("torch", false).apply(); render() }
    }

    private fun dndOn(): Boolean {
        val nm = getSystemService(NotificationManager::class.java)
        return nm.isNotificationPolicyAccessGranted && nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
    }

    private fun dndSet(on: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted) {
            toast("Один раз разреши лаунчеру доступ к «Не беспокоить»")
            safe { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
            return
        }
        nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
    }

    @Suppress("DEPRECATION")
    private fun buzz(ms: Long = 60) {
        safe { (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)) }
    }

    private fun ask(title: String, cur: String, ok: (String) -> Unit) {
        val et = EditText(this).apply { setText(cur); isSingleLine = true }
        AlertDialog.Builder(this).setTitle(title).setView(et)
            .setPositiveButton("OK") { _, _ -> ok(et.text.toString().trim()); render() }
            .setNegativeButton("Отмена", null).show()
    }

    private fun bat(): Intent? = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    private fun bi(k: String, d: Int = -1) = bat()?.getIntExtra(k, d) ?: d
    private fun batPct(): Int { val l = bi(BatteryManager.EXTRA_LEVEL); val s = bi(BatteryManager.EXTRA_SCALE, 100); return if (l >= 0) l * 100 / s else -1 }
    private fun batText() = batPct().let { if (it >= 0) "$it%" else "—" }
    private fun totalB() = try { StatFs(Environment.getDataDirectory().path).totalBytes } catch (e: Exception) { 0L }
    private fun freeB() = try { StatFs(Environment.getDataDirectory().path).availableBytes } catch (e: Exception) { 0L }
    private fun ramB(): Long { val mi = ActivityManager.MemoryInfo(); (getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi); return mi.totalMem }

    private fun appList(): List<Pair<String, String>> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(i, 0)
            .map { it.loadLabel(packageManager).toString() to it.activityInfo.packageName }
            .filter { it.second != packageName }.distinctBy { it.second }.sortedBy { it.first.lowercase() }
    }

    // ---------- страницы ----------
    private fun g(vararg items: It) = Grp(null, items.toList())
    private fun sx(t: String, k: String, d: Boolean = true) = Sw("", 0, t, "x.$k", d)
    private fun pgOf(title: String, vararg groups: Grp) = Pg(title, groups.toList())

    private fun page(id: String): Pg = when (id) {
        "main" -> Pg("Настройки", listOf(
            g(Prof()),
            g(
                Sw("✈️", orange, "Авиарежим", "air", false, { airOn() }, { panelNet(false) }),
                Nav("📶", blue, "Wi-Fi", "wifi") { onOff(wifiOn()) },
                Nav("🔷", blue, "Bluetooth", "bt") { onOff(btOn()) },
                Nav("📡", green, "Сотовая связь", "cell"),
                Nav("🔗", green, "Режим модема", "hotspot"),
                Nav("🔒", blue, "VPN", "vpn") { if (hasTransport(NetworkCapabilities.TRANSPORT_VPN)) "Подключено" else "Не подключено" }
            ),
            g(
                Nav("🔔", red, "Уведомления", "notif"),
                Nav("🔊", pink, "Звуки и тактильные сигналы", "sounds"),
                Nav("🌙", indigo, "Фокусирование", "focus"),
                Nav("⏳", indigo, "Экранное время", "screentime")
            ),
            g(
                Nav("⚙️", gray, "Основные", "general"),
                Nav("🎛", gray, "Пункт управления", "cc"),
                Nav("🔘", blue, "Действие", "action"),
                Nav("☀️", blue, "Экран и яркость", "display"),
                Nav("🏠", blue, "Экран «Домой» и библиотека приложений", "home"),
                Nav("♿", blue, "Универсальный доступ", "access"),
                Nav("🖼", teal, "Обои", "wall"),
                Nav("🌃", gray, "Ожидание", "standby"),
                Nav("🎙", 0xFF2C2C2E, "Siri", "siri"),
                Nav("🗣", red, "Голосовые активации", "voice"),
                Nav("🧩", purple, "Свои приложения", "capps"),
                Nav("🙂", green, "Face ID и код-пароль", "faceid"),
                Nav("🆘", red, "Экстренный вызов — SOS", "sos"),
                Nav("🔴", red, "Уведомления о контакте", "expo"),
                Nav("🔋", green, "Аккумулятор", "battery"),
                Nav("✋", blue, "Конфиденциальность и безопасность", "privacy")
            ),
            Grp(null, ars.filter { it.grp == 0 }.map { Nav(it.e, it.c, it.t, it.id) }),
            Grp(null, ars.filter { it.grp == 1 }.map { Nav(it.e, it.c, it.t, it.id) }),
            g(Nav("📲", indigo, "Приложения", "apps")),
            Grp(null, listOf(Act("⏻", red, "Выйти из iOS 18", true) { IosMode.exit(this) }),
                "Часть пунктов - копия интерфейса iOS: выбор сохраняется в лаунчере, но Android не разрешает приложениям менять эти системные параметры.")
        ))

        "appleid" -> Pg("Apple ID", listOf(
            Grp(null, listOf(Inf("Имя") { gs("name", Build.MODEL) },
                Act("", 0, "Изменить имя") { ask("Имя", gs("name", Build.MODEL)) { n -> if (n.isNotEmpty()) sp.edit().putString("name", n).apply() } })),
            Grp(null, ars.filter { it.grp == 3 }.map { Nav(it.e, it.c, it.t, it.id) })
        ))

        "wifi" -> Pg("Wi-Fi", listOf(
            Grp(null, listOf(Sw("", 0, "Wi-Fi", "wifi", false, { wifiOn() }, { panelNet(true) })),
                "Android позволяет приложениям переключать Wi-Fi только через маленькую системную панель."),
            Grp("Сеть", listOf(
                Inf("Подключение") { if (hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) "Подключено" else "Нет" },
                Inf("Имя сети") { ssid() },
                Inf("Скорость") { linkSpeed() },
                Act("", 0, "Показать имя сети (нужна геолокация)") {
                    requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 2)
                }
            ))
        ))

        "bt" -> Pg("Bluetooth", listOf(
            Grp(null, listOf(Sw("", 0, "Bluetooth", "bt", false, { btOn() }, { b -> btEnable(b) })),
                "Включить можно здесь, выключить - только из шторки: так устроен Android.")
        ))

        "cell" -> Pg("Сотовая связь", listOf(
            Grp(null, listOf(
                Inf("Оператор") { try { (getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager).networkOperatorName.ifEmpty { "—" } } catch (e: Exception) { "—" } },
                Inf("Мобильные данные") { if (hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) "Активны" else "Нет" },
                Act("", 0, "Управление мобильными данными") { panelNet(false) }
            )),
            Grp(null, listOf(sx("Роуминг данных", "roam", false), sx("Режим низких данных", "lowdata", false), sx("5G", "5g")))
        ))

        "hotspot" -> Pg("Режим модема", listOf(
            Grp(null, listOf(Inf("Состояние") { "Управляется системой" }),
                "Android не даёт приложениям включать точку доступа. Включи её из шторки уведомлений.")
        ))

        "vpn" -> Pg("VPN", listOf(
            Grp(null, listOf(Inf("Статус") { if (hasTransport(NetworkCapabilities.TRANSPORT_VPN)) "Подключено" else "Не подключено" }))
        ))

        "notif" -> Pg("Уведомления", listOf(
            Grp("Показ миниатюр", listOf(Pk("", 0, "Показ миниатюр", "thumbs", listOf("Всегда", "Без блокировки", "Никогда")))),
            Grp(null, listOf(sx("Сводка по расписанию", "digest", false), sx("Предупреждения МЧС", "gov"), sx("Экстренные оповещения", "emerg")))
        ))

        "sounds" -> Pg("Звуки и тактильные сигналы", listOf(
            Grp("Громкость", listOf(
                vol("🔔", pink, "Звонок", AudioManager.STREAM_RING),
                vol("💬", orange, "Уведомления", AudioManager.STREAM_NOTIFICATION),
                vol("🎵", pink, "Мультимедиа", AudioManager.STREAM_MUSIC),
                vol("⏰", orange, "Будильник", AudioManager.STREAM_ALARM)
            )),
            Grp(null, listOf(
                Pk("", 0, "Режим звонка", "ringer", listOf("Со звуком", "Вибрация", "Без звука"), 0,
                    { listOf(2, 1, 0).indexOf(am.ringerMode).coerceAtLeast(0) },
                    { i -> try { am.setRingerMode(listOf(2, 1, 0)[i]) } catch (e: Exception) { toast("Нужен доступ к «Не беспокоить»") } })
            )),
            Grp("Тактильные сигналы", listOf(
                Sw("", 0, "Системные тактильные сигналы", "haptics", true),
                Act("", 0, "Проверить вибрацию") { buzz() },
                sx("Звук блокировки", "locksnd"), sx("Щелчки клавиатуры", "keysnd")
            ))
        ))

        "focus" -> Pg("Фокусирование", listOf(
            Grp(null, listOf(Sw("🌙", indigo, "Не беспокоить", "dnd", false, { dndOn() }, { b -> dndSet(b) }))),
            Grp(null, listOf(sx("Сон", "f1", false), sx("Личное время", "f2", false), sx("Работа", "f3", false), sx("Вождение", "f4", false)),
                "Режимы кроме «Не беспокоить» - копия интерфейса iOS.")
        ))

        "screentime" -> Pg("Экранное время", listOf(
            Grp(null, listOf(sx("Время бездействия", "st1", false), sx("Лимиты приложений", "st2", false), sx("Ограничения контента", "st3", false)))
        ))

        "general" -> Pg("Основные", listOf(
            Grp(null, listOf(
                Nav("📱", gray, "Об этом устройстве", "about") { Build.MODEL },
                Nav("⬇️", gray, "Обновление ПО", "update"),
                Nav("💾", gray, "Хранилище", "storage") { fmt(freeB()) + " свободно" }
            )),
            Grp(null, ars.filter { it.grp == 4 }.map { Nav(it.e, it.c, it.t, it.id) }),
            Grp(null, listOf(
                Nav("🕐", blue, "Дата и время", "datetime"),
                Nav("⌨️", gray, "Клавиатура", "keyboard"),
                Nav("🌐", blue, "Язык и регион", "language"),
                Nav("🔒", gray, "VPN и управление устройством", "vpnmgmt")
            )),
            Grp(null, listOf(Nav("📄", gray, "Правовая информация", "legal"), Nav("♻️", gray, "Перенос или сброс", "reset")))
        ))

        "about" -> {
            val dm = resources.displayMetrics
            Pg("Об этом устройстве", listOf(
                Grp(null, listOf(Inf("Имя") { gs("name", Build.MODEL) },
                    Act("", 0, "Изменить имя") { ask("Имя", gs("name", Build.MODEL)) { n -> if (n.isNotEmpty()) sp.edit().putString("name", n).apply() } })),
                Grp(null, listOf(
                    Inf("Версия ПО") { "Android " + Build.VERSION.RELEASE },
                    Inf("Патч безопасности") { Build.VERSION.SECURITY_PATCH },
                    Inf("Модель") { Build.MODEL },
                    Inf("Производитель") { Build.MANUFACTURER },
                    Inf("Номер сборки") { Build.DISPLAY },
                    Inf("Процессор") { Build.HARDWARE },
                    Inf("Ёмкость") { fmt(totalB()) },
                    Inf("Доступно") { fmt(freeB()) },
                    Inf("Оперативная память") { fmt(ramB()) },
                    Inf("Экран") { "${dm.widthPixels}×${dm.heightPixels}" }
                ))
            ))
        }

        "update" -> Pg("Обновление ПО", listOf(
            Grp(null, listOf(Inf("Установлено") { "Android " + Build.VERSION.RELEASE }, Inf("Патч безопасности") { Build.VERSION.SECURITY_PATCH })),
            Grp(null, listOf(sx("Автообновления", "autoupd"), sx("Загружать обновления", "dlupd")),
                "Проверка обновлений Android делается системой.")
        ))

        "storage" -> Pg("Хранилище", listOf(
            Grp(null, listOf(
                Bar({ if (totalB() > 0) (totalB() - freeB()).toFloat() / totalB() else 0f }, blue),
                Inf("Занято") { fmt(totalB() - freeB()) },
                Inf("Свободно") { fmt(freeB()) },
                Inf("Всего") { fmt(totalB()) }
            )),
            g(Nav("📲", indigo, "Приложения", "apps"))
        ))

        "datetime" -> Pg("Дата и время", listOf(
            Grp(null, listOf(
                Inf("Сейчас") { SimpleDateFormat("d MMMM yyyy, HH:mm", Locale.getDefault()).format(Date()) },
                Inf("Часовой пояс") { TimeZone.getDefault().id },
                Inf("24-часовой формат") { onOff(DateFormat.is24HourFormat(this)) }
            ))
        ))

        "keyboard" -> Pg("Клавиатура", listOf(
            Grp(null, listOf(Inf("Текущая") { (Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: "—").substringBefore('/').substringAfterLast('.') })),
            Grp(null, listOf(sx("Автокоррекция", "k1"), sx("Проверка орфографии", "k2"), sx("Автопрописные", "k3"), sx("Предиктивный ввод", "k4"), sx("Быстрая точка", "k5")))
        ))

        "language" -> Pg("Язык и регион", listOf(
            Grp(null, listOf(
                Inf("Язык") { Locale.getDefault().displayLanguage },
                Inf("Регион") { Locale.getDefault().displayCountry.ifEmpty { "—" } },
                Inf("Календарь") { "Григорианский" }
            ))
        ))

        "vpnmgmt" -> Pg("VPN и управление устройством", listOf(
            Grp(null, listOf(Inf("VPN") { if (hasTransport(NetworkCapabilities.TRANSPORT_VPN)) "Подключено" else "Не подключено" }, Inf("Профили") { "Нет" }))
        ))

        "legal" -> Pg("Правовая информация", listOf(
            Grp(null, listOf(Inf("Лаунчер") { "iOS 18 Launcher 1.0" }, Inf("Товарные знаки") { "Apple - собственность Apple Inc." }))
        ))

        "reset" -> Pg("Перенос или сброс", listOf(
            Grp(null, listOf(
                Act("", 0, "Сбросить настройки лаунчера", true) {
                    AlertDialog.Builder(this).setTitle("Сбросить настройки?").setMessage("Все выборы в этих настройках вернутся к исходным.")
                        .setPositiveButton("Сбросить") { _, _ -> sp.edit().clear().apply(); render() }
                        .setNegativeButton("Отмена", null).show()
                },
                Act("", 0, "Сбросить обои", true) { safe { WallpaperManager.getInstance(this).clear(); toast("Обои сброшены") } }
            ))
        ))

        "cc" -> Pg("Пункт управления", listOf(
            Grp("Быстрые функции", listOf(
                Sw("🔦", gray, "Фонарик", "torch", false, { gb("torch", false) }, { b -> torch(b) }),
                Sw("🌙", indigo, "Не беспокоить", "dnd", false, { dndOn() }, { b -> dndSet(b) }),
                Sw("🔄", blue, "Автоповорот", "rot", false, { sysInt(Settings.System.ACCELEROMETER_ROTATION, 0) == 1 },
                    { b -> if (needWrite()) Settings.System.putInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (b) 1 else 0) else render() }),
                Sl("☀️", yellow, "Яркость", 1, { 255 }, { sysInt(Settings.System.SCREEN_BRIGHTNESS, 128) }, { v -> setBrightness(v) }, { v -> "${v * 100 / 255}%" }),
                vol("🎵", pink, "Громкость", AudioManager.STREAM_MUSIC)
            )),
            Grp(null, listOf(
                Act("📷", gray, "Камера") { safe { startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) } },
                Act("⏰", orange, "Будильник") { safe { startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS)) } },
                Act("⏱", orange, "Таймер") { safe { startActivity(Intent(AlarmClock.ACTION_SET_TIMER)) } }
            )),
            Grp("Элементы", listOf(sx("Доступ в приложениях", "ccapps"), sx("Доступ с экрана блокировки", "cclock")))
        ))

        "action" -> Pg("Действие", listOf(
            Grp(null, listOf(Pk("", 0, "Кнопка действия", "actionbtn", listOf("Тихий режим", "Фокусирование", "Камера", "Фонарик", "Быстрые команды"))))
        ))

        "display" -> Pg("Экран и яркость", listOf(
            Grp("Оформление", listOf(
                Pk("", 0, "Режим", "dark_i", listOf("Тёмное", "Светлое"), 0,
                    { if (gb("dark", true)) 0 else 1 }, { i -> sp.edit().putBoolean("dark", i == 0).apply() })
            )),
            Grp("Яркость", listOf(
                Sl("☀️", yellow, "Яркость", 1, { 255 }, { sysInt(Settings.System.SCREEN_BRIGHTNESS, 128) }, { v -> setBrightness(v) }, { v -> "${v * 100 / 255}%" }),
                Sw("", 0, "Автояркость", "autobr", false, { sysInt(Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 1 },
                    { b -> if (needWrite()) Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, if (b) 1 else 0) else render() })
            ), "Без разрешения яркость меняется только в лаунчере."),
            Grp(null, listOf(
                Pk("", 0, "Автоблокировка", "lock", listOf("15 секунд", "30 секунд", "1 минута", "2 минуты", "5 минут", "10 минут"), 2,
                    { val c = sysInt(Settings.System.SCREEN_OFF_TIMEOUT, 60000); timeouts.indexOfFirst { t -> t >= c }.let { n -> if (n < 0) 5 else n } },
                    { i -> if (needWrite()) Settings.System.putInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, timeouts[i]) }),
                sx("Поднятие для активации", "raise"), sx("True Tone", "tt"), sx("Night Shift", "ns", false)
            )),
            Grp("Текст", listOf(
                Sl("🔠", blue, "Размер текста", 85, { 150 },
                    { (Settings.System.getFloat(contentResolver, Settings.System.FONT_SCALE, 1f) * 100).toInt() },
                    { v -> if (canWriteOnce()) Settings.System.putFloat(contentResolver, Settings.System.FONT_SCALE, v / 100f) }, { v -> "$v%" }),
                Sw("", 0, "Жирный шрифт", "bold", false)
            ))
        ))

        "home" -> Pg("Экран «Домой» и библиотека приложений", listOf(
            Grp("Новые приложения", listOf(Pk("", 0, "Загруженные приложения", "newapps", listOf("Добавлять на экран «Домой»", "Только в библиотеку")))),
            Grp(null, listOf(sx("Значки уведомлений", "badges"), sx("Показывать в поиске", "inSearch"), sx("Предложения Siri", "sirisug")))
        ))

        "access" -> Pg("Универсальный доступ", listOf(
            Grp("Зрение", listOf(
                Sl("🔠", blue, "Размер текста", 85, { 150 },
                    { (Settings.System.getFloat(contentResolver, Settings.System.FONT_SCALE, 1f) * 100).toInt() },
                    { v -> if (canWriteOnce()) Settings.System.putFloat(contentResolver, Settings.System.FONT_SCALE, v / 100f) }, { v -> "$v%" }),
                Sw("", 0, "Жирный шрифт", "bold", false),
                sx("Озвучивание", "vo", false), sx("Увеличение", "zoom", false), sx("Увеличение контраста", "contrast", false),
                sx("Уменьшение движения", "motion", false), sx("Формы кнопок", "shapes", false)
            )),
            Grp("Моторика", listOf(sx("Касание (AssistiveTouch)", "at", false), sx("Голосовое управление", "vc", false))),
            Grp("Слух", listOf(sx("Моно-аудио", "mono", false), sx("Субтитры", "subs", false)))
        ))

        "wall" -> Pg("Обои", listOf(
            Grp(null, listOf(Pk("", 0, "Куда ставить", "wallwhere", listOf("Экран «Домой»", "Экран блокировки", "Оба экрана"), 2))),
            Grp(null, listOf(
                Act("🖼", teal, "Выбрать фото") {
                    safe { startActivityForResult(Intent.createChooser(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), "Выбери обои"), 1) }
                },
                Act("", 0, "Сбросить обои", true) { safe { WallpaperManager.getInstance(this).clear(); toast("Обои сброшены") } }
            ))
        ))

        "standby" -> Pg("Ожидание", listOf(
            Grp(null, listOf(sx("Ожидание", "sb1"), sx("Ночной режим", "sb2"), sx("Показывать уведомления", "sb3", false)))
        ))

        "siri" -> Pg("Siri", listOf(
            Grp(null, listOf(sx("Слушать «Привет, Siri»", "s1"), sx("Siri с заблокированным экраном", "s2"), sx("Озвучивание ответов", "s3")))
        ))

        "faceid" -> Pg("Face ID и код-пароль", listOf(
            Grp("Использовать Face ID", listOf(sx("Разблокировка iPhone", "fi1"), sx("Apple Pay", "fi2"), sx("Автозаполнение паролей", "fi3"), sx("Требовать внимание", "fi4"))),
            Grp(null, listOf(sx("Код-пароль включён", "pass", false)), "Эти переключатели - копия интерфейса, защиту Android они не меняют.")
        ))

        "sos" -> Pg("Экстренный вызов — SOS", listOf(
            Grp(null, listOf(Act("🆘", red, "Позвонить 112", true) { safe { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))) } })),
            Grp(null, listOf(sx("Вызов боковой кнопкой", "sos1"), sx("Обнаружение аварии", "sos2")))
        ))

        "expo" -> Pg("Уведомления о контакте", listOf(
            Grp(null, listOf(sx("Уведомления о контакте", "ex1", false)))
        ))

        "battery" -> Pg("Аккумулятор", listOf(
            Grp(null, listOf(
                Bar({ batPct().coerceAtLeast(0) / 100f }, green),
                Inf("Заряд") { batText() },
                Inf("Состояние") {
                    when (bi(BatteryManager.EXTRA_STATUS)) { 2 -> "Заряжается"; 3 -> "Разряжается"; 4 -> "Не заряжается"; 5 -> "Заряжен"; else -> "—" }
                },
                Inf("Питание") {
                    when (bi(BatteryManager.EXTRA_PLUGGED, 0)) { 1 -> "Сеть"; 2 -> "USB"; 4 -> "Беспроводная"; else -> "От батареи" }
                },
                Inf("Здоровье") {
                    when (bi(BatteryManager.EXTRA_HEALTH)) { 2 -> "Хорошее"; 3 -> "Перегрев"; 4 -> "Неисправна"; 5 -> "Перенапряжение"; 7 -> "Холодная"; else -> "—" }
                },
                Inf("Температура") { "%.1f °C".format(bi(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0) },
                Inf("Напряжение") { "%.2f В".format(bi(BatteryManager.EXTRA_VOLTAGE, 0) / 1000.0) },
                Inf("Энергосбережение") { onOff((getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode) }
            ), "Режим энергосбережения Android включается только из шторки."),
            Grp(null, listOf(sx("Заряд в процентах", "pct")))
        ))

        "privacy" -> Pg("Конфиденциальность и безопасность", listOf(
            Grp(null, listOf(Inf("Службы геолокации") {
                try { onOff(if (Build.VERSION.SDK_INT >= 28) (getSystemService(Context.LOCATION_SERVICE) as LocationManager).isLocationEnabled else true) } catch (e: Exception) { "—" }
            })),
            Grp("Отслеживание и реклама", listOf(sx("Запрос на отслеживание", "p1"), sx("Персональная реклама", "p2", false), sx("Аналитика", "p3", false))),
            Grp("Безопасность", listOf(sx("Режим блокировки", "p4", false), sx("Проверка безопасности", "p5")),
                "Разрешения приложений Android меняются только в системе.")
        ))

        "voice" -> voicePage()

        "capps" -> cappsPage()

        "apps" -> Pg("Приложения", listOf(Grp(null, appList().map { Nav(it.first.take(1).uppercase(), gray, it.first, "app:" + it.second) })))

        else -> if (id.startsWith("app:")) appPage(id.substring(4)) else if (id.startsWith("vs:")) scnPage(id.substring(3)) else if (id.startsWith("ca:")) caPage(id.substring(3)) else arPage(id)
    }

    // ---------- голосовые активации ----------
    private fun voiceToggle(on: Boolean) {
        if (!on) { stopService(Intent(this, VoiceService::class.java)); return }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast("На телефоне нет распознавания речи (приложение Google)")
            sp.edit().putBoolean("voicelisten", false).apply(); render(); return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS), 4)
            return
        }
        ContextCompat.startForegroundService(this, Intent(this, VoiceService::class.java))
    }

    private fun confirm(msg: String, ok: () -> Unit) {
        AlertDialog.Builder(this).setTitle(msg)
            .setPositiveButton("Да") { _, _ -> ok() }
            .setNegativeButton("Отмена", null).show()
    }

    private fun fileName(u: Uri): String {
        val n = try {
            contentResolver.query(u, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
            }
        } catch (e: Exception) { null }
        return n ?: (u.lastPathSegment ?: "аудио")
    }

    /** target: id сценария либо "c:<id>" для своего приложения. */
    private fun withTarget(target: String, f: (MutableList<Step>) -> Unit) {
        if (target.startsWith("c:")) {
            val l = CustomApps.load(this)
            l.firstOrNull { a -> a.id == target.substring(2) }?.let { a -> f(a.steps) }
            CustomApps.save(this, l)
        } else {
            val l = Scenarios.load(this)
            l.firstOrNull { sc -> sc.id == target }?.let { sc -> f(sc.steps) }
            Scenarios.save(this, l)
        }
    }

    private fun addStepTo(target: String, step: Step) {
        withTarget(target) { st -> st.add(step) }
        render()
    }

    private fun newScn(phrase: String) {
        val l = Scenarios.load(this)
        val sc = Scenario(System.currentTimeMillis().toString(), phrase)
        l.add(sc)
        Scenarios.save(this, l)
        go("vs:" + sc.id)
    }

    private fun pickApp(id: String) {
        val apps = appList()
        val names = Array<CharSequence>(apps.size) { i -> apps[i].first }
        AlertDialog.Builder(this).setTitle("Какое приложение открыть?")
            .setItems(names) { _, w -> addStepTo(id, Step("app", name = apps[w].first, pkg = apps[w].second)) }
            .setNegativeButton("Отмена", null).show()
    }

    private fun voicePage(): Pg {
        val list = Scenarios.load(this)
        val groups = ArrayList<Grp>()
        groups.add(Grp(null, listOf(Sw("🎙", red, "Слушать команды", "voicelisten", false, { VoiceService.running }, { b -> voiceToggle(b) })),
            "Пока включено, лаунчер слушает микрофон и показывает уведомление. Нужно распознавание речи Google."))
        groups.add(Grp("Служба касаний", listOf(
            Inf("Состояние") { onOff(GestureService.instance != null) },
            Act("", 0, "Включить службу касаний") { safe { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
        ), "Чтобы лаунчер сам нажимал и листал, Android требует один раз включить «Служба касаний iOS 18». Если пункт серый: Приложения → iOS 18 Launcher → ⋮ → «Разрешить ограниченные настройки»."))
        if (list.isNotEmpty()) groups.add(Grp("Сценарии", list.map { sc -> Nav("🗣", indigo, "«" + sc.phrase + "»", "vs:" + sc.id) { "${sc.steps.size}" } }))
        groups.add(g(Act("➕", green, "Новый сценарий") { ask("Фраза-активатор", "") { p -> if (p.isNotEmpty()) newScn(p) } }))
        return Pg("Голосовые активации", groups)
    }

    private fun scnPage(id: String): Pg {
        val l = Scenarios.load(this)
        val sc = l.firstOrNull { it.id == id } ?: return Pg("Сценарий", listOf(g(Inf("Сценарий удалён") { "" })))
        val groups = ArrayList<Grp>()
        groups.add(Grp("Фраза", listOf(
            Inf("Говорить") { "«" + sc.phrase + "»" },
            Act("", 0, "Изменить фразу") { ask("Фраза", sc.phrase) { p -> if (p.isNotEmpty()) { sc.phrase = p; Scenarios.save(this, l) } } }
        ), "Скажи эту фразу - сценарий запустится. Лучше 1-2 простых слова, например «листай»."))
        groups.addAll(stepGroups(id, sc.steps))
        groups.add(g(
            Act("▶️", green, "Проверить сценарий") { ScenarioRunner.run(this, sc) },
            Act("🗑", red, "Удалить сценарий", true) { confirm("Удалить сценарий?") { l.remove(sc); Scenarios.save(this, l); back() } }
        ))
        return Pg("«" + sc.phrase + "»", groups)
    }

    // ---------- общие действия сценариев и своих приложений ----------
    private fun stepGroups(target: String, steps: List<Step>): List<Grp> {
        val out = ArrayList<Grp>()
        val items = steps.mapIndexed { i, s ->
            val ic = when (s.type) { "music" -> "🎵"; "stopmusic" -> "⏹"; "app" -> "📲"; "gesture" -> "👆"; "code" -> "🔢"; "input" -> "⌨️"; "banners" -> "💬"; "wait" -> "⏱"; else -> "•" }
            val cl = when (s.type) { "music" -> pink; "app" -> blue; "gesture" -> orange; "code" -> red; "input" -> teal; "banners" -> green; else -> gray }
            Act(ic, cl, describeStep(s)) { stepMenu(target, i, s) }
        }
        if (items.isNotEmpty()) out.add(Grp("Действия по порядку", items, "Нажми на действие: изменить, переместить выше/ниже или удалить."))
        out.add(Grp("Добавить действие", listOf(
            Act("🎵", pink, "Включить музыку или аудио") {
                pendingScn = target
                safe { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 11) }
            },
            Act("⏹", gray, "Остановить музыку") { addStepTo(target, Step("stopmusic")) },
            Act("📲", blue, "Открыть приложение") { pickApp(target) },
            Act("👆", orange, "Касание экрана") {
                pendingScn = target
                safe { startActivityForResult(Intent(this, GestureRecordActivity::class.java), 12) }
            },
            Act("🔢", red, "Ввод кода") { stepForm(target, -1, "code", null) },
            Act("⌨️", teal, "Ввод текста с кнопкой") { stepForm(target, -1, "input", null) },
            Act("💬", green, "Сообщения сверху (1, 2, 3…)") { stepForm(target, -1, "banners", null) },
            Act("⏱", gray, "Пауза") { stepForm(target, -1, "wait", null) }
        ), "«Касание экрана»: откроется чёрный экран. Нажми точку или проведи линию - лаунчер повторит это в любом приложении.\n«Ввод кода» и «Ввод текста» открываются окном поверх любого приложения (нужно разрешение «Поверх других приложений»). Введённый текст можно вставить в «Сообщения сверху» через {text}."))
        return out
    }

    private fun stepMenu(target: String, i: Int, s: Step) {
        val names = ArrayList<String>(); val acts = ArrayList<() -> Unit>()
        if (s.type in listOf("code", "input", "banners", "wait")) { names.add("Изменить"); acts.add { stepForm(target, i, s.type, s) } }
        names.add("Выше"); acts.add { withTarget(target) { st -> if (i > 0 && i < st.size) java.util.Collections.swap(st, i, i - 1) }; render() }
        names.add("Ниже"); acts.add { withTarget(target) { st -> if (i >= 0 && i + 1 < st.size) java.util.Collections.swap(st, i, i + 1) }; render() }
        names.add("Удалить"); acts.add { withTarget(target) { st -> if (i < st.size) st.removeAt(i) }; render() }
        AlertDialog.Builder(this).setTitle(describeStep(s))
            .setItems(names.toTypedArray()) { _, w -> acts[w]() }
            .setNegativeButton("Отмена", null).show()
    }

    private class FormField(val label: String, val cur: String, val type: Int = InputType.TYPE_CLASS_TEXT, val multi: Boolean = false)

    private fun form(title: String, fields: List<FormField>, ok: (List<String>) -> Unit) {
        val b = AlertDialog.Builder(this)
        val box = LinearLayout(b.context).apply { orientation = LinearLayout.VERTICAL; setPadding(px(20), px(6), px(20), 0) }
        val ets = fields.map { f ->
            box.addView(TextView(b.context).apply { text = f.label; textSize = 13f; setPadding(0, px(12), 0, 0) })
            EditText(b.context).apply {
                inputType = f.type or (if (f.multi) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
                if (f.multi) { minLines = 4; gravity = Gravity.TOP } else isSingleLine = true
                setText(f.cur)
                box.addView(this)
            }
        }
        b.setTitle(title).setView(ScrollView(b.context).apply { addView(box) })
            .setPositiveButton("Готово") { _, _ -> ok(ets.map { it.text.toString() }) }
            .setNegativeButton("Отмена", null).show()
    }

    /** Окно настройки действия. idx < 0 - добавить новое, иначе изменить действие с номером idx. */
    private fun stepForm(target: String, idx: Int, type: String, b: Step?) {
        fun done(s: Step) {
            if (idx < 0) addStepTo(target, s)
            else { withTarget(target) { st -> if (idx < st.size) st[idx] = s }; render() }
        }
        fun sec(ms: Long) = String.format(Locale.US, "%.1f", ms / 1000.0)
        when (type) {
            "code" -> form("Ввод кода", listOf(
                FormField("Надпись сверху", b?.title ?: "Введите код"),
                FormField("Код (только цифры)", b?.body ?: "", InputType.TYPE_CLASS_NUMBER)
            )) { v ->
                val code = v[1].filter { it.isDigit() }
                if (code.isEmpty()) toast("Введи код из цифр") else done(Step("code", title = v[0].trim().ifEmpty { "Введите код" }, body = code))
            }
            "input" -> form("Ввод текста", listOf(
                FormField("Надпись сверху", b?.title ?: "Куда вы хотите отправить ядерку?"),
                FormField("Текст кнопки", b?.btn ?: "Отправить"),
                FormField("Подсказка в поле", b?.hint ?: "Введите текст")
            )) { v ->
                done(Step("input", title = v[0].trim(), btn = v[1].trim().ifEmpty { "Отправить" }, hint = v[2].trim().ifEmpty { "Введите текст" }))
            }
            "banners" -> form("Сообщения сверху", listOf(
                FormField("Сообщения: каждая строка - отдельное. {text} заменится введённым текстом", b?.body ?: "1\n2\n3\nОтправлено: {text}", multi = true),
                FormField("Пауза между сообщениями, секунд", sec(b?.dur ?: 1200L), InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
            )) { v ->
                val ms = ((v[1].replace(',', '.').toDoubleOrNull() ?: 1.2) * 1000).toLong().coerceIn(400L, 10000L)
                if (v[0].isBlank()) toast("Напиши хотя бы одно сообщение") else done(Step("banners", body = v[0].trim(), dur = ms))
            }
            "wait" -> form("Пауза", listOf(
                FormField("Секунд", sec(b?.dur ?: 1000L), InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
            )) { v ->
                val ms = ((v[0].replace(',', '.').toDoubleOrNull() ?: 1.0) * 1000).toLong().coerceIn(0L, 600000L)
                done(Step("wait", dur = ms))
            }
        }
    }

    // ---------- свои приложения ----------
    private fun cappsPage(): Pg {
        val l = CustomApps.load(this)
        val groups = ArrayList<Grp>()
        if (l.isNotEmpty()) groups.add(Grp("Мои приложения", l.map { a ->
            Nav(a.emoji, a.color.toLong() and 0xFFFFFFFFL, a.name, "ca:" + a.id) { "${a.steps.size}" }
        }, "Они появляются на рабочем столе. Нажал на иконку - выполнились все действия по порядку."))
        groups.add(g(Act("➕", green, "Новое приложение") { ask("Название приложения", "") { n -> if (n.isNotEmpty()) newCustomApp(n) } }))
        return Pg("Свои приложения", groups)
    }

    private fun newCustomApp(name: String) {
        val l = CustomApps.load(this)
        val a = CustomApp(System.currentTimeMillis().toString(), name)
        l.add(a)
        CustomApps.save(this, l)
        go("ca:" + a.id)
    }

    private fun caPage(id: String): Pg {
        val l = CustomApps.load(this)
        val a = l.firstOrNull { it.id == id } ?: return Pg("Приложение", listOf(g(Inf("Приложение удалено") { "" })))
        val hasPic = Cust.iconPath(this, "custom:$id") != null
        val look = ArrayList<It>()
        look.add(Inf("Название") { a.name })
        look.add(Act("", 0, "Изменить название") { ask("Название", a.name) { n -> if (n.isNotEmpty()) { a.name = n; CustomApps.save(this, l) } } })
        look.add(Act("😀", yellow, "Иконка-эмодзи") {
            ask("Эмодзи для иконки", a.emoji) { e -> if (e.isNotEmpty()) { a.emoji = e; Cust.resetIcon(this, "custom:$id"); CustomApps.save(this, l) } }
        })
        look.add(Act("🎨", purple, "Цвет фона иконки") {
            AlertDialog.Builder(this).setTitle("Цвет иконки")
                .setItems(Cust.COLORS.map { it.first }.toTypedArray()) { _, w -> a.color = Cust.COLORS[w].second; CustomApps.save(this, l); render() }
                .setNegativeButton("Отмена", null).show()
        })
        look.add(Act("🖼", teal, "Иконка из галереи") {
            pendingIconTarget = "custom:$id"
            safe { startActivityForResult(Intent.createChooser(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), "Выбери картинку для иконки"), 13) }
        })
        if (hasPic) look.add(Act("↩️", gray, "Убрать картинку, вернуть эмодзи") { Cust.resetIcon(this, "custom:$id"); render() })
        val groups = ArrayList<Grp>()
        groups.add(Grp("Вид на рабочем столе", look, "Название и иконку также можно менять долгим нажатием на иконку на рабочем столе."))
        groups.addAll(stepGroups("c:$id", a.steps))
        groups.add(g(
            Act("▶️", green, "Запустить") { ScenarioRunner.run(this, a.steps, a.name) },
            Act("🗑", red, "Удалить приложение", true) {
                confirm("Удалить приложение?") { l.remove(a); CustomApps.save(this, l); Cust.reset(this, "custom:$id"); back() }
            }
        ))
        return Pg(a.name, groups)
    }

    private fun arPage(id: String): Pg {
        val a = ars.firstOrNull { it.id == id } ?: return Pg("Настройки", listOf(g(Inf("Раздел недоступен") { "" })))
        return Pg(a.t, listOf(Grp(null, a.sw.mapIndexed { i, t -> sx(t, "$id.$i") }, "Параметры сохраняются в лаунчере.")))
    }

    private fun appPage(pkg: String): Pg {
        val pm = packageManager
        val info = try { pm.getPackageInfo(pkg, 0) } catch (e: Exception) { null }
        val label = try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }
        val size = try { java.io.File(pm.getApplicationInfo(pkg, 0).sourceDir).length() } catch (e: Exception) { 0L }
        val df = SimpleDateFormat("d MMM yyyy", Locale.getDefault())
        return Pg(label, listOf(
            Grp(null, listOf(
                Act("▶️", green, "Открыть") { pm.getLaunchIntentForPackage(pkg)?.let { startActivity(it) } },
                Act("🗑", red, "Удалить приложение", true) { safe { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))) } }
            )),
            Grp("О приложении", listOf(
                Inf("Версия") { info?.versionName ?: "—" },
                Inf("Пакет") { pkg },
                Inf("Установлено") { if (info != null) df.format(Date(info.firstInstallTime)) else "—" },
                Inf("Размер APK") { fmt(size) }
            ))
        ))
    }
}
