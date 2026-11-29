package com.example.nova

import android.content.Context
import android.content.res.AssetManager
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

/** Offline speech: a tiny wake-word recognizer ("hey nova") and a free-form command recognizer. */
class VoiceEngine(private val ctx: Context, private val cb: Callback) {

    interface Callback {
        fun onReady()
        fun onWake()
        fun onSpeech(text: String)
        fun onCommandTimeout()
        fun onError(msg: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private var model: Model? = null
    private var wakeRec: Recognizer? = null
    private var cmdRec: Recognizer? = null
    private var service: SpeechService? = null
    private var session = 0
    private var ready = false

    fun init() {
        thread {
            try {
                val dir = ModelInstaller.ensure(ctx)
                val m = Model(dir.absolutePath)
                model = m
                wakeRec = Recognizer(m, 16000.0f, "[\"hey nova\", \"hello nova\", \"ok nova\", \"nova\", \"[unk]\"]")
                cmdRec = Recognizer(m, 16000.0f)
                main.post { ready = true; cb.onReady() }
            } catch (e: Throwable) {
                main.post { cb.onError(e.message ?: "Could not load the speech model") }
            }
        }
    }

    fun listenForWake() = start(true, 0)
    fun listenForCommand(timeoutMs: Int = 7000) = start(false, timeoutMs)

    fun stop() {
        session++
        service?.let {
            try { it.stop() } catch (_: Throwable) {}
            try { it.shutdown() } catch (_: Throwable) {}
        }
        service = null
    }

    fun release() {
        stop()
        try { wakeRec?.close() } catch (_: Throwable) {}
        try { cmdRec?.close() } catch (_: Throwable) {}
        try { model?.close() } catch (_: Throwable) {}
        ready = false
    }

    private fun start(wake: Boolean, timeoutMs: Int) {
        if (!ready) return
        stop()
        val rec = (if (wake) wakeRec else cmdRec) ?: return
        try { rec.reset() } catch (_: Throwable) {}
        val id = ++session
        var handled = false
        try {
            val s = SpeechService(rec, 16000.0f)
            service = s
            val listener = object : RecognitionListener {
                private fun handle(hyp: String?, key: String) {
                    if (handled || id != session || hyp == null) return
                    val text = try { JSONObject(hyp).optString(key) } catch (e: Exception) { "" }
                    if (text.isBlank()) return
                    if (wake) {
                        if (text.contains("nova")) { handled = true; stop(); cb.onWake() }
                    } else if (key != "partial") {
                        handled = true; stop(); cb.onSpeech(text)
                    }
                }
                override fun onPartialResult(h: String?) { if (wake) handle(h, "partial") }
                override fun onResult(h: String?) = handle(h, "text")
                override fun onFinalResult(h: String?) = handle(h, "text")
                override fun onError(e: Exception?) { if (id == session) cb.onError(e?.message ?: "Microphone error") }
                override fun onTimeout() {
                    if (id == session && !handled) { handled = true; stop(); cb.onCommandTimeout() }
                }
            }
            if (wake) s.startListening(listener) else s.startListening(listener, timeoutMs)
        } catch (e: Throwable) {
            cb.onError(e.message ?: "Could not start the microphone")
        }
    }
}

/** Copies the Vosk model from assets/model to internal storage once (Vosk needs real files). */
object ModelInstaller {
    fun ensure(ctx: Context): File {
        val out = File(ctx.filesDir, "vosk-model")
        val marker = File(out, ".ok")
        if (marker.exists()) return out
        if (ctx.assets.list("model").isNullOrEmpty())
            throw IllegalStateException("Speech model missing. Put the Vosk model files in app/src/main/assets/model/")
        out.deleteRecursively()
        out.mkdirs()
        copy(ctx.assets, "model", out)
        marker.writeText("ok")
        return out
    }

    private fun copy(am: AssetManager, path: String, dest: File) {
        val kids = am.list(path) ?: emptyArray()
        if (kids.isEmpty()) {
            try {
                am.open(path).use { i -> dest.outputStream().use { o -> i.copyTo(o) } }
            } catch (e: IOException) { dest.mkdirs() }
        } else {
            dest.mkdirs()
            for (k in kids) copy(am, "$path/$k", File(dest, k))
        }
    }
}
