package com.no_cap.ui.groups

import com.no_cap.data.api.NoCapApi
import com.no_cap.ui.common.motion.NO_LIVE_CALLS
import com.no_cap.ui.common.motion.TickerCall
import com.no_cap.ui.common.motion.tickerLines
import kotlinx.coroutines.CancellationException

/** What the groups ticker is allowed to show. [Off] draws nothing. */
sealed interface LiveFeed {
    data object Off : LiveFeed
    data object Quiet : LiveFeed
    data class Lines(val lines: List<String>) : LiveFeed
}

fun quietLine(): String = NO_LIVE_CALLS

/**
 * Real calls from `sampleLive`, or [LiveFeed.Off] when the request fails.
 * An empty hour is [LiveFeed.Quiet]. Nothing here is invented.
 */
suspend fun fetchLiveFeed(api: NoCapApi, nowSec: Long = System.currentTimeMillis() / 1000): LiveFeed {
    return try {
        val live = api.sampleLive()
        val calls = live.calls.map { TickerCall(it.symbol, it.mint, it.calledAt) }
        val lines = tickerLines(live.group.title, calls, nowSec)
        if (lines.isEmpty()) LiveFeed.Quiet else LiveFeed.Lines(lines)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        LiveFeed.Off
    }
}
