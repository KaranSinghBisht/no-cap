package com.no_cap.alerts

import android.content.Context
import android.content.SharedPreferences

/** Whether Early Birds live alerts are on. Off until the user turns the switch on. */
class AlertPrefs private constructor(private val prefs: SharedPreferences) {
    fun enabled(): Boolean = prefs.getBoolean(KEY, false)

    fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY, on).apply()
    }

    companion object {
        private const val FILE = "nocap_alerts"
        private const val KEY = "early_birds_sample"

        fun open(context: Context): AlertPrefs =
            AlertPrefs(context.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }
}
