package com.no_cap.ui.telegram

import com.no_cap.data.api.ApiError
import com.no_cap.telegram.SourceState

const val CONNECT_CARD =
    "Grade your own groups. Connect Telegram: No Cap only reads the groups you pick. " +
        "It never sends anything, never marks anything read, and messages never leave this phone."

const val CODE_LEAD = "Telegram sent a code to your Telegram app"

const val FINISH_IN_TELEGRAM = "Finish this step in the Telegram app first"

const val PHONE_HINT = "Country code, then your number"

/** Release talks to Telegram's production servers. Debug stays on the test servers. */
fun telegramUseTestDc(debugBuild: Boolean): Boolean = debugBuild

fun connectedLine(firstName: String): String =
    if (firstName.isBlank()) "Telegram: connected. Disconnect" else "Telegram: connected as $firstName. Disconnect"

/** What the login screen shows. The phone number and the code are not part of it. */
sealed interface LoginScreen {
    data object Starting : LoginScreen
    data object Phone : LoginScreen
    data class Code(val how: String) : LoginScreen
    data class Password(val hint: String) : LoginScreen
    data object Ready : LoginScreen
    data class Finish(val message: String) : LoginScreen
    data object SignedOut : LoginScreen
    data class Failed(val message: String) : LoginScreen
}

fun toLoginScreen(state: SourceState): LoginScreen = when (state) {
    SourceState.Starting -> LoginScreen.Starting
    SourceState.NeedsPhone -> LoginScreen.Phone
    is SourceState.NeedsCode -> LoginScreen.Code(state.how)
    is SourceState.NeedsPassword -> LoginScreen.Password(state.hint)
    SourceState.Ready -> LoginScreen.Ready
    is SourceState.FinishInTelegram -> LoginScreen.Finish(FINISH_IN_TELEGRAM)
    SourceState.SignedOut -> LoginScreen.SignedOut
    is SourceState.Failed -> LoginScreen.Failed(plainTelegramError(state.reason))
}

fun failureText(error: Throwable): String = when (error) {
    is ApiError -> error.message ?: "Couldn't reach the server"
    else -> plainTelegramError(error.message ?: "")
}

/** Plain sentences for Telegram's login errors. A phone number in an unknown message is dropped. */
fun plainTelegramError(raw: String): String {
    val message = raw.trim()
    floodWaitMinutes(message)?.let { return "Telegram asks to wait $it minutes" }
    return when {
        message.contains("PHONE_CODE_INVALID") -> "Wrong code."
        message.contains("PHONE_CODE_EXPIRED") -> "That code has expired."
        message.contains("PHONE_CODE_EMPTY") -> "Enter the code Telegram sent."
        message.contains("PASSWORD_HASH_INVALID") -> "Wrong password."
        message.contains("PHONE_NUMBER_INVALID") -> "That phone number doesn't look right. Include the country code."
        message.contains("PHONE_NUMBER_BANNED") -> "Telegram won't sign in this number."
        message.contains("PHONE_NUMBER_FLOOD") -> "Telegram asks to wait before another code."
        else -> plainOrGeneric(message)
    }
}

private val FLOOD_WAIT = Regex("""FLOOD_WAIT_(\d+)""")

internal fun floodWaitMinutes(message: String): Long? {
    val seconds = FLOOD_WAIT.find(message)?.groupValues?.get(1)?.toLongOrNull() ?: return null
    return ((seconds + 59) / 60).coerceAtLeast(1)
}

private fun plainOrGeneric(message: String): String {
    if (message.isBlank()) return "Telegram couldn't do that. Try again."
    if (message.count { it.isDigit() } >= 6) return "Telegram couldn't do that. Try again."
    if (message.contains("FLOOD")) return "Telegram asks to wait before trying again."
    return message
}
