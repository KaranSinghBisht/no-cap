package com.no_cap.core.grade

private const val STAKE = 10.0
private const val ENTRY_WINDOW_MINUTES = 60L
private const val DEAD_AFTER_SECONDS = 6 * 3_600L
private const val MINUTE = 60L
private const val HOUR = 3_600L

/** Grades one call from raw candles. Every grading rule lives here. */
object Grader {
    fun grade(candles: CandleSet, liquidityUsd: Double?, postMinute: Long): GradeResult {
        if (candles.minute.isEmpty() && candles.hour.isEmpty()) return empty(GradeState.UNKNOWN)
        val from = (postMinute + 1) * MINUTE
        val entry = candles.minute.firstOrNull { it.t >= from && it.t < from + ENTRY_WINDOW_MINUTES * MINUTE && it.open > 0 }
            ?: return empty(GradeState.NO_TRADES)
        val peak = peak(candles, entry)
        return GradeResult(
            state = GradeState.GRADED,
            entryPrice = entry.open,
            entryAt = entry.t,
            horizons = Horizon.entries.associateWith { horizon(it, candles, entry, liquidityUsd) },
            peakValue = peak?.let { STAKE * it.high / entry.open },
            peakAt = peak?.t,
        )
    }

    private fun empty(state: GradeState) = GradeResult(state, horizons = Horizon.entries.associateWith { HorizonGrade(state) })

    private fun horizon(h: Horizon, c: CandleSet, entry: Candle, liquidity: Double?): HorizonGrade {
        val target = entry.t + h.seconds
        if (target > c.asOf) return HorizonGrade(GradeState.TOO_NEW)
        val close = closeBy(target, entry, if (h == Horizon.H1) c.minute to MINUTE else c.hour to HOUR)
        val paper = STAKE * close / entry.open
        val lastTrade = c.lastTradeAt ?: maxOf(c.minute.lastOrNull()?.t ?: 0L, c.hour.lastOrNull()?.t ?: 0L)
        val dead = lastTrade < target - DEAD_AFTER_SECONDS
        // Unknown liquidity (CoinGecko has none for coins still on pump.fun's bonding curve, which always buys back):
        // keep the last-trade value. Known liquidity, even $0, applies the haircut.
        val value = if (dead && liquidity != null) sellable(paper, liquidity / 2) else paper
        return HorizonGrade(GradeState.GRADED, paper, value, dead)
    }

    /** Close of the latest candle that closes by [target] and after the entry; else the entry candle's close. */
    private fun closeBy(target: Long, entry: Candle, series: Pair<List<Candle>, Long>): Double {
        val (candles, length) = series
        val latest = candles.lastOrNull { it.t + length <= target }
        return if (latest != null && latest.t + length > entry.t) latest.close else entry.close
    }

    /** Selling [paper] dollars into a pool holding [q] dollars on its quote side. */
    private fun sellable(paper: Double, q: Double): Double = if (q <= 0.0) 0.0 else paper * q / (q + paper)

    private fun peak(c: CandleSet, entry: Candle): Candle? {
        val end = entry.t + Horizon.D7.seconds
        val firstFullHour = (entry.t + HOUR - 1) / HOUR * HOUR
        val pool = c.minute.filter { it.t >= entry.t && it.t < end } +
            c.hour.filter { it.t >= firstFullHour && it.t < end }
        return pool.maxByOrNull { it.high }
    }
}
