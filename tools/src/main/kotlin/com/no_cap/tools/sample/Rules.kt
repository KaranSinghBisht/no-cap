package com.no_cap.tools.sample

import com.no_cap.core.grade.Candle
import com.no_cap.tools.DAY
import com.no_cap.tools.HOUR
import com.no_cap.tools.MINUTE
import java.util.Locale

private fun usd(x: Double) = "$" + String.format(Locale.US, "%,.0f", x)

/**
 * Each rule detector turns real candles into the Unix second a call is posted, or null.
 * The rule text is built from the same numbers the detector uses, so the two cannot drift apart.
 */

/** Calls a new pump.fun token the minute its volume since launch passes [volumeUsd], if within its first hour. */
data class EarlyBirdRule(val volumeUsd: Double = 50_000.0) {
    val text = "Among new pump.fun tokens CoinGecko lists, calls a token the minute its trading volume since launch passes ${usd(volumeUsd)}, " +
        "if that happens within its first hour."

    /** [minute] holds the token's minute candles from launch ([createdAt]). Posts when the crossing minute ends. */
    fun detect(minute: List<Candle>, createdAt: Long): Long? {
        val launchMinute = createdAt / MINUTE * MINUTE
        var total = 0.0
        for (c in minute.filter { it.t >= launchMinute }.sortedBy { it.t }) {
            if (c.t + MINUTE > createdAt + HOUR) return null
            total += c.volumeUsd
            if (total >= volumeUsd) return c.t + MINUTE
        }
        return null
    }
}

/** Calls a token under a day old the first minute its price is at least [ratio] times its price an hour earlier. */
data class PumpChaserRule(val ratio: Double = 2.0) {
    val text = "Among new tokens CoinGecko lists, calls a token under a day old the first minute its price is at least ${ratioWords()} what it was an hour earlier."

    private fun ratioWords() = if (ratio == 2.0) "twice" else "${String.format(Locale.US, "%.2f", ratio).trimEnd('0').trimEnd('.')} times"

    /** Price at a minute's end is that candle's close. The price an hour earlier is the close of the latest candle ending by then. */
    fun detect(minute: List<Candle>, createdAt: Long): Long? {
        val sorted = minute.sortedBy { it.t }
        for (c in sorted) {
            val postedAt = c.t + MINUTE
            if (postedAt - createdAt >= DAY) return null
            val before = sorted.lastOrNull { it.t + MINUTE <= postedAt - HOUR } ?: continue
            if (before.close > 0 && c.close >= ratio * before.close) return postedAt
        }
        return null
    }
}

/**
 * Calls a token more than 7 days old the first hour its hourly volume passes [volumeUsd], if every hour of the
 * [quietHours] before was under it. [coveredFrom] is where [hour] is known to be complete; earlier history is unknown.
 */
data class VolumeWatchRule(val volumeUsd: Double = 250_000.0, val quietHours: Int = 48) {
    val text = "Among tokens CoinGecko lists, calls a token more than 7 days old the first hour its trading volume for the hour passes ${usd(volumeUsd)}, " +
        "if every hour of the $quietHours before stayed under that."

    fun detect(hour: List<Candle>, createdAt: Long, coveredFrom: Long): Long? {
        val sorted = hour.sortedBy { it.t }
        for (c in sorted) {
            val postedAt = c.t + HOUR
            if (c.volumeUsd < volumeUsd || postedAt - createdAt <= 7 * DAY) continue
            val quietFrom = c.t - quietHours * HOUR
            if (quietFrom < coveredFrom) continue
            if (sorted.none { it.t in quietFrom until c.t && it.volumeUsd >= volumeUsd }) return postedAt
        }
        return null
    }
}
