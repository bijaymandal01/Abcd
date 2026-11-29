package com.example.nova

/** Local-only contact matching and ambiguity handling helpers. */
object ContactResolver {
    data class Match(val contact: Contact, val score: Double)

    fun rank(spokenName: String, contacts: List<Contact>, threshold: Double = 0.60): List<Match> =
        contacts.asSequence()
            .distinctBy { it.name.trim().lowercase() + "|" + it.number.filter(Char::isDigit) }
            .map { Match(it, Fuzzy.score(spokenName, it.name)) }
            .filter { it.score >= threshold }
            .sortedByDescending { it.score }
            .take(5)
            .toList()

    /** Returns a selected match only when the name is sufficiently distinct. */
    fun unique(matches: List<Match>, margin: Double = 0.08): Match? {
        if (matches.isEmpty()) return null
        if (matches.size == 1 || matches[0].score - matches[1].score >= margin) return matches[0]
        return null
    }

    fun resolveSpokenChoice(choice: String, matches: List<Match>): Contact? {
        val normalized = choice.trim().lowercase()
        if (normalized == "first" || normalized == "1") return matches.getOrNull(0)?.contact
        if (normalized == "second" || normalized == "2") return matches.getOrNull(1)?.contact
        if (normalized == "third" || normalized == "3") return matches.getOrNull(2)?.contact
        if (normalized == "fourth" || normalized == "4") return matches.getOrNull(3)?.contact
        if (normalized == "fifth" || normalized == "5") return matches.getOrNull(4)?.contact
        val ranked = matches.map { it to Fuzzy.score(choice, it.contact.name) }.sortedByDescending { it.second }
        if (ranked.isEmpty() || ranked[0].second < 0.60) return null
        if (ranked.size > 1 && ranked[0].second - ranked[1].second < 0.08) return null
        return ranked[0].first.contact
    }
}
