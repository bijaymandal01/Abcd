package com.example.nova

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class AssistantService : Service(), VoiceEngine.Callback {

    companion object {
        @Volatile var instance: AssistantService? = null
    }

    private enum class Mode { WAKE, COMMAND }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var voice: VoiceEngine
    private lateinit var actions: Actions
    private lateinit var apps: AppFinder
    private lateinit var capabilityRegistry: com.example.nova.core.CapabilityRegistry
    private var tts: TextToSpeech? = null
    private var pending: ((String) -> Unit)? = null
    private var nextAfter = Mode.WAKE
    private var running = true

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onCreate() {
        super.onCreate()
        instance = this
        actions = Actions(this)
        apps = AppFinder(this)
        capabilityRegistry = com.example.nova.core.AndroidCapabilityFactory.createRegistry(this)
        startAsForeground()
        thread { apps.refresh() }
        val f = IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply {
            addAction(Intent.ACTION_PACKAGE_REMOVED); addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(pkgReceiver, f, Context.RECEIVER_EXPORTED)
        else registerReceiver(pkgReceiver, f)

        voice = VoiceEngine(this, this)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("en", "IN")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { main.post { resume() } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) { main.post { resume() } }
                })
            }
            voice.init()
        }
    }

    override fun onDestroy() {
        running = false
        instance = null
        main.removeCallbacksAndMessages(null)
        try { unregisterReceiver(pkgReceiver) } catch (_: Exception) {}
        voice.release()
        tts?.shutdown()
        super.onDestroy()
    }

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { thread { apps.refresh() } }
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("nova", "Nova listening", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "nova")
            .setContentTitle("Nova is listening")
            .setContentText("Say \"Hey Nova\" then your command")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(1, n)
    }

    // ---------- VoiceEngine callbacks ----------

    override fun onReady() { say("Nova is ready.") }
    override fun onWake() { beep(); voice.listenForCommand() }
    override fun onSpeech(text: String) { handleText(text) }
    override fun onCommandTimeout() { pending = null; voice.listenForWake() }
    override fun onError(msg: String) {
        Log.e("Nova", msg)
        main.postDelayed({ if (running) voice.listenForWake() }, 3000)
    }

    // ---------- speaking ----------

    private fun say(msg: String, expectReply: Boolean = false) {
        voice.stop()
        nextAfter = if (expectReply) Mode.COMMAND else Mode.WAKE
        val t = tts
        if (t == null) { resume(); return }
        t.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "u${System.nanoTime()}")
    }

    private fun resume() {
        if (!running) return
        if (nextAfter == Mode.COMMAND) voice.listenForCommand() else voice.listenForWake()
    }

    private fun ask(question: String, handler: (String) -> Unit) {
        pending = handler
        say(question, true)
    }

    private fun beep() {
        try { ToneGenerator(AudioManager.STREAM_MUSIC, 80).startTone(ToneGenerator.TONE_PROP_BEEP, 150) } catch (_: Exception) {}
    }

    // ---------- brain ----------

    /** Also used by the typed-command box in the app. */
    fun handleText(raw: String) {
        main.post {
            voice.stop()
            val p = pending
            if (p != null) { pending = null; p(CommandParser.normalize(raw)); return@post }
            val plan = com.example.nova.core.TaskPlanner.plan(raw)
            if (plan != null) {
                runPlan(plan)
            } else {
                execute(CommandParser.parse(raw))
            }
        }
    }

    private fun runPlan(plan: com.example.nova.core.TaskPlan) {
        val coordinator = com.example.nova.core.TaskCoordinator(capabilityRegistry)
        val runner = com.example.nova.core.TaskRunner(coordinator) { step ->
            // Planner currently only emits non-sensitive actions; confirmation-required
            // steps are declined until a proper spoken confirmation flow is wired.
            !step.requiresConfirmation
        }
        val job = suspend { runner.run(plan) }
        job.startCoroutine(object : Continuation<com.example.nova.core.TaskProgress> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(result: Result<com.example.nova.core.TaskProgress>) {
                main.post {
                    val progress = result.getOrNull()
                    if (progress == null) say("The multi-step task failed.")
                    else say(progress.detail ?: when (progress.state) {
                        com.example.nova.core.TaskState.SUCCEEDED -> "All steps completed."
                        com.example.nova.core.TaskState.CANCELLED -> "Task cancelled."
                        else -> "Task stopped at ${progress.state.name.lowercase().replace('_', ' ')}."
                    })
                }
            }
        })
    }

    private fun execute(cmd: Cmd) {
        when (cmd) {
            is Cmd.OpenApp -> openApp(cmd.name)
            is Cmd.Alarm -> alarm(cmd)
            Cmd.AskAlarmTime -> ask("What time should I set the alarm for?") { r ->
                val hm = NumberWords.parseTime(r.split(" "))
                if (hm == null) say("Sorry, I didn't get the time.") else alarm(Cmd.Alarm(hm.h, hm.m, hm.mer))
            }
            is Cmd.Timer -> say(if (actions.setTimer(cmd.seconds)) "Timer set for ${spoken(cmd.seconds)}." else "I couldn't set the timer.")
            Cmd.AskTimerLength -> ask("For how long?") { r ->
                val s = NumberWords.parseDuration(r.split(" "))
                if (s == null) say("Sorry, I didn't get that.")
                else say(if (actions.setTimer(s)) "Timer set for ${spoken(s)}." else "I couldn't set the timer.")
            }
            is Cmd.Call -> withContact(cmd.name, { "Call ${it.name}? Say yes or no." }) { c ->
                actions.call(c.number); say("Calling ${c.name}.")
            }
            is Cmd.Message -> messageWorkflow(cmd.contact, cmd.text)
            is Cmd.Play -> { actions.youtube(cmd.query); say("Playing ${cmd.query} on YouTube.") }
            is Cmd.Search -> { actions.search(cmd.query); say("Searching for ${cmd.query}.") }
            is Cmd.OnlineQuery -> onlineWorkflow(cmd)
            is Cmd.Navigate -> { actions.navigate(cmd.place); say("Starting navigation to ${cmd.place}.") }
            is Cmd.Torch -> invokeCapability("system.torch", mapOf("on" to cmd.on.toString()))
            is Cmd.Volume -> invokeCapability("system.volume", mapOf("direction" to when (cmd.dir) { 1 -> "up"; -1 -> "down"; else -> "mute" }))
            Cmd.Time -> say("It's " + SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()))
            Cmd.Date -> say("Today is " + SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date()))
            Cmd.Battery -> invokeCapability("system.battery", emptyMap())
            is Cmd.OpenSettings -> {
                actions.openSettings(cmd.which)
                say("Opening ${cmd.which} settings. Android doesn't let apps switch it on or off, so you tap it.")
            }
            Cmd.ShowAlarms -> { actions.showAlarms(); say("Opening your alarms.") }
            Cmd.Cancel -> say("Okay.")
            is Cmd.Unknown -> say("Sorry, I didn't understand ${cmd.heard}.")
        }
    }

    private fun onlineWorkflow(cmd: Cmd.OnlineQuery) {
        ask("This task needs Internet access. Should I proceed? Say yes or no.") { response ->
            if (!isYes(response)) { say("Online task cancelled."); return@ask }
            say("Starting the online task.")
            thread {
                val result = try {
                    when (cmd.mode) {
                        "weather_tomorrow" -> OnlineAssistant.weather(cmd.query, tomorrow = true)
                        "weather" -> OnlineAssistant.weather(cmd.query)
                        "page" -> OnlineAssistant.readPage(cmd.query)
                        "news" -> OnlineAssistant.search("latest news ${cmd.query}")
                        else -> OnlineAssistant.search(cmd.query)
                    }
                } catch (e: Exception) {
                    "I couldn't complete the online request. Check your connection and try again."
                }
                main.post { say(result) }
            }
        }
    }

    /** Execute a registered system capability and speak its returned outcome. */
    private fun invokeCapability(id: String, args: Map<String, String>) {
        val executor = capabilityRegistry.executorFor(id)
        if (executor == null) { say("That capability is not available."); return }
        val invocation = suspend { executor.execute(args) }
        invocation.startCoroutine(object : Continuation<com.example.nova.core.CapabilityResult> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(result: Result<com.example.nova.core.CapabilityResult>) {
                main.post { say(result.getOrNull()?.message ?: "The action failed.") }
            }
        })
    }

    // ---------- apps ----------

    private fun openApp(name: String) {
        if (actions.openDefault(name)) { say("Opening $name."); return }
        val r = apps.rank(name)
        if (r.isEmpty() || r[0].second < 0.55) { say("I couldn't find an app called $name."); return }
        val top = r[0]
        val second = r.getOrNull(1)
        when {
            top.second >= 0.85 && (second == null || top.second - second.second >= 0.08) -> launchApp(top.first)
            second != null && second.second >= 0.6 && top.second - second.second < 0.08 ->
                ask("Do you mean ${top.first.label} or ${second.first.label}?") { rr ->
                    val a = Fuzzy.score(rr, top.first.label)
                    val b = Fuzzy.score(rr, second.first.label)
                    when {
                        rr.contains("first") -> launchApp(top.first)
                        rr.contains("second") -> launchApp(second.first)
                        maxOf(a, b) < 0.6 -> say("Okay, cancelled.")
                        else -> launchApp(if (a >= b) top.first else second.first)
                    }
                }
            else -> ask("Do you mean ${top.first.label}? Say yes or no.") { rr ->
                if (isYes(rr)) launchApp(top.first) else say("Okay.")
            }
        }
    }

    private fun launchApp(a: AppInfo) {
        // App launches now flow through the capability registry, the first integration
        // point between the legacy voice pipeline and Nova's new execution layer.
        val executor = capabilityRegistry.executorFor("app.launch")
        if (executor == null) {
            say(if (actions.openPackage(a.pkg)) "Opening ${a.label}." else "I couldn't open ${a.label}.")
            return
        }
        val invocation = suspend { executor.execute(mapOf("app" to a.label)) }
        invocation.startCoroutine(object : Continuation<com.example.nova.core.CapabilityResult> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(result: Result<com.example.nova.core.CapabilityResult>) {
                main.post {
                    val outcome = result.getOrNull()
                    say(outcome?.message ?: "I couldn't open ${a.label}.")
                }
            }
        })
    }

    // ---------- alarms ----------

    private fun alarm(c: Cmd.Alarm) {
        if (c.mer == null && c.hour in 1..12) {
            ask("Is that ${c.hour}:${"%02d".format(c.minute)} AM or PM?") { r ->
                val mer = when {
                    Regex("\\b(am|morning)\\b").containsMatchIn(r) -> "am"
                    Regex("\\b(pm|evening|night|afternoon)\\b").containsMatchIn(r) -> "pm"
                    else -> null
                }
                if (mer == null) say("Sorry, cancelled.") else alarm(c.copy(mer = mer))
            }
            return
        }
        val h24 = when {
            c.mer == "pm" && c.hour < 12 -> c.hour + 12
            c.mer == "am" && c.hour == 12 -> 0
            else -> c.hour
        }
        if (h24 !in 0..23 || c.minute !in 0..59) { say("That time doesn't look right."); return }
        val label = "%d:%02d %s".format(if (h24 % 12 == 0) 12 else h24 % 12, c.minute, if (h24 < 12) "AM" else "PM")
        ask("Set an alarm for $label? Say yes or no.") { r ->
            if (isYes(r)) say(if (actions.setAlarm(h24, c.minute)) "Alarm set for $label." else "I couldn't set the alarm.")
            else say("Okay, not set.")
        }
    }

    private fun spoken(sec: Int): String {
        val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
        return listOfNotNull(
            if (h > 0) "$h hour${if (h > 1) "s" else ""}" else null,
            if (m > 0) "$m minute${if (m > 1) "s" else ""}" else null,
            if (s > 0) "$s second${if (s > 1) "s" else ""}" else null
        ).joinToString(" ")
    }

    // ---------- contacts (always confirmed before calling or messaging) ----------

    private fun messageWorkflow(spokenName: String, text: String) {
        resolveMessageContact(spokenName, text)
    }

    private fun resolveMessageContact(spokenName: String, text: String) {
        val all = try { actions.contacts() } catch (e: SecurityException) { say("I need contacts permission to search."); return }
        val matches = ContactResolver.rank(spokenName, all)
        if (matches.isEmpty()) { say("I couldn't find $spokenName in your contacts."); return }
        val selected = ContactResolver.unique(matches)
        if (selected != null) {
            messageConfirm(selected.contact, text)
            return
        }
        val options = matches.mapIndexed { i, m -> "${i + 1}: ${m.contact.name}" }.joinToString("; ")
        ask("I found multiple matches: $options. Which contact?") { reply ->
            val chosen = ContactResolver.resolveSpokenChoice(reply, matches)
            if (chosen == null) say("I couldn't identify the contact. No message was opened.") else messageConfirm(chosen, text)
        }
    }

    private fun messageConfirm(contact: Contact, text: String) {
        ask("Searching contacts... Found ${contact.name}. Writing your message: $text. Shall I open WhatsApp and attempt to send it? Say yes or no.") { reply ->
            if (!isYes(reply)) { say("Cancelled. I did not open or send the message."); return@ask }
            say("Opening WhatsApp for ${contact.name} and preparing your message.")
            val opened = actions.whatsapp(contact.number, text)
            say(if (opened) "The message draft was prepared. I attempted a guarded Send action, but I cannot verify delivery." else "I couldn't complete the WhatsApp action. The message may not have been sent. Please check WhatsApp.")
        }
    }

    private fun withContact(spokenName: String, prompt: (Contact) -> String, then: (Contact) -> Unit) {
        val all = try { actions.contacts() } catch (e: SecurityException) { say("I need contacts permission."); return }
        val matches = ContactResolver.rank(spokenName, all)
        if (matches.isEmpty()) { say("I couldn't find $spokenName in your contacts."); return }

        val selected = ContactResolver.unique(matches)
        if (selected != null) {
            ask(prompt(selected.contact)) { r -> if (isYes(r)) then(selected.contact) else say("Okay, cancelled.") }
            return
        }

        val options = matches.mapIndexed { i, m -> "${i + 1}: ${m.contact.name}" }.joinToString("; ")
        ask("I found multiple matching contacts: $options. Which one?") { reply ->
            val chosen = ContactResolver.resolveSpokenChoice(reply, matches)
            if (chosen == null) {
                say("I couldn't identify the contact. Please say the full name.")
            } else {
                ask(prompt(chosen)) { confirmation -> if (isYes(confirmation)) then(chosen) else say("Okay, cancelled.") }
            }
        }
    }
}
