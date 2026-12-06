package com.ios18.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** Слушает микрофон и запускает сценарий, когда слышит его фразу. */
class VoiceService : Service() {
    companion object { @Volatile var running = false }

    private val h = Handler(Looper.getMainLooper())
    private var sr: SpeechRecognizer? = null
    private var stopped = false
    private var last = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("voice", "Голосовые команды", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 0, Intent(this, SettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "voice").setContentTitle("Голосовые активации").setContentText("Слушаю команды")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentIntent(pi).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(77, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(77, n)
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopped = false
        listen()
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        stopped = true
        h.removeCallbacksAndMessages(null)
        try { sr?.destroy() } catch (e: Exception) {}
        sr = null
        super.onDestroy()
    }

    private fun restart(d: Long) { if (!stopped) h.postDelayed({ listen() }, d) }

    private fun listen() {
        if (stopped) return
        try {
            sr?.destroy()
            val r = SpeechRecognizer.createSpeechRecognizer(this)
            r.setRecognitionListener(listener)
            sr = r
            r.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            )
        } catch (e: Exception) {
            restart(2000)
        }
    }

    private fun norm(s: String) = s.lowercase().replace('ё', 'е').trim()

    /** true, если сказанное совпало с фразой сценария и он запущен. */
    private fun handle(b: Bundle?): Boolean {
        val heard = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return false
        if (heard.isEmpty()) return false
        val now = System.currentTimeMillis()
        if (now - last < 3000) return false
        for (sc in Scenarios.load(this)) {
            val p = norm(sc.phrase)
            if (p.isEmpty()) continue
            if (heard.any { norm(it).contains(p) }) {
                last = now
                ScenarioRunner.run(this, sc)
                return true
            }
        }
        return false
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
        override fun onError(error: Int) {
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { stopSelf(); return }
            restart(if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) 150L else 1500L)
        }
        override fun onResults(results: Bundle?) { handle(results); restart(250L) }
        override fun onPartialResults(partialResults: Bundle?) {
            if (handle(partialResults)) { try { sr?.cancel() } catch (e: Exception) {}; restart(600L) }
        }
    }
}
