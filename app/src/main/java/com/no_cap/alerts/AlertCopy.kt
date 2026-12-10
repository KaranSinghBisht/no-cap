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

private const val SAMPLE_RECORD = "A sample group. Open to see its record."
private const val OWN_RECORD = "No record yet. Open to see it graded."
private const val GROUP_NAME_LIMIT = 24

fun alertTitle(groupTitle: String, symbol: String?, mint: String): String {
    val ticker = coinTitle(symbol, null, mint)
    return "${shortGroup(groupTitle)} just called ${'$'}$ticker"
}

/** A long group name is cut, so the coin still fits on the notification's one line. */
private fun shortGroup(title: String): String {
    val name = title.trim()
    return if (name.length <= GROUP_NAME_LIMIT) name else name.take(GROUP_NAME_LIMIT - 1).trimEnd() + "…"
}

/**
 * The group's record at [GroupReport.summary]'s own horizon.
 * [sample] keeps the sample-group line. A real group with no graded calls says there is no record yet.
 */
fun alertText(report: GroupReport?, sample: Boolean = true): String {
    val line = recordLine(report)
    if (line != null) return line
    return if (sample) SAMPLE_RECORD else OWN_RECORD
}

/** The last of a capped run names the calls that did not get their own notification. */
internal fun withMore(text: String, more: Int): String {
    if (more <= 0) return text
    val noun = if (more == 1) "call" else "calls"
    return "$text Plus $more more new $noun."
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

private fun recordLine(report: GroupReport?): String? {
    if (report == null) return null
    val each = perCall(report) ?: return null
    val sold = soldLater(report.summary.horizon)
    return "Their calls, sold $sold: \$10 → ${money(each)}. ${verdictWord(report.verdict)}."
}

private fun soldLater(horizon: Horizon): String = when (horizon) {
    Horizon.H1 -> "an hour later"
    Horizon.D1 -> "a day later"
    Horizon.D7 -> "a week later"
}

private fun perCall(report: GroupReport): Double? {
    val summary = report.summary
    if (summary.n <= 0) return null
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
