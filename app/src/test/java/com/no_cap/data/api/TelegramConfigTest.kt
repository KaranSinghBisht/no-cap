package com.no_cap.data.api

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class TelegramConfigTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun serverAnswerBecomesCredentials() {
        val creds = json.decodeFromString<TelegramConfigDto>("""{"apiId":12345,"apiHash":"abc","extra":1}""").toDomain()
        assertEquals(12345, creds.apiId)
        assertEquals("abc", creds.apiHash)
    }

    @Test fun missingCredentialsAreRejected() {
        assertRejected(TelegramConfigDto(0, "abc"))
        assertRejected(TelegramConfigDto(12, ""))
        assertRejected(TelegramConfigDto(12, "   "))
    }

    private fun assertRejected(dto: TelegramConfigDto) {
        try {
            dto.toDomain()
            fail("expected a bad response")
        } catch (e: ApiError.BadResponse) {
            assertEquals("Unexpected answer from the server", e.message)
        }
    }
}
