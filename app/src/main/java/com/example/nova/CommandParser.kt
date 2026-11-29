package com.example.nova

sealed class Cmd {
    data class OpenApp(val name: String) : Cmd()
    data class Alarm(val hour: Int, val minute: Int, val mer: String?) : Cmd()
    object AskAlarmTime : Cmd()
    data class Timer(val seconds: Int) : Cmd()
    object AskTimerLength : Cmd()
    data class Call(val name: String) : Cmd()
    data class Message(val contact: String, val text: String) : Cmd()
    data class Play(val query: String) : Cmd()
    data class Search(val query: String) : Cmd()
    data class OnlineQuery(val query: String, val mode: String = "search") : Cmd()
    data class Navigate(val place: String) : Cmd()
    data class Torch(val on: Boolean) : Cmd()
    data class Volume(val dir: Int) : Cmd()          // +1 up, -1 down, 0 mute
    object Time : Cmd()
    object Date : Cmd()
    object Battery : Cmd()
    data class OpenSettings(val which: String) : Cmd()
    object ShowAlarms : Cmd()
    object Cancel : Cmd()
    data class Unknown(val heard: String) : Cmd()
}

fun isYes(t: String) = Regex("\\b(yes|yeah|yep|yup|sure|ok|okay|correct|right|confirm|go ahead|do it)\\b").containsMatchIn(t)

object CommandParser {

    fun normalize(raw: String): String {
        var t = raw.lowercase().replace("'", "").replace(Regex("[^a-z0-9: ]"), " ")
            .replace(Regex("\\s+"), " ").trim()
        t = t.replace(Regex("\\ba m\\b"), "am").replace(Regex("\\bp m\\b"), "pm")
        t = t.replace(Regex("^(?:(?:hey |hi |ok |okay )?nova |please |can you |could you |would you |will you |i want to |i would like to |i need to |lets )+"), "")
        t = t.replace(Regex(" please$"), "")
        // "open whatsapp and send message ..." -> "send message ..."
        t = t.replace(Regex("^(?:open|launch|start) \\w+ and (?=(?:send|message|text|tell|call|play|search|set)\\b)"), "")
        return t
    }

    private fun tidy(s: String) = s.trim().replace(Regex("\\bi\\b"), "I").replace(Regex("\\bim\\b"), "I'm")
        .replaceFirstChar { it.uppercase() }

    private val MSG1 = Regex("""^(?:send |write )?(?:a |an )?(?:whatsapp |text )?(?:message|msg|text)(?: to)? (.+?) (?:saying|that|says|say) (.+)$""")
    private val MSG2 = Regex("""^(?:tell|inform|message|msg|text|whatsapp) (.+?) (?:that|saying|to say) (.+)$""")
    private val MSG3 = Regex("""^(?:message|msg|text|whatsapp) (\S+) (.+)$""")

    fun parse(raw: String): Cmd {
        // Preserve URL punctuation for webpage-reading commands; general voice normalization
        // removes punctuation and would otherwise corrupt domains and paths.
        val pageRaw = Regex("(?i)^(?:hey\\s+nova\\s+)?(?:read website|read|summarize|summary of)\\s+(.+)$").find(raw.trim())
        if (pageRaw != null) {
            val candidate = pageRaw.groupValues[1].trim().trimEnd('.', ',', '?')
            if (candidate.isNotBlank()) return Cmd.OnlineQuery(candidate, "page")
        }
        val t = normalize(raw)
        if (t.isEmpty()) return Cmd.Unknown("nothing")
        val tok = t.split(" ").filter { it.isNotEmpty() }
        fun has(p: String) = Regex(p).containsMatchIn(t)

        if (Regex("^(cancel|stop|never mind|nevermind|forget it)$").matches(t)) return Cmd.Cancel

        if (has("\\b(flashlight|flash light|torch)\\b"))
            return Cmd.Torch(!has("\\b(off|disable|close)\\b"))

        if (has("\\b(timer|countdown)\\b")) {
            if (has("\\b(open|show|cancel|stop|delete|dismiss)\\b")) return Cmd.ShowAlarms
            val s = NumberWords.parseDuration(tok)
            return if (s != null) Cmd.Timer(s) else Cmd.AskTimerLength
        }

        if (has("\\balarms?\\b|\\bwake me\\b")) {
            if (has("\\b(cancel|delete|remove|stop|turn off|show|open|list|see|check)\\b")) return Cmd.ShowAlarms
            val hm = NumberWords.parseTime(tok) ?: return Cmd.AskAlarmTime
            return Cmd.Alarm(hm.h, hm.m, hm.mer)
        }

        if (has("\\b(take|click|capture) (a |an )?(photo|picture|pic|selfie)\\b")) return Cmd.OpenApp("camera")

        if (has("\\bbattery\\b") && has("\\b(what|how|level|percent|percentage|charge|left|status)\\b")) return Cmd.Battery
        if (has("\\b(what time|time is it|current time|the time|time now)\\b")) return Cmd.Time
        if (has("\\b(todays date|what date|what day|the date|which day)\\b")) return Cmd.Date

        if (has("\\b(volume|louder|quieter|mute|silence)\\b")) {
            return when {
                has("\\b(mute|silence|silent)\\b") -> Cmd.Volume(0)
                has("\\b(up|increase|raise|louder|higher|max|maximum)\\b") -> Cmd.Volume(1)
                has("\\b(down|decrease|lower|quieter|reduce|less)\\b") -> Cmd.Volume(-1)
                else -> Cmd.Unknown(t)
            }
        }

        Regex("\\b(wifi|wi fi|bluetooth|airplane|hotspot|location|display)\\b").find(t)?.let {
            if (has("^(open|turn|switch|enable|disable|toggle|go to|show)\\b"))
                return Cmd.OpenSettings(it.value.replace(" ", ""))
        }

        Regex("^(?:call|phone|dial|ring) (.+)$").find(t)?.let { return Cmd.Call(it.groupValues[1]) }

        for (re in listOf(MSG1, MSG2)) {
            re.find(t)?.let { return Cmd.Message(it.groupValues[1], tidy(it.groupValues[2])) }
        }
        MSG3.find(t)?.let { return Cmd.Message(it.groupValues[1], tidy(it.groupValues[2])) }

        Regex("^(?:weather|forecast)(?: in| for)? (.+?)( tomorrow| today)?$").find(t)?.let { return Cmd.OnlineQuery(it.groupValues[1], if (it.groupValues[2].trim() == "tomorrow") "weather_tomorrow" else "weather") }
        Regex("^(?:news|latest news)(?: about| on| for)? (.+)$").find(t)?.let { return Cmd.OnlineQuery(it.groupValues[1], "news") }
        Regex("^(?:read|summarize|summary of|read website) (.+)$").find(t)?.let { return Cmd.OnlineQuery(it.groupValues[1], "page") }

        Regex("^(?:play|youtube|watch|listen to) (.+?)(?: on you ?tube)?$").find(t)?.let {
            return Cmd.Play(it.groupValues[1])
        }
        Regex("^(?:navigate|directions|route|drive)(?: to)? (.+)$").find(t)?.let {
            return Cmd.Navigate(it.groupValues[1])
        }
        Regex("^(?:search|google|look up|lookup)(?: for)? (.+)$").find(t)?.let { return Cmd.OnlineQuery(it.groupValues[1], "search") }
        if (has("^(who is|who was|what is|whats|how to|how do i|why) .+")) return Cmd.OnlineQuery(t, "search")

        Regex("^(?:open|launch|start|run|go to|show me|show|use) (.+)$").find(t)?.let {
            val name = it.groupValues[1]
                .replace(Regex("^(the |my |app |application )+"), "")
                .replace(Regex(" (app|application|please)$"), "").trim()
            if (name.isNotEmpty()) return Cmd.OpenApp(name)
        }
        return Cmd.Unknown(t)
    }
}
