package com.no_cap.ui.telegram

import com.no_cap.grading.GradingEvent
import com.no_cap.grading.GradingPipeline
import com.no_cap.grading.GroupReport
import com.no_cap.grading.HostCount
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.MessageSource
import java.time.Instant

/**
 * The sentence for a group whose posts gave no call.
 * Null when there is a call, or an address that was a list or didn't resolve: those are verdicts.
 */
fun ownGroupNote(report: GroupReport): String? {
    val stats = report.stats
    val noAddress = report.totalBeforeCap == 0 && stats.lists == 0 && stats.unknown == 0
    return if (noAddress) readNote(report) else null
}

/** What was read, for a group with nothing to grade. */
fun readNote(report: GroupReport, now: Instant = Instant.now()): String {
    val read = report.read
    val stats = report.stats
    if (read.stop != null && read.posts == 0) return readFactsLine(read, now)
    val posts = if (read.posts == 1) "1 post" else "${groupedCount(read.posts)} posts"
    val first = if (read.stop == null) "Read $posts from the last 90 days." else readFactsBody(read, now)
    val parts = mutableListOf(
        first,
        "${read.postsWithAddress} had a coin address we could resolve.",
    )
    if (stats.tickerOnly > 0) parts += "${stats.tickerOnly} named only a ticker."
    if (stats.warnings > 0) parts += "${stats.warnings} warned against a coin."
    if (read.unknownOrQuote == 1) parts += "1 was an unknown or quote coin."
    else if (read.unknownOrQuote > 1) parts += "${read.unknownOrQuote} were unknown or quote coins."
    if (read.hosts.isNotEmpty()) parts += "Most links go to: ${hostBits(read.hosts)}."
    return appendBot(parts.joinToString(" "), read)
}

/** One small line for a group page that has calls. */
fun postsReadLine(report: GroupReport): String {
    val read = report.read
    val posts = if (read.posts == 1) "1 post" else "${groupedCount(read.posts)} posts"
    val since = coveredSince(read)?.let { " since $it" }.orEmpty()
    val graded = report.calls.size
    val calls = if (graded == 1) "1 call graded" else "${groupedCount(graded)} calls graded"
    val base = "Read $posts$since · ${groupedCount(read.postsWithAddress)} with a coin address · $calls"
    return appendBot(base, read)
}

private fun hostBits(hosts: List<HostCount>): String =
    hosts.joinToString(", ") { "${it.host} (${it.count})" }

/** True when the row should show a grade. A group with no coin addresses is not a verdict. */
fun presentsVerdict(report: GroupReport): Boolean = ownGroupNote(report) == null

/**
 * Grades [groups] in order through [pipeline], using [source] for history.
 * The first event for each group is progress with nothing counted yet, so the screen can show that history is loading.
 */
suspend fun gradePicked(
    source: MessageSource,
    groups: List<GroupInfo>,
    pipeline: GradingPipeline,
    onEvent: suspend (GroupInfo, GradingEvent) -> Unit = { _, _ -> },
): List<GroupReport> {
    val reports = ArrayList<GroupReport>(groups.size)
    for (group in groups) {
        onEvent(group, GradingEvent.Progress(0, 0))
        pipeline.run(source, group, null).collect { event ->
            onEvent(group, event)
            if (event is GradingEvent.Finished) reports += event.report
        }
    }
    return reports
}
