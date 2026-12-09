package com.no_cap.data

import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.AgeBucket
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.CandlesResponse
import com.no_cap.data.api.ResolveResponse
import com.no_cap.data.api.toDomain
import com.no_cap.data.baseline.BaselineParser
import com.no_cap.data.sample.SampleSource
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ParsingTest {
    private val sample = """
        { "version": 1, "generatedAt": 5, "seed": 1, "windowFrom": 0, "windowTo": 9, "note": "How these were picked",
          "groups": [ { "id": -9001, "title": "Early Birds (sample)", "rule": "Posts when volume passes 50k",
            "posts": [
              { "messageId": 1, "postedAt": 1000, "text": "a", "links": ["l"], "codeSpans": [] },
              { "messageId": 2, "postedAt": 3000, "text": "b", "links": [], "codeSpans": ["c"] },
              { "messageId": 3, "postedAt": 2000, "text": "c", "links": [], "codeSpans": [] } ] } ] }
    """

    @Test fun sampleGroupsAndRule() = runBlocking {
        val source = SampleSource.parse(sample)
        val groups = source.groups()
        assertEquals(1, groups.size)
        assertEquals("Early Birds (sample)", groups[0].title)
        assertFalse(groups[0].isChannel)
        assertNull(groups[0].memberCount)
        assertEquals("Posts when volume passes 50k", source.ruleOf(-9001))
        assertEquals("How these were picked", source.note)
        assertTrue(source.live(setOf(-9001)).toList().isEmpty())
    }

    @Test fun historyIsNewestFirstAndRespectsSinceAndResume() = runBlocking {
        val source = SampleSource.parse(sample)
        assertEquals(listOf(2L, 3L, 1L), source.history(-9001, Instant.ofEpochSecond(0), null).toList().map { it.messageId })
        assertEquals(listOf(2L, 3L), source.history(-9001, Instant.ofEpochSecond(1500), null).toList().map { it.messageId })
        assertEquals(listOf(2L, 1L), source.history(-9001, Instant.ofEpochSecond(0), 3L).toList().map { it.messageId })
        assertEquals("c", source.history(-9001, Instant.ofEpochSecond(0), null).toList()[0].codeSpans.single())
    }

    @Test fun baselineMapsToCoreTypes() {
        val b = BaselineParser.parse(
            """{ "version": 1, "generatedAt": 0, "date": "2026-12-09", "seed": 0, "method": "m", "entries": [
                 { "bucket": "UNDER_1H", "horizon": "D1", "n": 100, "median": 4.5, "mean": 7.0 },
                 { "bucket": "ALL", "horizon": "D1", "n": 300, "median": 5.0, "mean": 8.0 },
                 { "bucket": "NOPE", "horizon": "D1", "n": 1, "median": 1.0, "mean": 1.0 } ] }""",
        )
        assertEquals(LocalDate.of(2026, 12, 9), b.date)
        assertEquals(4.5, b.lookup(AgeBucket.UNDER_1H, Horizon.D1)!!.median, 0.0)
        assertEquals(100, b.lookup(AgeBucket.UNDER_1H, Horizon.D1)!!.sample)
        assertEquals(5.0, b.lookup(AgeBucket.OLDER, Horizon.D1)!!.median, 0.0) // falls back to ALL
        assertNull(b.lookup(AgeBucket.OLDER, Horizon.H1))
    }

    private val json = Json { ignoreUnknownKeys = true }

    @Test fun resolveItemsWithNullsAndAllKinds() {
        val items = json.decodeFromString<ResolveResponse>(
            """{ "asOf": 1, "items": [
              { "address": "t", "kind": "token", "mint": "t", "symbol": "TOK", "name": "Tok", "logoUrl": null, "liquidityUsd": null, "createdAt": null },
              { "address": "p", "kind": "pool", "mint": "m", "symbol": "M", "name": "Em", "logoUrl": "https://x/y.png", "liquidityUsd": 1234.5, "createdAt": 1700000000 },
              { "address": "q", "kind": "quote", "mint": "q", "symbol": "SOL", "name": "Wrapped SOL", "logoUrl": null, "liquidityUsd": null, "createdAt": null },
              { "address": "u", "kind": "unknown", "mint": null, "symbol": null, "name": null, "logoUrl": null, "liquidityUsd": null, "createdAt": null } ] }""",
        ).items.map { it.toDomain() }
        assertEquals(listOf(ResolvedKind.TOKEN, ResolvedKind.POOL, ResolvedKind.QUOTE, ResolvedKind.UNKNOWN), items.map { it.resolved.kind })
        assertNull(items[0].liquidityUsd)
        assertNull(items[0].createdAt)
        assertNull(items[0].logoUrl)
        assertEquals("m", items[1].resolved.mint)
        assertEquals(Instant.ofEpochSecond(1700000000), items[1].createdAt)
        assertNull(items[3].resolved.mint)
    }

    @Test fun candlesMapAndBadRowsFail() {
        val ok = json.decodeFromString<CandlesResponse>(
            """{ "mint": "m", "postMinute": 1, "minute": [[60, 1, 2, 0.5, 1.5, 100]], "hour": [], "lastTradeAt": null, "asOf": 9 }""",
        ).toDomain()
        assertEquals(1.5, ok.minute.single().close, 0.0)
        assertNull(ok.lastTradeAt)
        assertEquals(9L, ok.asOf)
        try {
            json.decodeFromString<CandlesResponse>("""{ "minute": [[1, 2]], "hour": [], "asOf": 1 }""").toDomain()
            fail("expected BadResponse")
        } catch (_: ApiError.BadResponse) {
        }
    }
}
