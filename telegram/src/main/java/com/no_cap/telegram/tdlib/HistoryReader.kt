package com.no_cap.telegram.tdlib

import com.no_cap.telegram.HistoryScan
import com.no_cap.telegram.RawPost
import com.no_cap.telegram.ReadStop
import kotlinx.coroutines.delay
import org.drinkless.tdlib.TdApi
import java.time.Instant

/**
 * Reads one chat from newest to oldest. Counts every message, not only text posts.
 * Does not open, join, or mark anything read.
 */
internal class HistoryReader(private val client: TdClient, private val filter: PostFilter) {
    suspend fun read(
        groupId: Long,
        since: Instant,
        resumeFrom: Long?,
        emit: suspend (RawPost) -> Unit,
    ): HistoryScan {
        var fromId = resumeFrom ?: 0L
        var seen = 0
        var newest: Instant? = null
        while (seen < MAX_MESSAGES) {
            val messages = page(groupId, fromId) ?: return HistoryScan(newest, seen, ReadStop.END)
            if (newest == null) newest = Instant.ofEpochSecond(messages.first().date.toLong())
            val step = takePage(messages, since, seen, emit)
            seen = step.seen
            if (step.reason != null) return HistoryScan(newest, seen, step.reason)
            fromId = messages.last().id
            delay(PAGE_PAUSE_MS)
        }
        return HistoryScan(newest, seen, ReadStop.CAP)
    }

    private suspend fun page(groupId: Long, fromId: Long): List<TdApi.Message>? {
        val loaded = FloodWait.retry { client.send(TdApi.GetChatHistory(groupId, fromId, 0, PAGE_SIZE, false)) }
        val messages = loaded.messages.filter { it.id != fromId }
        return messages.ifEmpty { null }
    }

    private suspend fun takePage(
        messages: List<TdApi.Message>,
        since: Instant,
        seen: Int,
        emit: suspend (RawPost) -> Unit,
    ): Step {
        val cutoff = messages.indexOfFirst { it.date.toLong() < since.epochSecond }
        if (cutoff == 0) return Step(if (seen == 0) messages.size else seen, ReadStop.AGE)
        return emitWindow(if (cutoff < 0) messages else messages.subList(0, cutoff), seen, cutoff >= 0, emit)
    }

    private suspend fun emitWindow(
        messages: List<TdApi.Message>,
        seen: Int,
        hitAge: Boolean,
        emit: suspend (RawPost) -> Unit,
    ): Step {
        var count = seen
        for (message in messages) {
            if (count >= MAX_MESSAGES) return Step(count, ReadStop.CAP)
            count++
            if (filter.keep(message)) PostMapper.toRawPost(message)?.let { emit(it) }
            if (count >= MAX_MESSAGES) return Step(count, ReadStop.CAP)
        }
        return Step(count, if (hitAge) ReadStop.AGE else null)
    }

    private data class Step(val seen: Int, val reason: ReadStop?)

    private companion object {
        const val PAGE_SIZE = 100
        const val MAX_MESSAGES = 3000
        const val PAGE_PAUSE_MS = 300L
    }
}
