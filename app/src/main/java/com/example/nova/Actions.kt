
/** Opens the correct WhatsApp chat with a prefilled message.
 * Does not send automatically during chat-preparation testing.
 */
fun whatsapp(number: String, text: String): Boolean {
    var digits = number.filter(Char::isDigit)

    // Normalize Indian mobile numbers.
    digits = when {
        digits.length == 10 -> "91$digits"
        digits.length == 12 && digits.startsWith("91") -> digits
        else -> return false
    }

    if (text.isBlank()) return false

    // Prevent duplicate attempts within 60 seconds.
    val fingerprint = digits + "|" + text.trim()
    val prefs = ctx.getSharedPreferences(
        "nova_message_guard",
        Context.MODE_PRIVATE
    )

    val previous = prefs.getString("fingerprint", null)
    val previousAt = prefs.getLong("attempt_at", 0L)

    if (previous == fingerprint &&
        System.currentTimeMillis() - previousAt < 60_000L
    ) {
        return false
    }

    val uri = Uri.Builder()
        .scheme("https")
        .authority("wa.me")
        .appendPath(digits)
        .appendQueryParameter("text", text)
        .build()

    return try {
        val intent = Intent(Intent.ACTION_VIEW, uri)
            .setPackage("com.whatsapp")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        ctx.startActivity(intent)

        prefs.edit()
            .putString("fingerprint", fingerprint)
            .putLong("attempt_at", System.currentTimeMillis())
            .apply()

        true
    } catch (e: Exception) {
        false
    }
}
