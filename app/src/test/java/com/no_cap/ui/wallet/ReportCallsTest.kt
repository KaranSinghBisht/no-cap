package com.no_cap.ui.wallet

import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.GroupSummary
import com.no_cap.core.verdict.Verdict
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport
import com.no_cap.telegram.GroupInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class ReportCallsTest {
  private val posted = Instant.parse("2026-12-01T12:00:00Z")

  @Test fun mapsEachCallWithItsGroupIdAndMint() {
    val report = sampleReport(groupId = 7L, mint = MINT)
    val calls = callsFromReports(listOf(report))
    assertEquals(1, calls.size)
    assertEquals(7L, calls[0].groupId)
    assertEquals(MINT, calls[0].mint)
    assertEquals(posted, calls[0].postedAt)
  }

  private fun sampleReport(groupId: Long, mint: String) = GroupReport(
    group = GroupInfo(groupId, "Sample", false, null),
    rule = null,
    verdict = Verdict.TOO_FEW,
    summary = GroupSummary(1, 10.0, 10.0, 10.0, 10.0, 10.0, 0, 0, com.no_cap.core.grade.Horizon.D1),
    headline = "",
    braggingCheck = "",
    stats = com.no_cap.core.calls.CallStats(0, 0, 0, 0),
    capped = false,
    totalBeforeCap = 1,
    calls = listOf(
      CallReport(
        mint = mint,
        symbol = "SYM",
        name = null,
        logoUrl = null,
        postedAt = posted,
        state = GradeState.GRADED,
        entryPrice = 1.0,
        h1 = HorizonGrade(GradeState.GRADED, 10.0, 10.0, false),
        d1 = HorizonGrade(GradeState.GRADED, 10.0, 10.0, false),
        d7 = HorizonGrade(GradeState.GRADED, 10.0, 10.0, false),
        peakValue = 12.0,
      ),
    ),
  )

  companion object {
    private const val MINT = "MintAaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
  }
}