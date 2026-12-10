package com.no_cap.telegram

private val PUBLIC_USERNAME = Regex("^[A-Za-z0-9_]{4,32}$")
private const val TME = "https://t.me/"

const val PUBLIC_NAME_INVALID = "Use 4 to 32 letters, numbers, or underscores."
const val NOT_A_CHANNEL = "That's a user or a bot, not a channel."
const val NO_SUCH_CHANNEL = "No public channel with that name."
const val CHANNEL_LOOKUP_FAILED = "Telegram couldn't look up that name."

/**
 * The public name inside [raw]: strips a leading `@` and a `https://t.me/` prefix.
 * Fails unless what remains is 4–32 characters of letters, digits, or underscores.
 */
fun cleanPublicUsername(raw: String): Result<String> {
    var text = raw.trim()
    if (text.length >= TME.length && text.regionMatches(0, TME, 0, TME.length, ignoreCase = true)) {
        text = text.substring(TME.length)
    }
    if (text.startsWith("@")) text = text.substring(1)
    text = text.substringBefore('/').substringBefore('?').trim()
    if (!PUBLIC_USERNAME.matches(text)) return Result.failure(IllegalArgumentException(PUBLIC_NAME_INVALID))
    return Result.success(text)
}
