package com.no_cap.ui.telegram

import android.content.Context
import android.content.SharedPreferences

/** The chats the user ticked: an id, and the public name when the chat was added without joining. */
class PickedIds private constructor(private val prefs: SharedPreferences) {
    fun read(): List<Long> = readPicks().map { it.id }

    fun readPicks(): List<SavedPick> = parsePicks(prefs.getString(KEY, null))

    fun write(ids: List<Long>) {
        val names = readPicks().associate { it.id to it.username }
        writePicks(ids.map { SavedPick(it, names[it]) })
    }

    fun writePicks(picks: List<SavedPick>) {
        prefs.edit().putString(KEY, formatPicks(picks)).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    companion object {
        private const val FILE = "nocap_telegram_picks"
        private const val KEY = "ids"

        fun open(context: Context): PickedIds =
            PickedIds(context.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }
}
