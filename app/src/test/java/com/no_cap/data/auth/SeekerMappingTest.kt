package com.no_cap.data.auth

import com.no_cap.data.api.ApiError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SeekerMappingTest {
    @Test fun parsesGenesisAndWholeSkr() {
        val held = status("""{ "address": "Abcdefghijklmnop", "seekerGenesis": true, "skr": 1234, "asOf": "2026-12-10T00:00:00Z", "extra": 1 }""")
        assertEquals("Abcdefghijklmnop", held.address)
        assertTrue(held.seekerGenesis)
        assertEquals(1234L, held.skr)

        val fractional = status("""{ "address": "Abc", "seekerGenesis": false, "skr": 1234.9, "asOf": "2026-12-10T00:00:00Z" }""")
        assertFalse(fractional.seekerGenesis)
        assertEquals(1234L, fractional.skr)
        assertEquals(0L, status("""{ "address": "Abc", "seekerGenesis": false, "skr": 0, "asOf": "2026-12-10T00:00:00Z" }""").skr)
        assertEquals(0L, status("""{ "address": "Abc", "seekerGenesis": true, "skr": -3, "asOf": "2026-12-10T00:00:00Z" }""").skr)
    }

    @Test fun aBlankAddressIsRejected() {
        try {
            status("""{ "address": " ", "seekerGenesis": true, "skr": 1, "asOf": "2026-12-10T00:00:00Z" }""")
            fail("blank address")
        } catch (e: ApiError.BadResponse) {
            assertEquals("Unexpected answer from the server", e.message)
        }
    }

    private fun status(json: String) = AuthJson.decodeFromString<SeekerResponse>(json).toStatus()
}
