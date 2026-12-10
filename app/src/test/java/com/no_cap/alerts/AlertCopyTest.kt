package com.no_cap.alerts

import com.no_cap.core.calls.CallStats
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.GroupSummary
import com.no_cap.core.verdict.Verdict
import com.no_cap.grading.GroupReport
import com.no_cap.telegram.GroupInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlertCopyTest {
    @Test fun titleUsesTheSymbol() {
        assertEquals("Early Birds (sample) just called \$SMOL", alertTitle("Early Birds (sample)", "SMOL", "MintA"))
    }

    @Test fun aLongGroupNameIsCutSoTheCoinStillShows() {
        assertEquals(
            "GMGN Featured Signals(L… just called \$YUMMY",
            alertTitle("GMGN Featured Signals(Lv2) - SOL", "YUMMY", "mint"),
        )
        assertEquals("Early Birds (sample) just called \$YUMMY", alertTitle("Early Birds (sample)", "YUMMY", "mint"))
    }

    @Test fun titleFallsBackToTheMint() {
        assertEquals("Early Birds (sample) just called \$MintA", alertTitle("Early Birds (sample)", null, "MintA"))
        assertEquals("Early Birds (sample) just called \$MintA", alertTitle("Early Birds (sample)", "  ", "MintA"))
    }

    @Test fun textWithoutAReport() {
        assertEquals("A sample group. Open to see its record.", alertText(null))
        assertEquals("A sample group. Open to see its record.", alertText(report(Verdict.CAP, back = 8.38, n = 0)))
    }

    @Test fun textUsesBackPerCallAtOneDayAndEachVerdict() {
        assertEquals(
            "Their calls, sold a day later: \$10 → \$8.38. Cap.",
            alertText(report(Verdict.CAP, back = 83.8, n = 10)),
        )
        assertEquals("Their calls, sold a day later: \$10 → \$8.38. No cap.", alertText(report(Verdict.NO_CAP, 8.38, 1)))
        assertEquals("Their calls, sold a day later: \$10 → \$8.38. Mid.", alertText(report(Verdict.MID, 8.38, 1)))
        assertEquals("Their calls, sold a day later: \$10 → \$8.38. Cap.", alertText(report(Verdict.CAP, 8.38, 1)))
        assertEquals(
            "Their calls, sold a day later: \$10 → \$8.38. Too few to judge.",
            alertText(report(Verdict.TOO_FEW, 8.38, 1)),
        )
    }

    @Test fun textRoundsToTwoDecimals() {
        assertEquals("Their calls, sold a day later: \$10 → \$8.38. Cap.", alertText(report(Verdict.CAP, 8.384, 1)))
        assertEquals("Their calls, sold a day later: \$10 → \$8.39. Cap.", alertText(report(Verdict.CAP, 8.386, 1)))
        assertEquals("Their calls, sold a day later: \$10 → \$3.33. Cap.", alertText(report(Verdict.CAP, 10.0, 3)))
    }

    @Test fun textUsesTheReportsOwnHorizon() {
        val hour = report(Verdict.CAP, 7.67, 1).let { it.copy(summary = it.summary.copy(horizon = Horizon.H1)) }
        val week = report(Verdict.CAP, 4.0, 1).let { it.copy(summary = it.summary.copy(horizon = Horizon.D7)) }
        assertEquals("Their calls, sold an hour later: \$10 → \$7.67. Cap.", alertText(hour))
        assertEquals("Their calls, sold a week later: \$10 → \$4.00. Cap.", alertText(week))
    }

    @Test fun aRealGroupWithoutARecordSaysSo() {
        assertEquals("No record yet. Open to see it graded.", alertText(null, sample = false))
        assertEquals("No record yet. Open to see it graded.", alertText(report(Verdict.CAP, back = 8.38, n = 0), sample = false))
    }

    @Test fun withMoreNamesCallsThatDidNotGetANotification() {
        assertEquals("line", withMore("line", 0))
        assertEquals("line Plus 1 more new call.", withMore("line", 1))
        assertEquals("line Plus 12 more new calls.", withMore("line", 12))
    }

    @Test fun liveCallPageIsTooNewAndUsesTheCallMinute() {
        val call = live("MintA", "SMOL", calledAt = 125)
        val page = alertCallReport(call)
        assertEquals(GradeState.TOO_NEW, page.state)
        assertEquals(GradeState.TOO_NEW, page.h1.state)
        assertEquals(GradeState.TOO_NEW, page.d1.state)
        assertEquals(GradeState.TOO_NEW, page.d7.state)
        assertNull(page.entryPrice)
        assertNull(page.peakValue)
        assertEquals(call.calledAt / 60, page.postedAt.epochSecond / 60)
        assertEquals("SMOL", page.symbol)
    }

    private fun live(mint: String, symbol: String?, calledAt: Long) = LiveCall(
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

    private fun report(verdict: Verdict, back: Double, n: Int) = GroupReport(
        group = GroupInfo(-9001, "Early Birds (sample)", false, null),
        rule = "a rule",
        verdict = verdict,
        summary = GroupSummary(n, 10.0 * n, back, 0.0, 0.0, 0.0, 0, 0, Horizon.D1),
        headline = "h",
        braggingCheck = "b",
        stats = CallStats(0, 0, 0, 0),
        capped = false,
        totalBeforeCap = n,
        calls = emptyList(),
    )
}
