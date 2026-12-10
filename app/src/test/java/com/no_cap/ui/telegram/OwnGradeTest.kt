package com.no_cap.ui.telegram

import com.no_cap.core.calls.CallStats
import com.no_cap.core.calls.Resolved
import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.CandleSet
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.verdict.GroupSummary
import com.no_cap.core.verdict.Verdict
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.ResolvedToken
import com.no_cap.data.api.SampleLive
import com.no_cap.grading.CallReport
import com.no_cap.grading.GradingEvent
import com.no_cap.grading.GradingPipeline
import com.no_cap.grading.GroupReport
import com.no_cap.grading.HostCount
import com.no_cap.grading.ReadFacts
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.MessageSource
import com.no_cap.telegram.RawPost
import com.no_cap.telegram.SourceState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

private const val ADDRESS = "G5UtW8NyJEBraDGACruWsVvC2Hiv61cn3PT8Xnb1kkX"
private const val OLD = "HxehLPhrk8e93kZx4sW3u5MZnSdv9N4vo2FUTYH7W3oR"

class OwnGradeTest {
    @Test fun pickedGroupsRunThroughThePipeline() = runBlocking {
        val now = Instant.parse("2026-06-01T00:00:00Z")
        val noisy = GroupInfo(7, "Alpha Calls", false, 12)
        val quiet = GroupInfo(8, "Just Chat", false, 4)
        val source = MapSource(
            mapOf(
                7L to listOf(
                    post(7, 1, now.minus(Duration.ofDays(200)), "old coin $OLD"),
                    post(7, 2, now.minus(Duration.ofDays(2)), "new coin $ADDRESS"),
                ),
                8L to listOf(post(8, 1, now.minus(Duration.ofDays(1)), "good morning everyone")),
            ),
        )
        val events = mutableListOf<Pair<Long, GradingEvent>>()
        val reports = gradePicked(source, listOf(noisy, quiet), pipeline(now)) { group, event ->
            events += group.id to event
        }
        assertEquals(listOf(7L, 8L), reports.map { it.group.id })
        assertEquals(listOf(ADDRESS), reports[0].calls.map { it.mint })
        assertNull(ownGroupNote(reports[0]))
        assertTrue(presentsVerdict(reports[0]))
        val quietNote = ownGroupNote(reports[1])
        assertEquals(
            "Read 1 post from the last 90 days. 0 had a coin address we could resolve.",
            quietNote,
        )
        assertFalse(presentsVerdict(reports[1]))
        assertEquals(Verdict.TOO_FEW, reports[1].verdict)
        assertFalse(quietNote!!.contains("verdict", ignoreCase = true))
        assertTrue(events.any { it.first == 7L && it.second == GradingEvent.Progress(0, 0) })
        assertTrue(events.any { it.first == 8L && it.second == GradingEvent.Progress(0, 0) })
    }

    @Test fun tickerOnlyPostsAreNotAVerdict() = runBlocking {
        val now = Instant.parse("2026-06-01T00:00:00Z")
        val group = GroupInfo(3, "Tickers", false, 2)
        val source = MapSource(mapOf(3L to listOf(post(3, 1, now.minus(Duration.ofDays(1)), "check \$BONK today"))))
        val report = gradePicked(source, listOf(group), pipeline(now)).single()
        assertEquals(
            "Read 1 post from the last 90 days. 0 had a coin address we could resolve. 1 named only a ticker.",
            ownGroupNote(report),
        )
        assertTrue(report.calls.isEmpty())
    }

    @Test fun anEmptyGroupSaysWhatWasRead() {
        val report = bare(
            stats = CallStats(0, 0, 37, 0),
            read = ReadFacts(412, 0, 0, 0, 0, listOf(HostCount("t.me", 212), HostCount("x.com", 40))),
        )
        assertEquals(
            "Read 412 posts from the last 90 days. 0 had a coin address we could resolve. 37 named only a ticker. Most links go to: t.me (212), x.com (40).",
            ownGroupNote(report),
        )
        assertFalse(presentsVerdict(report))
    }

    @Test fun aGradedGroupGetsOneReadLine() {
        val call = CallReport(
            mint = ADDRESS, symbol = null, name = null, logoUrl = null, postedAt = Instant.EPOCH,
            state = GradeState.UNKNOWN, entryPrice = null,
            h1 = HorizonGrade(GradeState.UNKNOWN), d1 = HorizonGrade(GradeState.UNKNOWN), d7 = HorizonGrade(GradeState.UNKNOWN),
            peakValue = null,
        )
        val report = bare(
            calls = List(58) { call },
            total = 58,
            read = ReadFacts(412, 96, 80, 58, 0, emptyList()),
        )
        assertNull(ownGroupNote(report))
        assertEquals("Read 412 posts · 96 with a coin address · 58 calls graded", postsReadLine(report))
    }

    private fun bare(
        calls: List<CallReport> = emptyList(),
        stats: CallStats = CallStats(0, 0, 0, 0),
        total: Int = calls.size,
        read: ReadFacts = ReadFacts(0, 0, 0, 0, 0, emptyList()),
    ) = GroupReport(
        group = GroupInfo(1, "G", false, null),
        rule = null,
        verdict = Verdict.TOO_FEW,
        summary = GroupSummary(calls.size, 10.0, 10.0, 10.0, 10.0, 10.0, 0, 0, Horizon.D1),
        headline = "",
        braggingCheck = "",
        stats = stats,
        capped = false,
        totalBeforeCap = total,
        calls = calls,
        read = read,
    )

    private fun pipeline(now: Instant) = GradingPipeline(PriceBook(), Baseline(emptyMap(), LocalDate.of(2026, 6, 1))) { now }

    private fun post(groupId: Long, messageId: Long, at: Instant, text: String) =
        RawPost(groupId, messageId, at, null, text, emptyList(), emptyList())
}

private class MapSource(private val posts: Map<Long, List<RawPost>>) : MessageSource {
    override val state: StateFlow<SourceState> = MutableStateFlow(SourceState.Ready)

    override suspend fun groups(): List<GroupInfo> = emptyList()

    override fun history(groupId: Long, since: Instant, resumeFrom: Long?): Flow<RawPost> =
        posts[groupId].orEmpty()
            .filter { it.postedAt >= since && (resumeFrom == null || it.messageId < resumeFrom) }
            .sortedByDescending { it.messageId }
            .asFlow()

    override fun live(groupIds: Set<Long>): Flow<RawPost> = emptyFlow()

    override suspend fun disconnect() = Unit
}

private class PriceBook : NoCapApi {
    override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> =
        addresses.associateWith { address ->
            ResolvedToken(address, Resolved(ResolvedKind.TOKEN, address), "T", "Coin", null, null, null)
        }

    override suspend fun candles(mint: String, postMinute: Long): CandleSet {
        val entry = (postMinute + 1) * 60
        fun candle(t: Long, price: Double) = Candle(t, price, price, price, price, 1.0)
        return CandleSet(
            minute = listOf(candle(entry, 1.0)),
            hour = listOf(candle(entry + 82_800, 2.0)),
            lastTradeAt = entry + 86_400,
            asOf = entry + 86_400,
        )
    }

    override suspend fun sampleLive(): SampleLive = throw ApiError.NotConfigured()
}
