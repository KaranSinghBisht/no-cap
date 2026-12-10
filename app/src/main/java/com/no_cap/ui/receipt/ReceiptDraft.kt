package com.no_cap.ui.receipt

import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.receipt.ReceiptHash
import com.no_cap.core.receipt.ReceiptLine
import com.no_cap.core.verdict.Verdict
import com.no_cap.core.wallet.YouGradedSummary
import com.no_cap.data.receipt.ReceiptRequest
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport
import com.no_cap.ui.common.motion.splitSample
import com.no_cap.ui.wallet.PickRow
import kotlin.math.roundToLong

private const val SAMPLE_SUFFIX = " (sample)"
private const val LABEL_LIMIT = 48
private const val PICKS_GROUP_ID = 0L

/** The numbers and hash a stamp will send. Null when the card has nothing worth stamping. */
data class ReceiptDraft(
    val kind: String,
    val groupId: Long,
    val label: String,
    val calls: Int,
    val inUsd: Long,
    val outUsd: Long,
    val horizon: String,
    val verdict: String,
    val hash: String,
) {
    fun toRequest() = ReceiptRequest(kind, label, calls, inUsd, outUsd, horizon, verdict, hash)

    fun sameNumbers(other: ReceiptDraft): Boolean =
        calls == other.calls && inUsd == other.inUsd && outUsd == other.outUsd
}

/** A group's card, at the report's own horizon. Too few calls, or a too-few verdict, cannot be stamped. */
fun groupDraft(report: GroupReport): ReceiptDraft? {
    val summary = report.summary
    if (!canStamp(summary.n, report.verdict)) return null
    return draft(
        kind = "group",
        groupId = report.group.id,
        label = stampLabel(report.group.title),
        summaryN = summary.n,
        invested = summary.invested,
        back = summary.back,
        horizon = summary.horizon,
        verdict = report.verdict,
        lines = callLines(report.calls, summary.horizon),
    )
}

/** "You, graded", sold at that screen's horizon. */
fun picksDraft(summary: YouGradedSummary?, rows: List<PickRow>): ReceiptDraft? {
    if (summary == null || !canStamp(summary.n, summary.verdict)) return null
    return draft(
        kind = "picks",
        groupId = PICKS_GROUP_ID,
        label = "My picks",
        summaryN = summary.n,
        invested = summary.invested,
        back = summary.back,
        horizon = summary.horizon,
        verdict = summary.verdict,
        lines = pickLines(rows, summary.horizon),
    )
}

internal fun stampLabel(title: String): String {
    val stripped = title.replace(Regex("[\\p{Cntrl}|]"), " ").replace(Regex("\\s+"), " ").trim()
    val sample = stripped.contains("(sample)", ignoreCase = true)
    val name = stripped.replace(Regex("\\s*\\(sample\\)\\s*", RegexOption.IGNORE_CASE), " ").trim()
    val suffix = if (sample) SAMPLE_SUFFIX else ""
    val room = (LABEL_LIMIT - suffix.length).coerceAtLeast(1)
    val base = name.ifEmpty { "Group" }.take(room).trimEnd().ifEmpty { "Group" }
    return (base + suffix).take(LABEL_LIMIT)
}

private fun canStamp(calls: Int, verdict: Verdict): Boolean = calls > 0 && verdict != Verdict.TOO_FEW

private fun draft(
    kind: String,
    groupId: Long,
    label: String,
    summaryN: Int,
    invested: Double,
    back: Double,
    horizon: Horizon,
    verdict: Verdict,
    lines: List<ReceiptLine>,
) = ReceiptDraft(
    kind = kind,
    groupId = groupId,
    label = label,
    calls = summaryN,
    inUsd = shownDollars(invested),
    outUsd = shownDollars(back),
    horizon = horizon.wire(),
    verdict = verdict.wire(),
    hash = ReceiptHash.of(lines),
)

private fun shownDollars(amount: Double): Long = if (!amount.isFinite()) 0L else amount.roundToLong()

private fun callLines(calls: List<CallReport>, horizon: Horizon): List<ReceiptLine> =
    calls.mapNotNull { call -> line(call.mint, call.postedAt.epochSecond / 60, call.at(horizon)) }

private fun pickLines(rows: List<PickRow>, horizon: Horizon): List<ReceiptLine> =
    rows.mapNotNull { row ->
        val grade = row.grade?.horizons?.get(horizon) ?: return@mapNotNull null
        line(row.mint, row.at.epochSecond / 60, grade)
    }

private fun line(mint: String, postMinute: Long, grade: HorizonGrade): ReceiptLine? {
    val value = grade.value
    if (grade.state != GradeState.GRADED || value == null || !value.isFinite()) return null
    return ReceiptLine(mint, postMinute, value)
}

private fun CallReport.at(horizon: Horizon): HorizonGrade = when (horizon) {
    Horizon.H1 -> h1
    Horizon.D1 -> d1
    Horizon.D7 -> d7
}

private fun Horizon.wire(): String = when (this) {
    Horizon.H1 -> "1h"
    Horizon.D1 -> "1d"
    Horizon.D7 -> "7d"
}

private fun Verdict.wire(): String = when (this) {
    Verdict.NO_CAP -> "no_cap"
    Verdict.MID -> "mid"
    Verdict.CAP -> "cap"
    Verdict.TOO_FEW -> "too_few"
}
