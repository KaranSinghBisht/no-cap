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

    override suspend fun newCalls(): List<LiveCall> {
        retry = null
        val notified = store.notifiedMints(now())
        val out = ArrayList<LiveCall>()
        for (pick in picks) out += one(pick, notified)
        return out
    }

    private suspend fun one(pick: AlertPick, notified: Set<String>): List<LiveCall> {
        val mark = store.watermark(pick.id)
        if (mark == null) {
            store.saveWatermark(pick.id, now().epochSecond)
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
            return emptyList()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            return emptyList()
        }
        store.saveWatermark(pick.id, now().epochSecond)
        return found
    }

    private fun noteRetry(error: ApiError) {
        if (error is ApiError.Offline || error is ApiError.RateLimited) retry = error
    }
}
