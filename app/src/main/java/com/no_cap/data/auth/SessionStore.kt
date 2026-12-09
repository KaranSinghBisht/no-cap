package com.no_cap.data.auth

import android.content.Context
import java.time.Instant

/** A signed-in session. The token is omitted from [toString]. */
data class Session(val token: String, val expiresAt: Instant, val address: String) {
    override fun toString(): String = "Session(address=$address, expiresAt=$expiresAt)"
}

/** The few strings [SessionStore] keeps. A null value removes the key. */
interface SessionPrefs {
    fun get(key: String): String?
    fun put(key: String, value: String?)
}

/**
 * The session token, its expiry (Unix seconds) and the address, in app-private prefs.
 * [current] is null when any field is missing, and at the exact expiry instant.
 */
class SessionStore(private val prefs: SessionPrefs, private val now: () -> Instant = Instant::now) {
    constructor(context: Context, now: () -> Instant = Instant::now) : this(SharedSessionPrefs(context), now)

    fun current(): Session? {
        val token = prefs.get(TOKEN)?.takeIf { it.isNotEmpty() } ?: return null
        val address = prefs.get(ADDRESS)?.takeIf { it.isNotEmpty() } ?: return null
        val exp = prefs.get(EXPIRES)?.toLongOrNull() ?: return null
        val expiresAt = Instant.ofEpochSecond(exp)
        if (!now().isBefore(expiresAt)) return null
        return Session(token, expiresAt, address)
    }

    fun save(session: Session) {
        prefs.put(TOKEN, session.token)
        prefs.put(EXPIRES, session.expiresAt.epochSecond.toString())
        prefs.put(ADDRESS, session.address)
    }

    fun clear() {
        prefs.put(TOKEN, null)
        prefs.put(EXPIRES, null)
        prefs.put(ADDRESS, null)
    }

    private companion object {
        const val TOKEN = "token"
        const val EXPIRES = "expiresAt"
        const val ADDRESS = "address"
    }
}

private class SharedSessionPrefs(context: Context) : SessionPrefs {
    private val prefs = context.getSharedPreferences("nocap_session", Context.MODE_PRIVATE)

    override fun get(key: String): String? = prefs.getString(key, null)

    override fun put(key: String, value: String?) {
        prefs.edit().apply {
            if (value == null) remove(key) else putString(key, value)
        }.apply()
    }
}
