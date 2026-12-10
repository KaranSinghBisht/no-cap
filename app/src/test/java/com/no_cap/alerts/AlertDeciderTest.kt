package com.no_cap.alerts

import com.no_cap.core.calls.CallStats
import com.no_cap.core.grade.CandleSet
import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.GroupSummary
import com.no_cap.core.verdict.Verdict
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.ResolvedToken
import com.no_cap.data.api.SampleLive
import com.no_cap.data.api.SampleLiveCall
import com.no_cap.data.api.SampleLiveGroup
import com.no_cap.data.store.MemoryFiles
import com.no_cap.data.store.NoCapStore
import com.no_cap.grading.GroupReport
import com.no_cap.telegram.GroupInfo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class AlertDeciderTest {
    private val at = Instant.parse("2026-06-01T00:00:00Z")

    @Test fun dedupesWithinOnePassAndAfterARestart() = runBlocking {
        val files = MemoryFiles()
        val calls = source(live("", "NO"), live("MintA", "SMOL"), live("MintA", "SMOL"), live("MintB", "BIG"))
        val first = AlertDecider(calls, NoCapStore(files)) { at }
        assertEquals(listOf("MintA", "MintB"), first.notify().map { it.mint })
        assertTrue(first.plan().isEmpty())
        val restarted = AlertDecider(source(live("MintA", "SMOL"), live("MintC", "NEW")), NoCapStore(files)) { at.plusSeconds(30) }
        assertEquals(listOf("MintC"), restarted.notify().map { it.mint })
    }

    @Test fun aMintIsStillSuppressedAt48HoursAndFreeAgainOneSecondLater() = runBlocking {
        val files = MemoryFiles()
        val calls = source(live("MintA", "SMOL"))
        AlertDecider(calls, NoCapStore(files)) { at }.notify()
        val border = at.plus(Duration.ofHours(48))
        assertTrue(AlertDecider(calls, NoCapStore(files)) { border }.plan().isEmpty())
        val later = border.plusSeconds(1)
        assertEquals(listOf("MintA"), AlertDecider(calls, NoCapStore(files)) { later }.notify().map { it.mint })
    }

    @Test fun theStoreForgetsOnlyTheMintThatHasAgedOut() = runBlocking {
        val files = MemoryFiles()
        val store = NoCapStore(files)
        store.rememberNotified(listOf("MintA"), at)
        store.rememberNotified(listOf("MintB"), at.plus(Duration.ofHours(47)))
        val border = at.plus(Duration.ofHours(48))
        assertEquals(setOf("MintA", "MintB"), NoCapStore(files).notifiedMints(border))
        assertEquals(setOf("MintB"), NoCapStore(files).notifiedMints(border.plusSeconds(1)))
        assertEquals(setOf("MintB"), NoCapStore(files).notifiedMints(at.plus(Duration.ofHours(49))))
    }

    @Test fun noticeUsesTheCachedReportForThatGroup() = runBlocking {
        val files = MemoryFiles()
        val store = NoCapStore(files)
        store.saveReport(report(back = 83.8, n = 10), at)
        val notice = AlertDecider(source(live("MintA", "SMOL")), store) { at }.notify().single()
        assertEquals("Early Birds (sample) just called \$SMOL", notice.title)
        assertEquals("Their calls, sold a day later: \$10 → \$8.38. Cap.", notice.text)
        assertEquals(120L, notice.call.calledAt)
    }

    @Test fun noticeWithoutACachedReportUsesTheSampleLine() = runBlocking {
        val notice = AlertDecider(source(live("MintA", "SMOL")), NoCapStore.memory()) { at }.notify().single()
        assertEquals("A sample group. Open to see its record.", notice.text)
    }

    @Test fun anotherGroupsReportIsNotUsed() = runBlocking {
        val store = NoCapStore.memory()
        store.saveReport(report(back = 83.8, n = 10).copy(group = GroupInfo(-1, "Other", false, null)), at)
        val notice = AlertDecider(source(live("MintA", "SMOL")), store) { at }.notify().single()
        assertEquals("A sample group. Open to see its record.", notice.text)
    }

    @Test fun sampleSourceKeepsPartialCallsAndTheGroup() = runBlocking {
        val api = object : NoCapApi {
            override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> = emptyMap()
            override suspend fun candles(mint: String, postMinute: Long): CandleSet = error("unused")
            override suspend fun sampleLive() = SampleLive(
                group = SampleLiveGroup(-9001, "Early Birds (sample)", "the rule"),
                calls = listOf(SampleLiveCall("MintA", "SMOL", "Smol", "PoolA", 120, 50_000.0)),
                asOf = 180,
                partial = true,
            )
        }
        val call = SampleAlertSource(api).newCalls().single()
        assertEquals("SMOL", call.symbol)
        assertEquals("the rule", call.rule)
        assertEquals(-9001L, call.groupId)
        assertEquals("Early Birds (sample)", call.groupTitle)
        assertEquals(120L, call.calledAt)
        assertEquals(50_000.0, call.volumeUsd!!, 0.0)
    }

    @Test fun anOwnGroupUsesItsOwnHorizon() = runBlocking {
        val store = NoCapStore.memory()
        store.saveReport(ownReport(Horizon.H1, back = 7.67, n = 1), at)
        val call = live("WEIRD", "WEIRD").copy(groupId = 11, groupTitle = "Signal calls", rule = null, volumeUsd = null)
        val notice = AlertDecider(source(call), store) { at }.notify().single()
        assertEquals("Signal calls just called \$WEIRD", notice.title)
        assertEquals("Their calls, sold an hour later: \$10 → \$7.67. Cap.", notice.text)
    }

    @Test fun anOwnGroupWithNoReportSaysThereIsNoRecord() = runBlocking {
        val call = live("WEIRD", "WEIRD").copy(groupId = 11, groupTitle = "Signal calls", rule = null, volumeUsd = null)
        val notice = AlertDecider(source(call), NoCapStore.memory()) { at }.notify().single()
        assertEquals("No record yet. Open to see it graded.", notice.text)
    }

    @Test fun anOwnDayHorizonUsesTheDayLine() = runBlocking {
        val store = NoCapStore.memory()
        store.saveReport(ownReport(Horizon.D1, back = 9.18, n = 1), at)
        val call = live("WEIRD", "WEIRD").copy(groupId = 11, groupTitle = "Signal calls", rule = null, volumeUsd = null)
        val notice = AlertDecider(source(call), store) { at }.notify().single()
        assertEquals("Their calls, sold a day later: \$10 → \$9.18. Cap.", notice.text)
    }

    @Test fun theSameMintInTwoGroupsAlertsTwice() = runBlocking {
        val one = live("MintA", "SMOL").copy(groupId = 1, groupTitle = "One", rule = null)
        val two = live("MintA", "SMOL").copy(groupId = 2, groupTitle = "Two", rule = null)
        val notices = AlertDecider(source(one, two), NoCapStore.memory()) { at }.notify()
        assertEquals(listOf(1L, 2L), notices.map { it.call.groupId })
    }

    private fun source(vararg calls: LiveCall) = object : AlertSource {
        override suspend fun newCalls(): List<LiveCall> = calls.toList()
    }

    private suspend fun AlertDecider.notify(): List<AlertNotice> {
        val notices = plan()
        remember(notices)
        return notices
    }

    private fun report(back: Double, n: Int) = GroupReport(
        group = GroupInfo(-9001, "Early Birds (sample)", false, null),
        rule = "a rule",
        verdict = Verdict.CAP,
        summary = GroupSummary(n, 10.0 * n, back, 0.0, 0.0, 0.0, 0, 0, Horizon.D1),
        headline = "h",
        braggingCheck = "b",
        stats = CallStats(0, 0, 0, 0),
        capped = false,
        totalBeforeCap = n,
        calls = emptyList(),
    )

    private fun ownReport(horizon: Horizon, back: Double, n: Int) =
        report(back, n).copy(
            group = GroupInfo(11, "Signal calls", false, null),
            summary = GroupSummary(n, 10.0 * n, back, 0.0, 0.0, 0.0, 0, 0, horizon),
        )
}

private fun live(mint: String, symbol: String?, calledAt: Long = 120) = LiveCall(
    mint = mint,
    symbol = symbol,
    name = symbol,
    pool = "Pool",
    calledAt = calledAt,
    volumeUsd = 50_000.0,
    groupId = -9001,
    groupTitle = "Early Birds (sample)",
    rule = "the rule",
)
