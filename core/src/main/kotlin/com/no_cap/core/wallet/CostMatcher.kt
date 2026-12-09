package com.no_cap.core.wallet

import com.no_cap.core.calls.Call
import java.time.Duration
import java.time.Instant

/** One position: a run of buys of a mint credited to [groupId], closed by selling back to dust. */
data class Position(
    val mint: String,
    val groupId: Long,
    val bought: Double,
    val sold: Double,
    val left: Double,
    val leftUnknown: Boolean,
    val sharedCredit: Boolean,
) {
    /** What following the group made you on this position; positive is a gain. */
    val result: Double get() = sold + left - bought
}

/** One group's positions summed. */
data class GroupCost(
    val groupId: Long,
    val positions: Int,
    val bought: Double,
    val sold: Double,
    val left: Double,
    val result: Double,
    val sharedCredit: Int,
)

/** All groups summed. */
data class Totals(
    val positions: Int,
    val bought: Double,
    val sold: Double,
    val left: Double,
    val result: Double,
    val sharedCredit: Int,
)

/** Positions dropped because the mint was already held, or its tokens arrived by transfer. */
data class Skips(val alreadyHeld: Int, val transferred: Int)

/**
 * What following the groups cost you. Numbers only; the app writes the words
 * ("you bought after they posted", never "because").
 */
data class CostReport(
    val positions: List<Position>,
    val groups: List<GroupCost>,
    val totals: Totals,
    val skips: Skips,
)

/**
 * Attributes the wallet's trades to the groups whose calls preceded them. A buy is credited to a
 * group that called the mint in the 60 minutes before it; the position opens for the latest such
 * call (ties to the lower group id) and is marked shared when several groups qualify.
 *
 * A mint is skipped as already held when its first trade is a sell, or when tokens bought before
 * the call were still held when the credited buy came: we can't tell which tokens were sold later.
 */
object CostMatcher {
    private val CREDIT_WINDOW = Duration.ofMinutes(60)
    private const val DUST = 0.01
    private const val NONE = 1e-9

    /** [valueNow] is what holding that many tokens of a mint is worth now, after any liquidity limit; null if unknown. */
    fun match(
        trades: List<WalletTrade>,
        calls: List<Call>,
        valueNow: (mint: String, tokens: Double) -> Double?,
    ): CostReport {
        val sorted = trades.sortedWith(compareBy<WalletTrade> { it.at }.thenBy { it.tx })
        val ledger = Ledger(calls.groupBy { it.mint }, alreadyHeld(sorted).toMutableSet())
        sorted.forEach(ledger::apply)
        val positions = (ledger.done + ledger.open.values.sortedBy { it.mint })
            .filter { it.mint !in ledger.transferred }
            .map { finalize(it, valueNow) }
        return report(positions, ledger.held.size, ledger.transferred.size)
    }

    private data class Credit(val groupId: Long, val shared: Boolean)

    private fun credit(mint: String, at: Instant, callsByMint: Map<String, List<Call>>): Credit? {
        val from = at.minus(CREDIT_WINDOW)
        val qualifying = callsByMint[mint].orEmpty()
            .filter { !it.postedAt.isBefore(from) && !it.postedAt.isAfter(at) }
        if (qualifying.isEmpty()) return null
        val latest = qualifying.maxOf { it.postedAt }
        val winners = qualifying.filter { it.postedAt == latest }
        return Credit(winners.minOf { it.groupId }, qualifying.map { it.groupId }.toSet().size > 1)
    }

    private class OpenPosition(
        val mint: String,
        val groupId: Long,
        val sharedCredit: Boolean,
        var bought: Double,
        var tokensBought: Double,
    ) {
        var sold = 0.0
        var tokensSold = 0.0
    }

    /** Walks the trades in time order, keeping open positions and tokens held outside any credited position. */
    private class Ledger(private val callsByMint: Map<String, List<Call>>, val held: MutableSet<String>) {
        val open = HashMap<String, OpenPosition>()
        val done = ArrayList<OpenPosition>()
        val transferred = HashSet<String>()
        private val loose = HashMap<String, Double>()

        fun apply(trade: WalletTrade) {
            if (trade.mint in held || trade.mint in transferred) return
            if (trade.side == Side.BUY) buy(trade) else sell(trade)
        }

        private fun buy(trade: WalletTrade) {
            open[trade.mint]?.let {
                it.bought += trade.usd
                it.tokensBought += trade.tokenAmount
                return
            }
            val credit = credit(trade.mint, trade.at, callsByMint)
            when {
                credit == null -> loose[trade.mint] = (loose[trade.mint] ?: 0.0) + trade.tokenAmount
                (loose[trade.mint] ?: 0.0) > NONE -> held += trade.mint
                else -> open[trade.mint] = OpenPosition(trade.mint, credit.groupId, credit.shared, trade.usd, trade.tokenAmount)
            }
        }

        private fun sell(trade: WalletTrade) {
            val pos = open[trade.mint]
            if (pos == null) {
                loose[trade.mint] = maxOf(0.0, (loose[trade.mint] ?: 0.0) - trade.tokenAmount)
                return
            }
            pos.sold += trade.usd
            pos.tokensSold += trade.tokenAmount
            when {
                pos.tokensSold > pos.tokensBought * (1 + DUST) -> {
                    transferred += trade.mint
                    open.remove(trade.mint)
                }
                pos.tokensSold >= pos.tokensBought * (1 - DUST) -> {
                    open.remove(trade.mint)
                    done += pos
                }
            }
        }
    }

    private fun finalize(p: OpenPosition, valueNow: (String, Double) -> Double?): Position {
        val remaining = maxOf(0.0, p.tokensBought - p.tokensSold)
        val value = if (remaining <= NONE) 0.0 else valueNow(p.mint, remaining)
        return Position(
            mint = p.mint,
            groupId = p.groupId,
            bought = p.bought,
            sold = p.sold,
            left = value ?: 0.0,
            leftUnknown = value == null,
            sharedCredit = p.sharedCredit,
        )
    }

    /** A mint whose first trade is a SELL was already held before the list begins. */
    private fun alreadyHeld(sorted: List<WalletTrade>): Set<String> {
        val seen = HashSet<String>()
        val held = HashSet<String>()
        for (trade in sorted) {
            if (!seen.add(trade.mint)) continue
            if (trade.side == Side.SELL) held += trade.mint
        }
        return held
    }

    private fun report(positions: List<Position>, alreadyHeld: Int, transferred: Int): CostReport {
        val groups = positions.groupBy { it.groupId }.toSortedMap().map { (g, ps) ->
            GroupCost(
                groupId = g,
                positions = ps.size,
                bought = ps.sumOf { it.bought },
                sold = ps.sumOf { it.sold },
                left = ps.sumOf { it.left },
                result = ps.sumOf { it.result },
                sharedCredit = ps.count { it.sharedCredit },
            )
        }
        val totals = Totals(
            positions = positions.size,
            bought = positions.sumOf { it.bought },
            sold = positions.sumOf { it.sold },
            left = positions.sumOf { it.left },
            result = positions.sumOf { it.result },
            sharedCredit = positions.count { it.sharedCredit },
        )
        return CostReport(positions, groups, totals, Skips(alreadyHeld, transferred))
    }
}
