package com.example.nova

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Lightweight online retrieval. Invoke from a worker thread, never the UI thread. */
object OnlineAssistant {
    private fun get(url: String, maxChars: Int = 600_000): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "NovaOffline/1.0 (Android assistant)")
        try {
            val code = c.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return c.inputStream.bufferedReader().use { reader ->
                val out = StringBuilder()
                val buf = CharArray(8192)
                while (out.length < maxChars) {
                    val n = reader.read(buf, 0, minOf(buf.size, maxChars - out.length))
                    if (n < 0) break
                    out.append(buf, 0, n)
                }
                out.toString()
            }
        } finally { c.disconnect() }
    }

    fun search(query: String): String {
        val html = get("https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(query, "UTF-8"))
        // Search-result title anchors and snippets are commonly separate elements (snippet is often a DIV).
        val titleRegex = Regex("(?is)<a[^>]*class=[\\\"'][^\\\"']*result__a[^\\\"']*[\\\"'][^>]*>(.*?)</a>")
        val snippetRegex = Regex("(?is)class=[\\\"'][^\\\"']*result__snippet[^\\\"']*[\\\"'][^>]*>(.*?)</(?:a|div|span)>")
        val titles = titleRegex.findAll(html).toList()
        val results = titles.take(5).map { titleMatch ->
            val title = clean(titleMatch.groupValues[1])
            val start = titleMatch.range.last + 1
            val nextTitle = titles.firstOrNull { it.range.first > titleMatch.range.first + 1 }?.range?.first ?: minOf(html.length, start + 5000)
            val nearby = html.substring(start, nextTitle)
            val snippet = snippetRegex.find(nearby)?.groupValues?.get(1)?.let(::clean).orEmpty()
            if (snippet.isBlank()) title else "$title — $snippet"
        }.filter { it.isNotBlank() }
        return if (results.isEmpty()) "I couldn't extract readable search results. You can open a browser to view the search." else "Search results for $query:\n" + results.joinToString("\n")
    }

    fun readPage(url: String): String {
        val safe = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val parsed = URL(safe)
        if (parsed.protocol !in listOf("http", "https")) return "I can only read HTTP or HTTPS webpages."
        val html = get(safe)
        val text = clean(html.replace(Regex("(?is)<script.*?</script>|<style.*?</style>|<noscript.*?</noscript>"), " "))
        return "Readable text from $safe:\n" + text.take(1800)
    }

    fun weather(place: String, tomorrow: Boolean = false): String {
        val geo = get("https://geocoding-api.open-meteo.com/v1/search?name=" + URLEncoder.encode(place, "UTF-8") + "&count=1&language=en&format=json")
        val lat = Regex("\\\"latitude\\\"\\s*:\\s*(-?[0-9.]+)").find(geo)?.groupValues?.get(1) ?: return "I couldn't locate $place."
        val lon = Regex("\\\"longitude\\\"\\s*:\\s*(-?[0-9.]+)").find(geo)?.groupValues?.get(1) ?: return "I couldn't locate $place."
        val name = Regex("\\\"name\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"").find(geo)?.groupValues?.get(1) ?: place
        val data = get("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=2")
        val maxArr = Regex("\\\"temperature_2m_max\\\"\\s*:\\s*\\[([^]]+)\\]").find(data)?.groupValues?.get(1)?.split(',') ?: return "I couldn't read the temperature forecast."
        val minArr = Regex("\\\"temperature_2m_min\\\"\\s*:\\s*\\[([^]]+)\\]").find(data)?.groupValues?.get(1)?.split(',') ?: return "I couldn't read the temperature forecast."
        val codes = Regex("\\\"weather_code\\\"\\s*:\\s*\\[([^]]+)\\]").find(data)?.groupValues?.get(1)?.split(',')
        val idx = if (tomorrow) 1 else 0
        val max = maxArr.getOrNull(idx)?.trim() ?: "?"
        val min = minArr.getOrNull(idx)?.trim() ?: "?"
        val code = codes?.getOrNull(idx)?.trim()?.toIntOrNull()
        val dayLabel = if (tomorrow) "tomorrow" else "today"
        return "Weather for $name $dayLabel: high $max°C, low $min°C, ${weatherLabel(code)}. Data from Open-Meteo."
    }

    private fun weatherLabel(code: Int?) = when(code) { 0 -> "clear"; 1,2 -> "mostly clear or partly cloudy"; 3 -> "cloudy"; 45,48 -> "fog"; 51,53,55,56,57 -> "drizzle"; 61,63,65,66,67 -> "rain"; 71,73,75,77,85,86 -> "snow"; 80,81,82 -> "rain showers"; 95,96,99 -> "thunderstorms"; else -> "weather condition unavailable" }
    private fun clean(s: String): String = decodeEntities(s.replace(Regex("(?is)<[^>]+>"), " ")).replace(Regex("\\s+"), " ").trim()
    private fun decodeEntities(s: String) = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
}
