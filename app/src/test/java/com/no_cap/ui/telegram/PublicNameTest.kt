package com.no_cap.ui.telegram

import com.no_cap.telegram.PUBLIC_NAME_INVALID
import com.no_cap.telegram.cleanPublicUsername
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicNameTest {
    @Test fun aPublicNameIsStrippedAndKept() {
        assertEquals("signals", clean("@signals"))
        assertEquals("signals", clean("https://t.me/signals"))
        assertEquals("signals", clean("https://t.me/@signals"))
        assertEquals("signals", clean("https://t.me/signals/"))
        assertEquals("Ab_cd", clean("HTTPS://t.me/Ab_cd"))
        assertEquals("Ab_cd", clean("https://t.me/Ab_cd/123"))
        assertEquals("abcd", clean("abcd"))
        assertEquals("a".repeat(32), clean("a".repeat(32)))
        assertEquals("____", clean("____"))
        assertEquals("1234", clean("1234"))
    }

    @Test fun aBadPublicNameSaysWhatToType() {
        val bad = listOf("abc", "a".repeat(33), "ab-cd", "ab cd", "", "@", "https://t.me/", "no.pe")
        for (raw in bad) {
            val error = cleanPublicUsername(raw).exceptionOrNull()
            assertTrue(raw, error is IllegalArgumentException)
            assertEquals(raw, PUBLIC_NAME_INVALID, error?.message)
        }
    }

    private fun clean(raw: String) = cleanPublicUsername(raw).getOrThrow()
}
