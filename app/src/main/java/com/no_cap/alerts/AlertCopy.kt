package com.no_cap.alerts

import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.Verdict
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport
import com.no_cap.ui.common.coinTitle
import java.time.Instant
import java.util.Locale

private const val NO_RECORD = "A sample group. Open to see its record."

fun alertTitle(groupTitle: String, symbol: String?, mint: String): String {
    val ticker = coinTitle(symbol, null, mint)
    return "$groupTitle just called ${'$'}$ticker"
}

/** Back divided by n at the 1-day horizon, or [NO_RECORD] when this group has no such report. */
fun alertText(report: GroupReport?): String {
    if (report == null) return NO_RECORD
    val each = perCall(report) ?: return NO_RECORD
    return "Their calls, sold a day later: \$10 → ${money(each)}. ${verdictWord(report.verdict)}."
}

/** A call page for a live alert: every horizon is still too new, and the chart minute is [LiveCall.calledAt] / 60. */
fun alertCallReport(call: LiveCall): CallReport {
    val tooNew = HorizonGrade(GradeState.TOO_NEW)
    return CallReport(
        mint = call.mint,
        symbol = call.symbol?.trim()?.takeIf { it.isNotEmpty() },
        name = call.name?.trim()?.takeIf { it.isNotEmpty() },
        logoUrl = null,
        postedAt = Instant.ofEpochSecond(call.calledAt),
        state = GradeState.TOO_NEW,
        entryPrice = null,
        h1 = tooNew,
        d1 = tooNew,
        d7 = tooNew,
        peakValue = null,
    )
}

private fun perCall(report: GroupReport): Double? {
    val summary = report.summary
    if (summary.horizon != Horizon.D1 || summary.n <= 0) return null
    val each = summary.back / summary.n
    return each.takeIf { it.isFinite() }
}

private fun money(x: Double): String = String.format(Locale.US, "$%.2f", x)

private fun verdictWord(verdict: Verdict): String = when (verdict) {
    Verdict.NO_CAP -> "No cap"
    Verdict.MID -> "Mid"
    Verdict.CAP -> "Cap"
    Verdict.TOO_FEW -> "Too few to judge"
}
