package com.no_cap.tools.snapshot

import com.no_cap.core.calls.Call
import com.no_cap.core.calls.CallStats
import com.no_cap.core.calls.CallsResult
import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.GroupVerdict
import com.no_cap.tools.sample.SampleGroup
import java.time.Instant

internal data class GradedCallRow(
    val call: Call,
    val info: ResolvedToken?,
    val grade: GradeResult?,
)

internal fun buildReportFile(
    group: SampleGroup,
    rule: String?,
    built: CallsResult,
    graded: List<GradedCallRow>,
    read: ReadFacts,
    verdict: GroupVerdict,
    savedAt: Instant,
): ReportFile = ReportFile(
    groupId = group.id,
    title = group.title,
    isChannel = false,
    memberCount = null,
    rule = rule,
    verdict = verdict.verdict.name,
    summary = verdict.summary.toFile(),
    headline = verdict.headline(),
    braggingCheck = verdict.braggingCheck(),
    lists = built.stats.lists,
    warnings = built.stats.warnings,
    tickerOnly = built.stats.tickerOnly,
    unknown = built.stats.unknown,
    capped = built.capped,
    totalBeforeCap = built.totalBeforeCap,
    calls = graded.map(::callFile),
    postsRead = read.posts,
    postsWithAddress = read.postsWithAddress,
    distinctAddresses = read.distinctAddresses,
    resolvedCoins = read.resolvedCoins,
    unknownOrQuote = read.unknownOrQuote,
    hosts = read.hosts.map { HostCountFile(it.host, it.count) },
    savedAt = savedAt.toEpochMilli(),
)

private fun com.no_cap.core.verdict.GroupSummary.toFile() = SummaryFile(
    n, invested, back, median, best, worst, upCount, doubledCount, horizon.name,
)

private fun callFile(row: GradedCallRow): CallFile {
    val grade = row.grade
    val none = HorizonFile(GradeState.UNKNOWN.name)
    fun at(h: Horizon) = (grade?.horizons?.get(h) ?: HorizonGrade(GradeState.UNKNOWN)).toFile()
    return CallFile(
        mint = row.call.mint,
        symbol = row.info?.symbol,
        name = row.info?.name,
        logoUrl = row.info?.logoUrl,
        postedAt = row.call.postedAt.toEpochMilli(),
        state = (grade?.state ?: GradeState.UNKNOWN).name,
        entryPrice = grade?.entryPrice,
        h1 = at(Horizon.H1),
        d1 = at(Horizon.D1),
        d7 = at(Horizon.D7),
        peakValue = grade?.peakValue,
        failed = grade == null,
    )
}

private fun HorizonGrade.toFile() = HorizonFile(state.name, paper, value, dead)