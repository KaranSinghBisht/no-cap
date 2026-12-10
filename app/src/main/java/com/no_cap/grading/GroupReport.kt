package com.no_cap.grading

import com.no_cap.core.calls.CallStats
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.GroupSummary
import com.no_cap.core.verdict.Verdict
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.ReadStop
import java.time.Instant

/** One call as the screen shows it. [failed] is true when its prices could not be fetched. */
data class CallReport(
    val mint: String,
    val symbol: String?,
    val name: String?,
    val logoUrl: String?,
    val postedAt: Instant,
    val state: GradeState,
    val entryPrice: Double?,
    val h1: HorizonGrade,
    val d1: HorizonGrade,
    val d7: HorizonGrade,
    val peakValue: Double?,
    val failed: Boolean = false,
)

/** How many links used a host. [host] is a name such as `t.me`, never a URL. */
data class HostCount(val host: String, val count: Int)

/**
 * What was read in one group.
 * Counts and host names only: no message text and no sender.
 */
data class ReadFacts(
    val posts: Int,
    val postsWithAddress: Int,
    val distinctAddresses: Int,
    val resolvedCoins: Int,
    val unknownOrQuote: Int,
    val hosts: List<HostCount>,
    /** Newest message Telegram returned, of any kind. Null when nothing came back. */
    val newestAt: Instant? = null,
    /** Messages of any kind seen, not only text posts. */
    val messagesSeen: Int = 0,
    /** Why reading stopped. Null for a source that does not record it. */
    val stop: ReadStop? = null,
)

/** The result for one group. */
data class GroupReport(
    val group: GroupInfo,
    val rule: String?,
    val verdict: Verdict,
    val summary: GroupSummary,
    val headline: String,
    val braggingCheck: String,
    val stats: CallStats,
    val capped: Boolean,
    val totalBeforeCap: Int,
    val calls: List<CallReport>,
    val read: ReadFacts = ReadFacts(0, 0, 0, 0, 0, emptyList()),
) {
    val failedCount: Int get() = calls.count { it.failed }
}

sealed interface GradingEvent {
    /** [done] of [total] calls graded. [total] is 0 until the calls are known. */
    data class Progress(val done: Int, val total: Int) : GradingEvent
    data class Finished(val report: GroupReport) : GradingEvent
}
