package com.no_cap.core.wallet

import java.time.Duration
import java.time.Instant

/** The first BUY of a mint in 30 days; graded later exactly like a call. */
data class Pick(val mint: String, val at: Instant)

/** The most picks kept, the same cap as a group's calls. */
const val MAX_PICKS = 150

/**
 * Turns the wallet's trades into picks. A pick is the first BUY of a mint with no other BUY of it
 * in the previous 30 days — the same rule a group's calls follow. SELLs are ignored. At most
 * [MAX_PICKS] are kept, spread evenly over time with the same rule CallBuilder uses.
 *
 * The app grades each pick exactly like a call, with `postMinute = at.epochSecond / 60`.
 */
object Picks {
    private val REPEAT_WINDOW = Duration.ofDays(30)

    fun fromTrades(trades: List<WalletTrade>): List<Pick> {
        val lastBuy = HashMap<String, Instant>()
        val picks = ArrayList<Pick>()
        val buys = trades.filter { it.side == Side.BUY }
            .sortedWith(compareBy<WalletTrade> { it.at }.thenBy { it.tx })
        for (trade in buys) {
            val last = lastBuy[trade.mint]
            if (last == null || Duration.between(last, trade.at) > REPEAT_WINDOW) {
                picks += Pick(trade.mint, trade.at)
            }
            lastBuy[trade.mint] = trade.at
        }
        return spread(picks)
    }

    /** Keeps [MAX_PICKS] picks spread evenly over time, always including the first and last. */
    private fun spread(picks: List<Pick>): List<Pick> {
        if (picks.size <= MAX_PICKS) return picks
        val last = picks.size - 1
        return List(MAX_PICKS) { i -> picks[i * last / (MAX_PICKS - 1)] }
    }
}
