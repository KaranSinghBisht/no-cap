package com.no_cap.core.grade

/** One candle from `/v1/candles`: `[t, open, high, low, close, volumeUsd]`, `t` in Unix seconds. */
data class Candle(
    val t: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volumeUsd: Double,
)

/** The `/v1/candles` response body, minus the mint. */
data class CandleSet(
    val minute: List<Candle>,
    val hour: List<Candle>,
    val lastTradeAt: Long?,
    val asOf: Long,
)

enum class Horizon(val seconds: Long) { H1(3_600), D1(86_400), D7(604_800) }

enum class GradeState { GRADED, TOO_NEW, NO_TRADES, UNKNOWN }

/** One horizon of one call. [paper] is before the dead rule; [value] is after it. */
data class HorizonGrade(
    val state: GradeState,
    val paper: Double? = null,
    val value: Double? = null,
    val dead: Boolean = false,
)

/** The grade of one call. [peakValue] is what $10 would have been worth at the highest price. */
data class GradeResult(
    val state: GradeState,
    val entryPrice: Double? = null,
    val entryAt: Long? = null,
    val horizons: Map<Horizon, HorizonGrade>,
    val peakValue: Double? = null,
    val peakAt: Long? = null,
)
