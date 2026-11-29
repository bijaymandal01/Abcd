package com.example.nova

/** Turns spoken numbers ("seven thirty", "quarter past six", "ten minutes") into values. */
object NumberWords {

    data class Hm(val h: Int, val m: Int, val mer: String?)

    private val ones = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
        "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12,
        "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17,
        "eighteen" to 18, "nineteen" to 19
    )
    private val tens = mapOf("twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60)
    private val units = setOf("minute", "minutes", "min", "mins", "hour", "hours", "hr", "hrs", "second", "seconds", "sec", "secs")

    /** Returns (value, next index) or null. */
    fun parseNumber(t: List<String>, i: Int): Pair<Int, Int>? {
        val w = t.getOrNull(i) ?: return null
        w.toIntOrNull()?.let { return it to i + 1 }
        tens[w]?.let { base ->
            val o = t.getOrNull(i + 1)?.let { ones[it] }
            return if (o != null && o in 1..9) (base + o) to (i + 2) else base to (i + 1)
        }
        ones[w]?.let { return it to i + 1 }
        return null
    }

    private fun meridiem(t: List<String>): String? {
        if ("am" in t) return "am"
        if ("pm" in t) return "pm"
        if ("morning" in t) return "am"
        if (t.any { it == "evening" || it == "night" || it == "afternoon" || it == "tonight" }) return "pm"
        return null
    }

    fun parseTime(t: List<String>): Hm? {
        val mer = meridiem(t)
        if ("noon" in t) return Hm(12, 0, "pm")
        if ("midnight" in t) return Hm(12, 0, "am")
        var i = 0
        while (i < t.size) {
            val w = t[i]
            Regex("(\\d{1,2}):(\\d{2})").matchEntire(w)?.let {
                return Hm(it.groupValues[1].toInt(), it.groupValues[2].toInt(), mer)
            }
            if ((w == "half" || w == "quarter") && (t.getOrNull(i + 1) == "past" || t.getOrNull(i + 1) == "to")) {
                val n = parseNumber(t, i + 2)
                if (n != null && n.first in 1..12) {
                    return when {
                        w == "half" -> Hm(n.first, 30, mer)
                        t[i + 1] == "past" -> Hm(n.first, 15, mer)
                        else -> Hm(if (n.first == 1) 12 else n.first - 1, 45, mer)
                    }
                }
            }
            val n = parseNumber(t, i)
            if (n != null) {
                val h = n.first
                var j = n.second
                if (h in 0..23 && t.getOrNull(j) !in units) {
                    var m = 0
                    val nx = t.getOrNull(j)
                    if (nx == "oclock") {
                        j++
                    } else if (nx == "oh" || nx == "zero") {
                        val z = parseNumber(t, j + 1)
                        if (z != null && z.first in 0..9) m = z.first
                    } else {
                        val mm = parseNumber(t, j)
                        if (mm != null && mm.first in 10..59) m = mm.first
                    }
                    return Hm(h, m, mer)
                }
                i = n.second
                continue
            }
            i++
        }
        return null
    }

    /** "ten minutes", "an hour", "one hour thirty minutes", "half an hour" -> seconds */
    fun parseDuration(t: List<String>): Int? {
        var total = 0
        var found = false
        var i = 0
        while (i < t.size) {
            val w = t[i]
            if (w == "half" && (t.getOrNull(i + 1) == "an" || t.getOrNull(i + 1) == "a") &&
                t.getOrNull(i + 2)?.startsWith("hour") == true) {
                total += 1800; found = true; i += 3; continue
            }
            val pn = if (w == "a" || w == "an") 1 to (i + 1) else parseNumber(t, i)
            if (pn != null) {
                val unit = t.getOrNull(pn.second)
                val mult = when {
                    unit == null -> 0
                    unit.startsWith("hour") || unit == "hr" || unit == "hrs" -> 3600
                    unit.startsWith("min") -> 60
                    unit.startsWith("sec") -> 1
                    else -> 0
                }
                if (mult > 0) { total += pn.first * mult; found = true; i = pn.second + 1; continue }
            }
            i++
        }
        return if (found && total > 0) total else null
    }
}
