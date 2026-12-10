package com.no_cap.ui.common.motion

import com.no_cap.ui.common.shortMint
import com.no_cap.ui.common.shownCoinName

const val NO_LIVE_CALLS = "No live calls in the last hour"

/** One real call from `sampleLive`. [calledAtSec] is Unix seconds. */
data class TickerCall(val symbol: String?, val mint: String, val calledAtSec: Long)

/**
 * "Early Birds (sample) called $SMOL 3 min ago".
 * Newest first. A missing symbol uses the short mint, never an invented ticker.
 * Empty when there are no calls.
 */
fun tickerLines(title: String, calls: List<TickerCall>, nowSec: Long): List<String> {
    val name = sampleTitle(title)
    return calls.sortedByDescending { it.calledAtSec }.map { call ->
        val mins = minutesAgo(nowSec, call.calledAtSec)
        "$name called ${tickerSymbol(call)} $mins min ago"
    }
}

fun sampleTitle(title: String): String {
    val trimmed = title.trim()
    if (trimmed.contains("(sample)", ignoreCase = true)) return trimmed
    return "$trimmed (sample)"
}

fun minutesAgo(nowSec: Long, calledAtSec: Long): Long = ((nowSec - calledAtSec) / 60L).coerceAtLeast(0L)

fun tickerSymbol(call: TickerCall): String {
    val symbol = shownCoinName(call.symbol) ?: return shortMint(call.mint)
    return if (symbol.startsWith("$")) symbol else "$$symbol"
}
