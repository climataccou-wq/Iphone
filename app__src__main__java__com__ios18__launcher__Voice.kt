package com.ios18.launcher

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * Одно действие сценария.
 * Типы: music / stopmusic / app / gesture / code / input / banners / wait.
 *  code    - title = надпись, body = код
 *  input   - title = надпись сверху, btn = текст кнопки, hint = подсказка в поле
 *  banners - body = сообщения (каждая строка отдельное, {text} = введённый текст), dur = пауза между ними, мс
 *  wait    - dur = пауза, мс
 */
class Step(
    val type: String, var name: String = "", var uri: String = "", var pkg: String = "",
    var dur: Long = 0, val pts: List<Pair<Float, Float>> = emptyList(),
    var title: String = "", var btn: String = "", var hint: String = "", var body: String = ""
)

class Scenario(val id: String, var phrase: String, val steps: MutableList<Step> = ArrayList())

/** Своё приложение на рабочем столе: иконка, название и список действий по нажатию. */
class CustomApp(
    val id: String, var name: String, var emoji: String = "🚀", var color: Int = 0xFF0A84FF.toInt(),
    val steps: MutableList<Step> = ArrayList()
)

private fun readPts(pa: JSONArray?): List<Pair<Float, Float>> {
    val pts = ArrayList<Pair<Float, Float>>()
    if (pa != null) for (k in 0 until pa.length()) {
        val q = pa.getJSONArray(k)
        pts.add(q.getDouble(0).toFloat() to q.getDouble(1).toFloat())
    }
    return pts
}

private fun stepToJson(s: Step): JSONObject {
    val pa = JSONArray()
    for (p in s.pts) pa.put(JSONArray().put(p.first.toDouble()).put(p.second.toDouble()))
    return JSONObject().put("t", s.type).put("n", s.name).put("u", s.uri).put("k", s.pkg).put("d", s.dur).put("p", pa)
        .put("ti", s.title).put("bt", s.btn).put("hi", s.hint).put("bo", s.body)
}

private fun stepFromJson(s: JSONObject) = Step(
    s.getString("t"), s.optString("n"), s.optString("u"), s.optString("k"), s.optLong("d"), readPts(s.optJSONArray("p")),
    s.optString("ti"), s.optString("bt"), s.optString("hi"), s.optString("bo")
)

private fun stepsFrom(sa: JSONArray?): MutableList<Step> {
    val out = ArrayList<Step>()
    if (sa != null) for (j in 0 until sa.length()) out.add(stepFromJson(sa.getJSONObject(j)))
    return out
}

private fun stepsToJson(steps: List<Step>): JSONArray {
    val sa = JSONArray()
    for (s in steps) sa.put(stepToJson(s))
    return sa
}

fun describeStep(s: Step): String = when (s.type) {
    "music" -> "Музыка: " + s.name
    "stopmusic" -> "Остановить музыку"
    "app" -> "Открыть: " + s.name
    "gesture" -> if (s.pts.size < 2) "Нажатие (${(s.pts[0].first * 100).toInt()}%, ${(s.pts[0].second * 100).toInt()}%)" else {
        val dx = s.pts.last().first - s.pts[0].first
        val dy = s.pts.last().second - s.pts[0].second
        "Свайп " + if (abs(dy) >= abs(dx)) (if (dy < 0) "вверх" else "вниз") else (if (dx < 0) "влево" else "вправо")
    }
    "code" -> "Ввод кода: " + s.body
    "input" -> "Ввод текста: «" + s.title + "» [" + s.btn + "]"
    "banners" -> "Сообщения сверху: " + s.body.lines().filter { it.isNotBlank() }.joinToString(" → ")
    "wait" -> "Пауза " + (s.dur / 100) / 10.0 + " с"
    else -> s.type
}

object Scenarios {
    private fun prefs(c: Context) = c.getSharedPreferences("voice_scn", Context.MODE_PRIVATE)

    fun load(c: Context): MutableList<Scenario> {
        val out = ArrayList<Scenario>()
        try {
            val arr = JSONArray(prefs(c).getString("list", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Scenario(o.getString("id"), o.getString("phrase"), stepsFrom(o.getJSONArray("steps"))))
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun save(c: Context, l: List<Scenario>) {
        val arr = JSONArray()
        for (sc in l) arr.put(JSONObject().put("id", sc.id).put("phrase", sc.phrase).put("steps", stepsToJson(sc.steps)))
        prefs(c).edit().putString("list", arr.toString()).apply()
    }

    /** Разбор результата записи касания из GestureRecordActivity. */
    fun gesture(json: String): Step {
        val o = JSONObject(json)
        return Step("gesture", dur = o.getLong("d"), pts = readPts(o.getJSONArray("p")))
    }

    fun describe(s: Step): String = describeStep(s)
}

object CustomApps {
    private fun prefs(c: Context) = c.getSharedPreferences("custom_apps", Context.MODE_PRIVATE)

    fun load(c: Context): MutableList<CustomApp> {
        val out = ArrayList<CustomApp>()
        try {
            val arr = JSONArray(prefs(c).getString("list", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(CustomApp(o.getString("id"), o.getString("name"), o.optString("emoji", "🚀"),
                    o.optInt("color", 0xFF0A84FF.toInt()), stepsFrom(o.optJSONArray("steps"))))
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun save(c: Context, l: List<CustomApp>) {
        val arr = JSONArray()
        for (a in l) arr.put(JSONObject().put("id", a.id).put("name", a.name).put("emoji", a.emoji).put("color", a.color)
            .put("steps", stepsToJson(a.steps)))
        prefs(c).edit().putString("list", arr.toString()).apply()
    }

    fun get(c: Context, id: String) = load(c).firstOrNull { it.id == id }
}

/** Выполняет сценарий шаг за шагом. */
object ScenarioRunner {
    private val h = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null

    private class Run(val c: Context, val steps: List<Step>, val title: String) { var text = "" }

    fun toast(c: Context, m: String) { h.post { Toast.makeText(c, m, Toast.LENGTH_SHORT).show() } }

    fun run(c: Context, sc: Scenario) = run(c, sc.steps, "iOS 18")

    fun run(c: Context, steps: List<Step>, title: String) { step(Run(c.applicationContext, steps.toList(), title), 0) }

    fun stopMusic() {
        try { player?.stop() } catch (e: Exception) {}
        try { player?.release() } catch (e: Exception) {}
        player = null
    }

    private fun play(c: Context, uri: String) {
        stopMusic()
        val mp = MediaPlayer()
        mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        mp.setDataSource(c, Uri.parse(uri))
        mp.setOnPreparedListener { it.start() }
        mp.setOnCompletionListener { it.release(); if (player === it) player = null }
        mp.prepareAsync()
        player = mp
    }

    private fun step(r: Run, i: Int) {
        if (i >= r.steps.size) return
        val s = r.steps[i]
        val c = r.c
        var wait = 300L
        try {
            when (s.type) {
                "music" -> play(c, s.uri)
                "stopmusic" -> stopMusic()
                "app" -> {
                    val it = c.packageManager.getLaunchIntentForPackage(s.pkg)
                    if (it != null) c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    wait = 1700L
                }
                "gesture" -> {
                    if (!GestureService.perform(s)) toast(c, "Включи «Службу касаний iOS 18» в разделе «Голосовые активации»")
                    wait = s.dur.coerceIn(50L, 5000L) + 400L
                }
                "code", "input" -> {
                    // Ждём ответа пользователя, потом идём дальше. «Отмена» прерывает сценарий.
                    Prompt.start(c, s) { ok, text ->
                        if (ok) {
                            if (s.type == "input") r.text = text
                            h.postDelayed({ step(r, i + 1) }, 250L)
                        }
                    }
                    return
                }
                "banners" -> {
                    val msgs = s.body.lines().map { it.replace("{text}", r.text).trim() }.filter { it.isNotEmpty() }
                    val gap = if (s.dur <= 0) 1200L else s.dur.coerceIn(400L, 10000L)
                    msgs.forEachIndexed { k, m -> h.postDelayed({ Banner.show(c, r.title, m, gap) }, k * gap) }
                    wait = msgs.size * gap + 300L
                }
                "wait" -> wait = s.dur.coerceIn(0L, 600000L)
            }
        } catch (e: Exception) {
            toast(c, "Не удалось выполнить действие")
        }
        h.postDelayed({ step(r, i + 1) }, wait)
    }
}
