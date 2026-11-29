package com.example.nova

/** Sound-alike matching, so "dual lingo" finds "Duolingo" and "what's up" finds "WhatsApp". */
object Fuzzy {

    fun collapse(s: String) = s.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

    /** Consonant skeleton: duolingo, dualingo, "do lingo" all become "dlng". */
    fun skeleton(s: String): String {
        var t = s.lowercase().replace(Regex("[^a-z]"), "")
        t = t.replace("ph", "f").replace("ck", "k").replace("sh", "s").replace("ch", "k")
            .replace("kn", "n").replace("wh", "w").replace("x", "ks").replace("q", "k")
            .replace("c", "k").replace("z", "s").replace("v", "w")
        if (t.isEmpty()) return t
        val sb = StringBuilder().append(t[0])
        for (i in 1 until t.length) {
            val c = t[i]
            if (c !in "aeiouy" && c != sb.last()) sb.append(c)
        }
        return sb.toString()
    }

    fun lev(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val tmp = dp[j]
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return dp[b.length]
    }

    private fun sim(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        return 1.0 - lev(a, b).toDouble() / maxOf(a.length, b.length)
    }

    /** 0.0 .. 1.0 */
    fun score(spoken: String, candidate: String): Double {
        val a = collapse(spoken)
        val b = collapse(candidate)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        var best = sim(a, b)
        val sa = skeleton(spoken)
        val sb = skeleton(candidate)
        if (sa.length >= 3 && sa == sb) best = maxOf(best, 0.88)
        else if (sa.length >= 3 && sb.length >= 3) best = maxOf(best, sim(sa, sb) * 0.9)
        // spoken word equals one word of the label ("maps" -> "Google Maps")
        for (w in candidate.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }) {
            if (w == a) best = maxOf(best, 0.9)
            else if (sa.length >= 3 && sa == skeleton(w)) best = maxOf(best, 0.8)
        }
        if (a.length >= 4 && (b.startsWith(a) || a.startsWith(b))) best = maxOf(best, 0.8)
        return best
    }
}
