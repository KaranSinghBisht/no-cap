package com.no_cap.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class SessionStoreTest {
    private val expiry = Instant.parse("2026-12-10T00:00:00Z")
    private var now = expiry.minusSeconds(1)
    private val store = SessionStore(MemorySessionPrefs()) { now }

    @Test fun exactlyAtExpiryCountsAsExpired() {
        store.save(Session("token", expiry, "addr"))
        assertEquals("token", store.current()!!.token)
        assertEquals("addr", store.current()!!.address)
        assertEquals(expiry, store.current()!!.expiresAt)

        now = expiry
        assertNull(store.current())

        now = expiry.plusSeconds(1)
        assertNull(store.current())
    }

    @Test fun clearDropsALiveSession() {
        store.save(Session("token", expiry, "addr"))
        store.clear()
        now = expiry.minusSeconds(30)
        assertNull(store.current())
    }

    @Test fun aMissingFieldIsSignedOut() {
        val prefs = MemorySessionPrefs()
        val partial = SessionStore(prefs) { now }
        partial.save(Session("token", expiry, "addr"))
        prefs.put("token", null)
        assertNull(partial.current())
    }
}
