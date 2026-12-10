package com.no_cap.ui.telegram

import com.no_cap.grading.GradingEvent
import com.no_cap.grading.GradingPipeline
import com.no_cap.grading.GroupReport
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.MessageSource

const val NO_COIN_MESSAGE = "No coin addresses in the last 90 days, so nothing to grade"

/**
 * The sentence for a group whose posts had no coin address.
 * Null when there is a call, or an address that was a list or didn't resolve: those are verdicts.
 */
fun ownGroupNote(report: GroupReport): String? {
    val stats = report.stats
    val noAddress = report.totalBeforeCap == 0 && stats.lists == 0 && stats.unknown == 0
    return if (noAddress) NO_COIN_MESSAGE else null
}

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
