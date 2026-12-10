package com.no_cap.alerts

import com.no_cap.data.api.ApiError
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.store.NoCapStore
import com.no_cap.telegram.MessageSource
import kotlinx.coroutines.CancellationException
import java.time.Instant

/**
 * New coin calls in the groups and public channels the user picked.
 * The first run for a group only stores a watermark, so old posts do not alert.
 * A failure in one group, including a Telegram flood wait, skips that group and leaves its watermark.
 */
private const val REASON_LIMIT = 80

class OwnGroupsAlertSource(
    messages: MessageSource,
    api: NoCapApi,
    private val store: NoCapStore,
    private val picks: List<AlertPick>,
    private val now: () -> Instant = Instant::now,
) : AlertSource {
    private val finder = OwnCallFinder(messages, api, now)

    /** Set when a group hit an offline server or a rate limit. Other groups are still returned. */
    var retry: ApiError? = null
        private set

    /** What the last [newCalls] did, for the line under the alerts switch. */
    var readGroups = 0
        private set
    var startedGroups = 0
        private set
    var foundCalls = 0
        private set
    var trouble: String? = null
        private set

    override suspend fun newCalls(): List<LiveCall> {
        retry = null
        readGroups = 0
        startedGroups = 0
        foundCalls = 0
        trouble = null
        val notified = store.notifiedMints(now())
        val out = ArrayList<LiveCall>()
        for (pick in picks) out += one(pick, notified)
        foundCalls = out.size
        return out
    }

    private suspend fun one(pick: AlertPick, notified: Set<String>): List<LiveCall> {
        val mark = store.watermark(pick.id)
        if (mark == null) {
            store.saveWatermark(pick.id, now().epochSecond)
            startedGroups += 1
            return emptyList()
        }
        return read(pick, mark, notified)
    }

    private suspend fun read(pick: AlertPick, mark: Long, notified: Set<String>): List<LiveCall> {
        val found = try {
            finder.find(pick, mark, store.report(pick.id)?.report, notified)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            noteRetry(e)
            trouble = "The price server didn't answer for one group."
            return emptyList()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            trouble = "Couldn't read one group: " + shortReason(e)
            return emptyList()
        }
        // The watermark follows the newest post that was read, not the clock.
        // A post this read didn't get (Telegram answered late, or the clocks differ) is still new next time.
        val newest = found.newestAt
        if (newest != null && newest > mark) store.saveWatermark(pick.id, newest)
        readGroups += 1
        return found.calls
    }

    /** The error's own words, cut short. Telegram's errors are codes such as FLOOD_WAIT, never message text. */
    private fun shortReason(error: Exception): String {
        val words = error.message?.trim().orEmpty().ifEmpty { error.javaClass.simpleName }
        return words.take(REASON_LIMIT)
    }

    private fun noteRetry(error: ApiError) {
        if (error is ApiError.Offline || error is ApiError.RateLimited) retry = error
    }
}
