package com.no_cap.tools.baseline

import com.no_cap.core.grade.CandleSet
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Grader
import com.no_cap.core.verdict.AgeBucket
import com.no_cap.tools.HOUR
import com.no_cap.tools.MINUTE
import com.no_cap.tools.Window
import com.no_cap.tools.coingecko.CandleWindows
import com.no_cap.tools.coingecko.CoinGeckoClient
import com.no_cap.tools.coingecko.Frame
import com.no_cap.tools.coingecko.Ohlcv
import com.no_cap.tools.coingecko.TokenInfo
import kotlin.random.Random

/** How one (token, call time) attempt ended. Only [Graded] counts towards the baseline. */
sealed interface PairOutcome {
    class Graded(val result: PairResult, val mint: String, val postMinute: Long, val candles: CandleSet) : PairOutcome
    /** No hour of the token fits the bucket and window with enough trading. */
    object NoActiveHour : PairOutcome
    /** No trade within 60 minutes of the call, so the app would not grade it either. */
    object NoEntry : PairOutcome
}

/**
 * Grades one random call exactly as the app does. The hourly candles come from one long history read of the token
 * (cut to the `/v1/candles` window with [CandleWindows]); minute candles and the last trade are fetched per call.
 */
class PairRunner(
    private val client: CoinGeckoClient,
    val window: Window,
    private val minHourVolume: Double,
) {
    /** Reads the token's hourly history once, then grades one random call in one of the [open] buckets it can serve. */
    fun run(token: TokenInfo, open: List<AgeBucket>, seed: Long): PairOutcome {
        val createdAt = requireNotNull(token.createdAt) { "token without a creation time" }
        val history = Ohlcv.history(client, token.mint, Frame.HOUR, window.generatedAt, window.from - HOUR, 3).candles
        val options = open.mapNotNull { b ->
            CallTimes.pick(Random(seed + b.ordinal), b, createdAt, history, window, minHourVolume)?.let { b to it }
        }
        if (options.isEmpty()) return PairOutcome.NoActiveHour
        val (bucket, callAt) = options[Random(seed).nextInt(options.size)]
        val postMinute = callAt / MINUTE
        val minute = CandleWindows.minute(
            Ohlcv.fetch(client, token.mint, Frame.MINUTE, CandleWindows.minuteBefore(postMinute), 126), postMinute,
        )
        val hour = CandleWindows.hour(history, postMinute)
        val probe = Grader.grade(CandleWindows.build(minute, hour, null, window.generatedAt), token.liquidityUsd, postMinute)
        if (probe.state != GradeState.GRADED) return PairOutcome.NoEntry
        val candles = CandleWindows.build(minute, hour, Ohlcv.lastTradeAt(client, token.mint), window.generatedAt)
        val grade = Grader.grade(candles, token.liquidityUsd, postMinute)
        return PairOutcome.Graded(PairResult(bucket, grade), token.mint, postMinute, candles)
    }

    /** The same grade input fetched the way the server does it (three calls); null when it matches [candles]. */
    fun mismatch(outcome: PairOutcome.Graded): String? {
        val direct = Ohlcv.fetchCandleSet(client, outcome.mint, outcome.postMinute, window.generatedAt)
        return if (direct == outcome.candles) null else describe(direct, outcome.candles)
    }

    private fun describe(a: CandleSet, b: CandleSet) =
        "minute ${a.minute.size}/${b.minute.size}, hour ${a.hour.size}/${b.hour.size}, lastTradeAt ${a.lastTradeAt}/${b.lastTradeAt}"
}
