package com.no_cap.ui.telegram

import android.content.Context
import com.no_cap.BuildConfig
import java.io.File

internal const val TELEGRAM_SESSION_PREFS = "nocap_telegram_session"
private const val LOGGED_IN = "logged_in"

internal fun markTelegramLoggedIn(context: Context, on: Boolean) {
    prefs(context).edit().putBoolean(LOGGED_IN, on).apply()
}

/**
 * True when this phone already has a Telegram login.
 * Does not open TDLib and does not ask the user to sign in.
 */
internal fun telegramSessionExists(context: Context): Boolean {
    val app = context.applicationContext
    if (prefs(app).getBoolean(LOGGED_IN, false)) return true
    return databaseHasFiles(app)
}

private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(TELEGRAM_SESSION_PREFS, Context.MODE_PRIVATE)

private fun databaseHasFiles(context: Context): Boolean {
    val folder = if (telegramUseTestDc(BuildConfig.DEBUG)) "tdlib-test" else "tdlib"
    return File(context.noBackupFilesDir, folder).hasAnyFile()
}

private fun File.hasAnyFile(): Boolean {
    val children = listFiles() ?: return false
    for (child in children) {
        if (child.isFile) return true
        if (child.isDirectory && child.hasAnyFile()) return true
    }
    return false
}
