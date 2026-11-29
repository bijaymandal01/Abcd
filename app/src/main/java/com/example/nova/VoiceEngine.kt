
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
import kotlin.concurrent.thread

/** Offline speech: wake-word recognition and free-form command recognition. */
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

    @Volatile private var session = 0
    @Volatile private var ready = false
    @Volatile private var initializing = false

    fun init() {
        if (ready || initializing) return
        initializing = true

        thread(name = "NovaVoiceInit") {
            try {
                val dir = ModelInstaller.ensure(ctx)
                val m = Model(dir.absolutePath)

                val wake = Recognizer(
                    m,
                    16000.0f,
                    "[\"hey nova\", \"hello nova\", \"ok nova\", \"nova\", \"[unk]\"]"
                )
                val command = Recognizer(m, 16000.0f)

                model = m
                wakeRec = wake
                cmdRec = command
                ready = true
                initializing = false

                main.post {
                    cb.onReady()
                }
            } catch (e: Throwable) {
                initializing = false
                ready = false

                main.post {
                    cb.onError(
                        "Speech initialization failed: " +
                            (e.message ?: e.javaClass.simpleName)
                    )
                }
            }
        }
    }

    fun listenForWake() = start(true, 0)

    fun listenForCommand(timeoutMs: Int = 7000) =
        start(false, timeoutMs)

    fun stop() {
        session++

        val oldService = service
        service = null

        try {
            oldService?.stop()
        } catch (_: Throwable) {
        }

        try {
            oldService?.shutdown()
        } catch (_: Throwable) {
        }
    }

    fun release() {
        stop()

        try {
            wakeRec?.close()
        } catch (_: Throwable) {
        }

        try {
            cmdRec?.close()
        } catch (_: Throwable) {
        }

        try {
            model?.close()
        } catch (_: Throwable) {
        }

        wakeRec = null
        cmdRec = null
        model = null
        ready = false
        initializing = false
    }

    private fun start(wake: Boolean, timeoutMs: Int) {
        if (!ready) {
            cb.onError("Voice engine is not ready. Speech model initialization is incomplete.")
            return
        }

        stop()

        val rec = if (wake) wakeRec else cmdRec

        if (rec == null) {
            cb.onError("Speech recognizer is unavailable.")
            return
        }

        try {
            rec.reset()
        } catch (e: Throwable) {
            cb.onError("Could not reset speech recognizer: ${e.message}")
            return
        }

        val id = session
        var handled = false

        try {
            val speechService = SpeechService(rec, 16000.0f)
            service = speechService

            val listener = object : RecognitionListener {

                private fun handle(hyp: String?, key: String) {
                    if (handled || id != session || hyp == null) return

                    val text = try {
                        JSONObject(hyp).optString(key)
                    } catch (_: Exception) {
                        ""
                    }

                    if (text.isBlank()) return

                    if (wake) {
                        if (text.contains("nova", ignoreCase = true)) {
                            handled = true
                            stop()
                            cb.onWake()
                        }
                    } else if (key != "partial") {
                        handled = true
                        stop()
                        cb.onSpeech(text)
                    }
                }

                override fun onPartialResult(h: String?) {
                    if (wake) handle(h, "partial")
                }

                override fun onResult(h: String?) {
                    handle(h, "text")
                }

                override fun onFinalResult(h: String?) {
                    handle(h, "text")
                }

                override fun onError(e: Exception?) {
                    if (id == session) {
                        cb.onError(
                            "Microphone recognition error: " +
                                (e?.message ?: "Unknown error")
                        )
                    }
                }

                override fun onTimeout() {
                    if (id == session && !handled) {
                        handled = true
                        stop()
                        cb.onCommandTimeout()
                    }
                }
            }

            if (wake) {
                speechService.startListening(listener)
            } else {
                speechService.startListening(listener, timeoutMs)
            }

        } catch (e: Throwable) {
            if (id == session) {
                service = null
                cb.onError(
                    "Could not start microphone: " +
                        (e.message ?: e.javaClass.simpleName)
                )
            }
        }
    }
}

/** Copies the Vosk model from assets/model to internal storage safely. */
object ModelInstaller {

    fun ensure(ctx: Context): File {
        val out = File(ctx.filesDir, "vosk-model")
        val marker = File(out, ".ok")

        // Reuse the installed model only if essential files still exist.
        if (marker.isFile && isValidModel(out)) {
            return out
        }

        // Check the packaged model before attempting installation.
        if (!hasAsset(ctx.assets, "model/am/final.mdl") ||
            !hasAsset(ctx.assets, "model/conf/mfcc.conf")
        ) {
            throw IllegalStateException(
                "Vosk model is missing or incomplete in the APK. " +
                    "Expected assets/model/am/final.mdl and " +
                    "assets/model/conf/mfcc.conf."
            )
        }

        // Remove any incomplete previous installation.
        if (out.exists() && !out.deleteRecursively()) {
            throw IllegalStateException(
                "Could not remove the incomplete speech model."
            )
        }

        if (!out.mkdirs() && !out.isDirectory) {
            throw IllegalStateException(
                "Could not create the speech model directory."
            )
        }

        try {
            copy(ctx.assets, "model", out)

            // Never mark the installation complete before validation.
            if (!isValidModel(out)) {
                throw IllegalStateException(
                    "Speech model copy finished, but essential model files are missing."
                )
            }

            marker.writeText("ok")

            return out

        } catch (e: Exception) {
            out.deleteRecursively()

            throw IllegalStateException(
                "Could not install the offline speech model: ${e.message}",
                e
            )
        }
    }

    private fun isValidModel(dir: File): Boolean {
        return File(dir, "am/final.mdl").isFile &&
            File(dir, "conf/mfcc.conf").isFile
    }

    private fun hasAsset(am: AssetManager, path: String): Boolean {
        return try {
            am.open(path).use { true }
        } catch (_: Exception) {
            false
        }
    }

    private fun copy(
        am: AssetManager,
        path: String,
        dest: File
    ) {
        val children = am.list(path) ?: emptyArray()

        if (children.isEmpty()) {
            dest.parentFile?.let {
                if (!it.exists() && !it.mkdirs()) {
                    throw IllegalStateException(
                        "Could not create directory: ${it.absolutePath}"
                    )
                }
            }

            am.open(path).use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        } else {
            if (!dest.exists() && !dest.mkdirs()) {
                throw IllegalStateException(
                    "Could not create directory: ${dest.absolutePath}"
                )
            }

            for (child in children) {
                copy(
                    am,
                    "$path/$child",
                    File(dest, child)
                )
            }
        }
    }
}
