package com.ios18.launcher

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import kotlin.math.ceil
import kotlin.math.hypot

class AppItem(val id: String, val label: String, val icon: Drawable, val category: String, val installed: Long, val open: () -> Unit)

/** Рабочий стол iOS 18: страницы + точки + док + Библиотека приложений справа от последней страницы. */
class HomeActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var wallView: ImageView
    private lateinit var pager: ViewPager2
    private lateinit var dock: LinearLayout
    private lateinit var dots: LinearLayout
    private var apps = listOf<AppItem>()
    private var dockItems = listOf<AppItem>()
    private var pageCount = 1
    private val handler = Handler(Looper.getMainLooper())
    private val SETTINGS = "Настройки"

    // перетаскивание иконок
    private class Drag(val item: AppItem, val src: View, val ghost: ImageView, val sx: Float, val sy: Float) {
        var moved = false
        var needCancel = true
    }
    private var drag: Drag? = null
    private var lastFlip = 0L
    private val homeCells = ArrayList<View>()
    private var pendingIconId = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this)
        wallView = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY; setImageBitmap(Wall.build(this@HomeActivity)) }
        root.addView(wallView, FrameLayout.LayoutParams(MATCH, MATCH))
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pager = ViewPager2(this).apply {
            layoutParams = lp(MATCH, 0, 1f)
            registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) = selected(position)
            })
        }
        dots = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, px(6), 0, px(8)) }
        dock = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(px(12), px(12), px(12), px(12))
            background = GlassDrawable(this, px(32).toFloat(), 0x30FFFFFF)
            layoutParams = lp(MATCH, WRAP).apply { setMargins(px(16), px(2), px(16), px(12)) }
        }
        content.addView(pager); content.addView(dots); content.addView(dock)
        root.addView(content)
        root.setOnLongClickListener { exitDialog(); true }
        edgeToEdge(root, content)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        refresh()
        if (IosMode.pendingBoot) { IosMode.pendingBoot = false; boot() }
    }

    private fun refresh() {
        val cur = if (::pager.isInitialized && pager.adapter != null) pager.currentItem else 0
        loadApps(); buildDock()
        homeCells.clear()
        pager.adapter = Pager()
        pager.setCurrentItem(minOf(cur, pageCount), false)
        selected(pager.currentItem)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (pager.currentItem != 0) pager.currentItem = 0 }

    override fun onNewIntent(intent: Intent?) { super.onNewIntent(intent); pager.setCurrentItem(0, true) }

    // ---------- данные ----------
    private fun catName(ai: ApplicationInfo) = when (ai.category) {
        ApplicationInfo.CATEGORY_SOCIAL -> "Общение"
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Продуктивность"
        ApplicationInfo.CATEGORY_GAME -> "Игры"
        ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> "Развлечения"
        ApplicationInfo.CATEGORY_IMAGE -> "Творчество"
        ApplicationInfo.CATEGORY_MAPS -> "Путешествия"
        ApplicationInfo.CATEGORY_NEWS -> "Информация и чтение"
        else -> "Утилиты"
    }

    private fun loadApps() {
        val pm = packageManager
        val list = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != packageName && it.activityInfo.packageName != "com.android.settings" }
            .map { ri ->
                val ai = ri.activityInfo
                val inst = try { pm.getPackageInfo(ai.packageName, 0).firstInstallTime } catch (e: Exception) { 0L }
                val id = ai.packageName + "/" + ai.name
                AppItem(id, Cust.name(this, id) ?: ri.loadLabel(pm).toString(), Cust.icon(this, id) ?: ri.loadIcon(pm), catName(ai.applicationInfo), inst) {
                    startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setClassName(ai.packageName, ai.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }.sortedBy { it.label.lowercase() }
        val settings = AppItem("ios:settings", Cust.name(this, "ios:settings") ?: SETTINGS,
            Cust.icon(this, "ios:settings") ?: getDrawable(R.drawable.ic_settings_app)!!, "Утилиты", 0) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        val store = AppItem("ios:store", Cust.name(this, "ios:store") ?: "App Store",
            Cust.icon(this, "ios:store") ?: getDrawable(R.drawable.ic_appstore_app)!!, "Утилиты", 0) {
            startActivity(Intent(this, AppStoreActivity::class.java))
        }
        val customs = CustomApps.load(this).map { a ->
            val id = "custom:" + a.id
            AppItem(id, a.name, Cust.icon(this, id) ?: Cust.emojiIcon(this, a.emoji, a.color), "Утилиты", 0) {
                ScenarioRunner.run(this, a.steps, a.name)
            }
        }
        val base = listOf(store, settings) + customs + list
        val order = Cust.order(this)
        apps = if (order.isEmpty()) base else {
            val pos = HashMap<String, Int>()
            order.forEachIndexed { i, id -> pos[id] = i }
            // сохранённый порядок первым, всё новое (новые приложения) - в конец
            base.withIndex().sortedBy { (i, a) -> pos[a.id] ?: (order.size + i) }.map { it.value }
        }
        pageCount = if (apps.size <= 16) 1 else 1 + ceil((apps.size - 16) / 20.0).toInt()
    }

    private fun pageApps(i: Int) = if (i == 0) apps.take(16) else apps.drop(16 + (i - 1) * 20).take(20)

    // ---------- UI ----------
    private fun roundIcon(size: Int) = ImageView(this).apply {
        layoutParams = lp(size, size)
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, v.width * 0.225f) }
        }
    }

    private fun cell(item: AppItem?, h: Int = MATCH, after: () -> Unit = {}, gidx: Int = -1): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            layoutParams = lp(0, h, 1f); setPadding(0, px(6), 0, px(6))
        }
        if (gidx >= 0) { box.tag = gidx; homeCells.add(box) }
        if (item == null) return box
        box.addView(roundIcon(px(58)).apply { setImageDrawable(item.icon); rotation = Cust.rot(this@HomeActivity, item.id) })
        box.addView(TextView(this).apply {
            text = item.label; textSize = 11f; setTextColor(Color.WHITE); maxLines = 1; gravity = Gravity.CENTER
            ellipsize = TextUtils.TruncateAt.END; setShadowLayer(4f, 0f, 1f, 0x99000000.toInt()); setPadding(px(2), px(5), px(2), 0)
        })
        box.setOnClickListener { after(); item.open() }
        box.setOnLongClickListener {
            if (gidx >= 0) beginDrag(item, box) else itemMenu(item)
            true
        }
        return box
    }

    private fun appPage(idx: Int): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(6), px(4), px(6), 0) }
        val list = pageApps(idx); var k = 0
        val base = if (idx == 0) 0 else 16 + (idx - 1) * 20
        for (r in 0 until 5) {
            val row = LinearLayout(this).apply { layoutParams = lp(MATCH, 0, 1f) }
            if (idx == 0 && r == 0) row.addView(clockWidget(), lp(MATCH, MATCH))
            else for (c in 0 until 4) { row.addView(cell(list.getOrNull(k), gidx = base + k)); k++ }
            col.addView(row)
        }
        col.setOnLongClickListener { exitDialog(); true }
        return col
    }

    private fun clockWidget() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        background = GlassDrawable(this, px(26).toFloat(), 0x30FFFFFF)
        layoutParams = lp(MATCH, MATCH).apply { setMargins(px(6), px(6), px(6), px(6)) }
        addView(TextClock(context).apply { format12Hour = "HH:mm"; format24Hour = "HH:mm"; textSize = 52f; setTextColor(Color.WHITE); gravity = Gravity.CENTER })
        addView(TextClock(context).apply { format12Hour = "EEEE, d MMMM"; format24Hour = "EEEE, d MMMM"; textSize = 15f; setTextColor(0xDDFFFFFF.toInt()); gravity = Gravity.CENTER })
    }

    private fun buildDock() {
        dock.removeAllViews()
        val intents = listOf(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:")), Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://")), Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        )
        val items = ArrayList<AppItem>()
        for (i in intents) {
            val ri = packageManager.resolveActivity(i, 0) ?: continue
            if (ri.activityInfo.packageName == "android") continue
            items.add(AppItem("dock:" + items.size, "", ri.loadIcon(packageManager), "", 0) { startActivity(Intent(i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
        }
        dockItems = items
        for (it in items) {
            val icon = roundIcon(px(58)).apply { setImageDrawable(it.icon) }
            dock.addView(FrameLayout(this).apply {
                layoutParams = lp(0, WRAP, 1f)
                addView(icon, FrameLayout.LayoutParams(px(58), px(58), Gravity.CENTER))
                setOnClickListener { _ -> it.open() }
                setOnLongClickListener { _ -> exitDialog(); true }
            })
        }
    }

    private fun selected(p: Int) {
        val lib = p == pageCount
        dock.visibility = if (lib) View.INVISIBLE else View.VISIBLE
        dots.visibility = if (lib) View.INVISIBLE else View.VISIBLE
        dots.removeAllViews()
        for (i in 0 until pageCount) dots.addView(View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (i == p) Color.WHITE else 0x66FFFFFF) }
            layoutParams = lp(px(7), px(7)).apply { setMargins(px(4), 0, px(4), 0) }
        })
    }

    inner class Pager : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = pageCount + 1
        override fun onCreateViewHolder(parent: ViewGroup, t: Int) =
            object : RecyclerView.ViewHolder(FrameLayout(this@HomeActivity).apply { layoutParams = ViewGroup.LayoutParams(MATCH, MATCH) }) {}
        override fun onBindViewHolder(h: RecyclerView.ViewHolder, p: Int) {
            val f = h.itemView as FrameLayout
            f.removeAllViews()
            f.addView(if (p == pageCount) libraryPage() else appPage(p))
        }
    }

    // ---------- Библиотека приложений ----------
    private fun libraryPage(): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(12), px(8), px(12), 0) }
        val search = EditText(this).apply {
            hint = "🔍  Библиотека приложений"; setHintTextColor(0xBBFFFFFF.toInt()); setTextColor(Color.WHITE)
            textSize = 16f; isSingleLine = true; setPadding(px(14), px(10), px(14), px(10))
            background = GlassDrawable(this, px(14).toFloat(), 0x33FFFFFF)
        }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, px(12), 0, px(24)) }
        search.doAfterTextChanged { render(content, it?.toString() ?: "") }
        box.addView(search, lp(MATCH, WRAP).apply { bottomMargin = px(4) })
        box.addView(ScrollView(this).apply { addView(content) })
        render(content, "")
        return box
    }

    private fun render(content: LinearLayout, q: String) {
        content.removeAllViews()
        if (q.isNotBlank()) { content.addView(rows(apps.filter { it.label.contains(q.trim(), true) }) {}); return }
        val groups = ArrayList<Pair<String, List<AppItem>>>()
        val sug = (dockItems + apps.filter { it.installed == 0L }).take(4)
        if (sug.isNotEmpty()) groups.add("Предложения" to sug)
        groups.add("Недавно добавленные" to apps.filter { it.installed > 0 }.sortedByDescending { it.installed }.take(8))
        for (c in listOf("Общение", "Продуктивность", "Утилиты", "Развлечения", "Игры", "Творчество", "Путешествия", "Информация и чтение"))
            apps.filter { it.category == c }.let { if (it.isNotEmpty()) groups.add(c to it) }
        for (pair in groups.chunked(2)) {
            val row = LinearLayout(this)
            for (g in pair) row.addView(tile(g.first, g.second))
            if (pair.size == 1) row.addView(View(this), lp(0, 1, 1f))
            content.addView(row)
        }
    }

    private fun tile(title: String, items: List<AppItem>): View {
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = lp(0, WRAP, 1f).apply { setMargins(px(8), px(8), px(8), px(8)) } }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(px(12), px(12), px(12), px(12))
            background = GlassDrawable(this, px(24).toFloat(), 0x30FFFFFF); layoutParams = lp(MATCH, px(150))
        }
        for (r in 0..1) {
            val row = LinearLayout(this).apply { layoutParams = lp(MATCH, 0, 1f) }
            for (c in 0..1) {
                val f = FrameLayout(this).apply { layoutParams = lp(0, MATCH, 1f) }
                items.getOrNull(r * 2 + c)?.let { a -> f.addView(roundIcon(px(52)).apply { setImageDrawable(a.icon); rotation = Cust.rot(this@HomeActivity, a.id) }, FrameLayout.LayoutParams(px(52), px(52), Gravity.CENTER)) }
                row.addView(f)
            }
            box.addView(row)
        }
        box.setOnClickListener { folder(title, items) }
        t.addView(box)
        t.addView(TextView(this).apply { text = title; textSize = 12f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(0, px(6), 0, 0) })
        return t
    }

    private fun rows(items: List<AppItem>, after: () -> Unit): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (ch in items.chunked(4)) {
            val row = LinearLayout(this)
            for (i in 0 until 4) row.addView(cell(ch.getOrNull(i), WRAP, after))
            col.addView(row)
        }
        return col
    }

    private fun folder(title: String, items: List<AppItem>) {
        val d = Dialog(this)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(px(12), px(16), px(12), px(16))
            background = GlassDrawable(this, px(28).toFloat(), 0x88000000.toInt())
        }
        col.addView(TextView(this).apply { text = title; textSize = 18f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(0, 0, 0, px(8)) })
        col.addView(ScrollView(this).apply { addView(rows(items) { d.dismiss() }) })
        d.setContentView(col)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.let { w -> w.setLayout(MATCH, WRAP); w.setDimAmount(0.3f); blurBehind(w) }
        d.show()
    }

    // ---------- перетаскивание и правка иконок ----------
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val d = drag ?: return super.dispatchTouchEvent(ev)
        if (d.needCancel) {
            d.needCancel = false
            val c = MotionEvent.obtain(ev); c.action = MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(c); c.recycle()
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> dragMove(d, ev.rawX, ev.rawY)
            MotionEvent.ACTION_UP -> endDrag(d, ev.rawX, ev.rawY, true)
            MotionEvent.ACTION_CANCEL -> endDrag(d, ev.rawX, ev.rawY, false)
        }
        return true
    }

    private fun beginDrag(item: AppItem, src: View) {
        if (drag != null) return
        homeCells.removeAll { v -> !v.isAttachedToWindow }
        src.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val loc = IntArray(2); src.getLocationOnScreen(loc)
        val cx = loc[0] + src.width / 2f; val cy = loc[1] + src.height / 2f
        val ghost = ImageView(this).apply {
            setImageDrawable(item.icon); rotation = Cust.rot(this@HomeActivity, item.id); scaleX = 1.2f; scaleY = 1.2f; alpha = 0.92f; elevation = px(12).toFloat()
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, v.width * 0.225f) }
            }
        }
        root.addView(ghost, FrameLayout.LayoutParams(px(58), px(58)))
        src.alpha = 0.3f
        drag = Drag(item, src, ghost, cx, cy)
        placeGhost(drag!!, cx, cy)
    }

    private fun placeGhost(d: Drag, x: Float, y: Float) {
        val rl = IntArray(2); root.getLocationOnScreen(rl)
        d.ghost.translationX = x - rl[0] - px(29)
        d.ghost.translationY = y - rl[1] - px(29)
    }

    private fun dragMove(d: Drag, x: Float, y: Float) {
        placeGhost(d, x, y)
        if (!d.moved && hypot(x - d.sx, y - d.sy) > px(12)) d.moved = true
        val now = System.currentTimeMillis()
        if (now - lastFlip > 800) {
            val w = resources.displayMetrics.widthPixels
            if (x < px(36) && pager.currentItem > 0) { lastFlip = now; pager.setCurrentItem(pager.currentItem - 1, true) }
            else if (x > w - px(36) && pager.currentItem + 1 < pageCount) { lastFlip = now; pager.setCurrentItem(pager.currentItem + 1, true) }
        }
    }

    private fun hitCell(x: Float, y: Float): Int? {
        val loc = IntArray(2)
        for (v in homeCells) {
            if (!v.isAttachedToWindow || !v.isShown) continue
            v.getLocationOnScreen(loc)
            if (x >= loc[0] && x < loc[0] + v.width && y >= loc[1] && y < loc[1] + v.height) return v.tag as? Int
        }
        return null
    }

    private fun endDrag(d: Drag, x: Float, y: Float, up: Boolean) {
        drag = null
        root.removeView(d.ghost)
        d.src.alpha = 1f
        if (!up) return
        if (!d.moved) { itemMenu(d.item); return }
        val t = hitCell(x, y) ?: return
        moveItem(d.item.id, t)
    }

    private fun moveItem(id: String, to: Int) {
        val list = apps.toMutableList()
        val s = list.indexOfFirst { it.id == id }
        if (s < 0) return
        val it = list.removeAt(s)
        val t = to.coerceIn(0, list.size)
        if (t == s) return
        list.add(t, it)
        Cust.saveOrder(this, list.map { a -> a.id })
        refresh()
    }

    private fun askText(title: String, cur: String, ok: (String) -> Unit) {
        val b = AlertDialog.Builder(this)
        val et = EditText(b.context).apply { setText(cur); isSingleLine = true; setSelection(cur.length) }
        b.setTitle(title).setView(et)
            .setPositiveButton("OK") { _, _ -> ok(et.text.toString().trim()) }
            .setNegativeButton("Отмена", null).show()
    }

    private fun itemMenu(item: AppItem) {
        val custom = item.id.startsWith("custom:")
        val names = ArrayList<String>(); val acts = ArrayList<() -> Unit>()
        names.add("Переименовать"); acts.add {
            askText("Название", item.label) { n ->
                if (n.isNotEmpty()) {
                    if (custom) {
                        val l = CustomApps.load(this); l.firstOrNull { "custom:" + it.id == item.id }?.name = n; CustomApps.save(this, l)
                    } else Cust.setName(this, item.id, n)
                    refresh()
                }
            }
        }
        names.add("Сменить иконку (из галереи)"); acts.add {
            pendingIconId = item.id
            try { startActivityForResult(Intent.createChooser(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), "Выбери картинку для иконки"), 21) }
            catch (e: Exception) { Toast.makeText(this, "Недоступно на этом устройстве", Toast.LENGTH_SHORT).show() }
        }
        names.add("Повернуть иконку"); acts.add {
            val opts = listOf("На 90° вправо", "На 90° влево", "На 180°", "Свой угол…", "Убрать поворот")
            glassMenu("Поворот: " + item.label, opts) { w ->
                val cur = Cust.rot(this, item.id)
                when (w) {
                    0 -> { Cust.setRot(this, item.id, cur + 90f); refresh() }
                    1 -> { Cust.setRot(this, item.id, cur - 90f); refresh() }
                    2 -> { Cust.setRot(this, item.id, cur + 180f); refresh() }
                    3 -> askText("Угол в градусах (например 15 или -30)", if (cur == 0f) "" else cur.toInt().toString()) { t ->
                        val d = t.replace(',', '.').toFloatOrNull()
                        if (d != null) { Cust.setRot(this, item.id, d); refresh() }
                    }
                    else -> { Cust.setRot(this, item.id, 0f); refresh() }
                }
            }
        }
        if (Cust.iconPath(this, item.id) != null || Cust.rot(this, item.id) != 0f || (!custom && Cust.name(this, item.id) != null)) {
            names.add(if (custom) "Вернуть иконку по умолчанию" else "Вернуть название и иконку"); acts.add {
                if (custom) { Cust.resetIcon(this, item.id); Cust.setRot(this, item.id, 0f) } else Cust.reset(this, item.id)
                refresh()
            }
        }
        if (custom) {
            names.add("Править действия"); acts.add {
                startActivity(Intent(this, SettingsActivity::class.java).putExtra("page", "ca:" + item.id.removePrefix("custom:")))
            }
            names.add("Удалить приложение"); acts.add {
                AlertDialog.Builder(this).setTitle("Удалить «" + item.label + "»?")
                    .setPositiveButton("Удалить") { _, _ ->
                        val l = CustomApps.load(this); l.removeAll { "custom:" + it.id == item.id }; CustomApps.save(this, l)
                        Cust.reset(this, item.id); refresh()
                    }.setNegativeButton("Отмена", null).show()
            }
        }
        glassMenu(item.label, names) { w -> acts[w]() }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        val u = data?.data
        if (rc == 22 && res == RESULT_OK && u != null) {
            if (Wall.saveFromUri(this, u)) rebuildWall() else Toast.makeText(this, "Не удалось загрузить картинку", Toast.LENGTH_SHORT).show()
        }
        if (rc == 21 && res == RESULT_OK && u != null && pendingIconId.isNotEmpty()) {
            if (Cust.saveIcon(this, pendingIconId, u)) refresh()
            else Toast.makeText(this, "Не удалось загрузить картинку", Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- прочее ----------
    private fun glassMenu(title: String, names: List<String>, pick: (Int) -> Unit) {
        val d = Dialog(this)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.background = GlassDrawable(col, px(24).toFloat(), 0x88000000.toInt())
        col.addView(TextView(this).apply {
            text = title; textSize = 13f; setTextColor(0xAAFFFFFF.toInt()); gravity = Gravity.CENTER
            setPadding(px(16), px(14), px(16), px(10))
        })
        names.forEachIndexed { i, n ->
            col.addView(View(this).apply { setBackgroundColor(0x33FFFFFF) }, lp(MATCH, 1))
            col.addView(TextView(this).apply {
                text = n; textSize = 17f; setPadding(px(18), px(14), px(18), px(14))
                setTextColor(if (n.startsWith("Удалить")) 0xFFFF453A.toInt() else Color.WHITE)
                setOnClickListener { d.dismiss(); pick(i) }
            })
        }
        d.setContentView(col)
        d.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); w.setLayout(px(290), WRAP)
            w.setDimAmount(0.35f); blurBehind(w)
        }
        d.show()
    }

    private fun rebuildWall() {
        wallView.setImageBitmap(Wall.build(this))
        refresh(); dock.invalidate()
    }

    private fun exitDialog() {
        glassMenu("iOS 18", listOf("Обои из галереи", "Обои как на iPhone", "Выйти из iOS 18")) { w ->
            when (w) {
                0 -> try {
                    startActivityForResult(Intent.createChooser(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), "Выбери обои"), 22)
                } catch (e: Exception) { Toast.makeText(this, "Недоступно на этом устройстве", Toast.LENGTH_SHORT).show() }
                1 -> { Wall.clear(this); rebuildWall() }
                else -> IosMode.exit(this)
            }
        }
    }

    private fun boot() {
        val ov = FrameLayout(this).apply { setBackgroundColor(Color.BLACK); isClickable = true }
        ov.addView(ImageView(this).apply { setImageResource(R.drawable.apple_logo); colorFilter = INVERT },
            FrameLayout.LayoutParams(px(96), px(96), Gravity.CENTER))
        root.addView(ov, FrameLayout.LayoutParams(MATCH, MATCH))
        handler.postDelayed({ ov.animate().alpha(0f).setDuration(500).withEndAction { root.removeView(ov) }.start() }, 1400)
    }
}
