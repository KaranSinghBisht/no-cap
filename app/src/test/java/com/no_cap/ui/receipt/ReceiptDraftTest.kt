package com.no_cap.ui.receipt

import com.no_cap.core.calls.CallStats
import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.receipt.ReceiptHash
import com.no_cap.core.receipt.ReceiptLine
import com.no_cap.core.verdict.GroupSummary
import com.no_cap.core.verdict.Verdict
import com.no_cap.core.wallet.YouGradedSummary
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport
import com.no_cap.telegram.GroupInfo
import com.no_cap.ui.wallet.PickRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ReceiptDraftTest {
    private val posted = Instant.parse("2026-12-01T12:00:00Z")

    @Test fun aGroupUsesTheCardNumbersNotTheCallValues() {
        val draft = groupDraft(report(title = "Alpha", verdict = Verdict.CAP, n = 12, back = 1266.4, horizon = Horizon.D1))
        requireNotNull(draft)
        assertEquals("group", draft.kind)
        assertEquals(7L, draft.groupId)
        assertEquals("Alpha", draft.label)
        assertEquals(12, draft.calls)
        assertEquals(1380L, draft.inUsd)
        assertEquals(1266L, draft.outUsd)
        assertEquals("1d", draft.horizon)
        assertEquals("cap", draft.verdict)
        val minute = posted.epochSecond / 60
        assertEquals(ReceiptHash.of(listOf(ReceiptLine("MINT", minute, 3.25))), draft.hash)
    }

    @Test fun aSampleLabelIsAddedOnceAndCapped() {
        assertEquals("Alpha (sample)", stampLabel("Alpha (sample)"))
        assertEquals("Alpha (sample)", stampLabel("Alpha (sample) (sample)"))
        assertEquals("A B", stampLabel("A|B"))
        assertEquals("Al pha", stampLabel("Al\npha"))
        val capped = stampLabel("N".repeat(50) + " (sample)")
        assertEquals(48, capped.length)
        assertTrue(capped.endsWith(" (sample)"))
    }

    @Test fun anHourHorizonAndTooFewOrEmptyCannotBeStamped() {
        val hour = groupDraft(report(title = "Busy", verdict = Verdict.NO_CAP, n = 11, back = 90.2, horizon = Horizon.H1))
        requireNotNull(hour)
        assertEquals("1h", hour.horizon)
        assertEquals("no_cap", hour.verdict)
        assertEquals(90L, hour.outUsd)
        assertNull(groupDraft(report(title = "Thin", verdict = Verdict.TOO_FEW, n = 4, back = 40.0, horizon = Horizon.D1)))
        assertNull(groupDraft(report(title = "None", verdict = Verdict.CAP, n = 0, back = 0.0, horizon = Horizon.D1)))
    }

    @Test fun picksUseThatScreensNumbers() {
        val rows = listOf(
            PickRow("SKIP", null, posted, null),
            PickRow(
                "MINT",
                "M",
                posted,
                GradeResult(
                    GradeState.GRADED,
                    horizons = mapOf(Horizon.D1 to HorizonGrade(GradeState.GRADED, 1.0, 8.5)),
                ),
            ),
        )
        val summary = YouGradedSummary(2, 20.0, 17.4, 8.7, null, Verdict.MID, Horizon.D1)
        val draft = picksDraft(summary, rows)
        requireNotNull(draft)
        assertEquals("picks", draft.kind)
        assertEquals(0L, draft.groupId)
        assertEquals("My picks", draft.label)
        assertEquals(2, draft.calls)
        assertEquals(20L, draft.inUsd)
        assertEquals(17L, draft.outUsd)
        assertEquals("mid", draft.verdict)
        assertEquals(ReceiptHash.of(listOf(ReceiptLine("MINT", posted.epochSecond / 60, 8.5))), draft.hash)
        assertNull(picksDraft(summary.copy(verdict = Verdict.TOO_FEW), rows))
        assertNull(picksDraft(null, rows))
    }

    private fun report(title: String, verdict: Verdict, n: Int, back: Double, horizon: Horizon) = GroupReport(
        group = GroupInfo(7, title, false, null),
        rule = null,
        verdict = verdict,
        summary = GroupSummary(n, 1380.4, back, 10.0, 10.0, 10.0, 1, 0, horizon),
        headline = "",
        braggingCheck = "",
        stats = CallStats(0, 0, 0, 0),
        capped = false,
        totalBeforeCap = n,
        calls = listOf(
            call("MINT", HorizonGrade(GradeState.GRADED, 1.0, 3.25)),
            call("LATER", HorizonGrade(GradeState.TOO_NEW)),
        ),
    )

    private fun call(mint: String, day: HorizonGrade) = CallReport(
        mint = mint,
        symbol = null,
        name = null,
        logoUrl = null,
        postedAt = posted,
        state = GradeState.GRADED,
        entryPrice = 1.0,
        h1 = HorizonGrade(GradeState.GRADED, 1.0, 9.0),
        d1 = day,
        d7 = HorizonGrade(GradeState.TOO_NEW),
        peakValue = null,
    )
}
