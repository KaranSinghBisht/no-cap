package com.no_cap.tools.baseline

import com.no_cap.core.grade.Candle
import com.no_cap.core.verdict.AgeBucket
import com.no_cap.tools.DAY
import com.no_cap.tools.HOUR
import com.no_cap.tools.MINUTE
import com.no_cap.tools.Window
import kotlin.random.Random

/** The call times (whole minutes, Unix seconds) at which a token of a given creation time falls in an age bucket. */
object CallTimes {
    private fun ageRange(bucket: AgeBucket): LongRange = when (bucket) {
        AgeBucket.UNDER_1H -> 0 until HOUR
        AgeBucket.H1_TO_24H -> HOUR until DAY
        AgeBucket.D1_TO_7D -> DAY until 7 * DAY
        AgeBucket.OLDER -> 7 * DAY..Long.MAX_VALUE / 4
        AgeBucket.ALL -> throw IllegalArgumentException("ALL is not an age bucket of its own")
    }

    /** First and last minute-aligned call time inside both the bucket's age range and the window, or null. */
    fun range(bucket: AgeBucket, createdAt: Long, window: Window): LongRange? {
        val ages = ageRange(bucket)
        val lo = maxOf(window.from, createdAt + ages.first)
        val hi = minOf(window.to, createdAt + ages.last)
        val first = (lo + MINUTE - 1) / MINUTE * MINUTE
        val last = hi / MINUTE * MINUTE
        return if (first <= last) first..last else null
    }

    /**
     * A random whole-minute call time for [bucket], inside an hour that traded at least [minHourVolume] dollars.
     * Null when no such hour fits.
     */
    fun pick(rng: Random, bucket: AgeBucket, createdAt: Long, hours: List<Candle>, window: Window, minHourVolume: Double): Long? {
        val range = range(bucket, createdAt, window) ?: return null
        val active = hours.filter { it.volumeUsd >= minHourVolume && it.t + HOUR > range.first && it.t <= range.last }
        if (active.isEmpty()) return null
        val hour = active[rng.nextInt(active.size)]
        val first = maxOf(range.first, (hour.t + MINUTE - 1) / MINUTE * MINUTE)
        val last = minOf(range.last, hour.t + HOUR - MINUTE)
        return first + rng.nextLong((last - first) / MINUTE + 1) * MINUTE
    }
}
