package com.no_cap.ui.groups

import com.no_cap.data.api.ApiError
import com.no_cap.data.sample.SampleSource
import com.no_cap.grading.GradingEvent
import com.no_cap.grading.GradingPipeline
import com.no_cap.grading.GroupReport
import com.no_cap.telegram.MessageSource
import com.no_cap.ui.telegram.gradePicked
import kotlinx.coroutines.CancellationException

internal suspend fun gradeOwnChat(
    id: Long,
    epoch: Int,
    liveEpoch: () -> Int,
    row: GroupRow?,
    source: MessageSource?,
    pipeline: GradingPipeline?,
    setStatus: (Long, RowStatus) -> Unit,
    publish: suspend (Long, GroupReport) -> Unit,
) {
    if (row == null || source == null || pipeline == null) return
    val keep = row.status is RowStatus.Done
    try {
        gradePicked(source, listOf(row.group), pipeline) { _, event ->
            if (epoch != liveEpoch()) return@gradePicked
            when (event) {
                is GradingEvent.Progress -> if (!keep) setStatus(id, RowStatus.Grading(event.done, event.total, event.phase))
                is GradingEvent.Finished -> publish(id, event.report)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiError) {
        if (epoch == liveEpoch() && !keep) setStatus(id, RowStatus.Failed(e.message ?: "Failed"))
    } catch (e: Exception) {
        if (epoch == liveEpoch() && !keep) setStatus(id, RowStatus.Failed("Couldn't grade this group"))
    }
}

internal suspend fun gradeSampleChat(
    id: Long,
    row: GroupRow?,
    source: SampleSource?,
    pipeline: GradingPipeline?,
    setStatus: (Long, RowStatus) -> Unit,
    publish: suspend (Long, GroupReport) -> Unit,
) {
    if (row == null || row.yours || source == null || pipeline == null) return
    val keep = row.status is RowStatus.Done
    if (!keep) setStatus(id, RowStatus.Grading(0, 0))
    try {
        pipeline.run(source, row.group, row.rule).collect { event ->
            when (event) {
                is GradingEvent.Progress -> if (!keep) setStatus(id, RowStatus.Grading(event.done, event.total, event.phase))
                is GradingEvent.Finished -> publish(id, event.report)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiError) {
        if (!keep) setStatus(id, RowStatus.Failed(e.message ?: "Failed"))
    } catch (e: Exception) {
        if (!keep) setStatus(id, RowStatus.Failed("Couldn't grade this group"))
    }
}
