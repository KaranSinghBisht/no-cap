package com.no_cap.telegram.tdlib

import com.no_cap.telegram.HistoryScan
import com.no_cap.telegram.RawPost
import com.no_cap.telegram.ReadStop
import kotlinx.coroutines.delay
import org.drinkless.tdlib.TdApi
import java.time.Instant

/**
 * Reads one chat from newest to oldest. Counts every message, not only text posts.
 * Does not open, join, or mark anything read. Bot posts are kept and marked.
 */
internal class HistoryReader(private val client: TdClient, private val filter: PostFilter) {
    suspend fun read(
        groupId: Long,
        since: Instant,
        resumeFrom: Long?,
        cap: Int = MAX_MESSAGES,
        emit: suspend (RawPost) -> Unit,
    ): HistoryScan {
        val limit = cap.coerceIn(1, MAX_MESSAGES)
        var fromId = resumeFrom ?: 0L
        var seen = 0
        var newest: Instant? = null
        var oldest: Instant? = null
        while (seen < limit) {
            val messages = page(groupId, fromId) ?: return finished(newest, oldest, seen, ReadStop.END)
            if (newest == null) newest = Instant.ofEpochSecond(messages.first().date.toLong())
            val step = takePage(messages, since, seen, limit, emit)
            seen = step.seen
            if (step.oldest != null) oldest = step.oldest
            if (step.reason != null) return finished(newest, oldest, seen, step.reason)
            fromId = messages.last().id
            delay(PAGE_PAUSE_MS)
        }
        return finished(newest, oldest, seen, ReadStop.CAP)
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
        cap: Int,
        emit: suspend (RawPost) -> Unit,
    ): Step {
        val cutoff = messages.indexOfFirst { it.date.toLong() < since.epochSecond }
        if (cutoff == 0) return Step(if (seen == 0) messages.size else seen, ReadStop.AGE, null)
        val window = if (cutoff < 0) messages else messages.subList(0, cutoff)
        return emitWindow(window, seen, cutoff >= 0, cap, emit)
    }

    private suspend fun emitWindow(
        messages: List<TdApi.Message>,
        seen: Int,
        hitAge: Boolean,
        cap: Int,
        emit: suspend (RawPost) -> Unit,
    ): Step {
        var count = seen
        var oldest: Instant? = null
        for (message in messages) {
            if (count >= cap) return Step(count, ReadStop.CAP, oldest)
            count++
            oldest = Instant.ofEpochSecond(message.date.toLong())
            emitKept(message, emit)
            if (count >= cap) return Step(count, ReadStop.CAP, oldest)
        }
        return Step(count, if (hitAge) ReadStop.AGE else null, oldest)
    }

    private suspend fun emitKept(message: TdApi.Message, emit: suspend (RawPost) -> Unit) {
        when (val decision = filter.classify(message)) {
            PostDecision.Drop -> Unit
            is PostDecision.Keep -> PostMapper.toRawPost(message, decision.fromBot)?.let { emit(it) }
        }
    }

    private fun finished(newest: Instant?, oldest: Instant?, seen: Int, stop: ReadStop) = HistoryScan(
        newestAt = newest,
        messagesSeen = seen,
        stop = stop,
        oldestAt = oldest.takeIf { stop == ReadStop.CAP },
    )

    private data class Step(val seen: Int, val reason: ReadStop?, val oldest: Instant?)

    private companion object {
        const val PAGE_SIZE = 100
        const val MAX_MESSAGES = 3000
        const val PAGE_PAUSE_MS = 300L
    }
}
