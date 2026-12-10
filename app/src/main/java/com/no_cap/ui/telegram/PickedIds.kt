package com.no_cap.ui.telegram

import android.content.Context
import android.content.SharedPreferences

/** The group ids the user ticked. Nothing else: no title, phone, or message. */
class PickedIds private constructor(private val prefs: SharedPreferences) {
    fun read(): List<Long> = parsePickedIds(prefs.getString(KEY, null))

    fun write(ids: List<Long>) {
        prefs.edit().putString(KEY, formatPickedIds(ids)).apply()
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
