package com.no_cap.data.api

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleLiveMappingTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun liveAnswerMapsCallsAndPartial() {
        val live = json.decodeFromString<SampleLiveResponse>(
            """{ "group": { "id": -9001, "title": "Early Birds (sample)", "rule": "volume passes 50k" },
                "calls": [
                  { "mint": "MintA", "symbol": "SMOL", "name": "Smol", "pool": "PoolA", "calledAt": 120, "volumeUsd": 51234.5 },
                  { "mint": "MintB", "symbol": null, "name": null, "pool": "PoolB", "calledAt": 60, "volumeUsd": 50000 }
                ],
                "asOf": 180, "partial": true, "extra": 1 }""",
        ).toDomain()
        assertEquals(-9001L, live.group.id)
        assertEquals("Early Birds (sample)", live.group.title)
        assertEquals("volume passes 50k", live.group.rule)
        assertEquals(180L, live.asOf)
        assertTrue(live.partial)
        assertEquals(listOf("MintA", "MintB"), live.calls.map { it.mint })
        val first = live.calls[0]
        assertEquals("SMOL", first.symbol)
        assertEquals("Smol", first.name)
        assertEquals("PoolA", first.pool)
        assertEquals(120L, first.calledAt)
        assertEquals(51234.5, first.volumeUsd, 0.0)
        assertNull(live.calls[1].symbol)
        assertNull(live.calls[1].name)
    }

    @Test fun omittedPartialIsFalse() {
        val live = json.decodeFromString<SampleLiveResponse>(
            """{ "group": { "id": -9001, "title": "Early Birds (sample)", "rule": "r" }, "calls": [], "asOf": 5 }""",
        ).toDomain()
        assertFalse(live.partial)
        assertTrue(live.calls.isEmpty())
    }
}
