package com.no_cap.tools.sample

import com.no_cap.tools.coingecko.CoinGeckoClient
import com.no_cap.tools.coingecko.PoolHit
import com.no_cap.tools.coingecko.Pools
import kotlin.random.Random

/** Finds tokens to try a rule on: megafilter pools spread evenly over a range of pool ages (in hours). */
object Candidates {
    /** [calls] megafilter pages, one per age slice between [minHours] and [maxHours], newest pools first within a slice. */
    fun search(
        client: CoinGeckoClient,
        filters: Map<String, String>,
        minHours: Int,
        maxHours: Int,
        calls: Int,
        seed: Long,
        accept: (PoolHit) -> Boolean = { true },
    ): List<Candidate> {
        val width = maxOf(1, (maxHours - minHours) / calls)
        val hits = (0 until calls).flatMap { i ->
            val lo = minHours + i * width
            Pools.megafilter(client, filters + mapOf("pool_created_hour_min" to "$lo", "pool_created_hour_max" to "${lo + width}", "page" to "1"))
        }
        return hits.filter(accept).distinctBy { it.mint }
            .map { Candidate(it.mint, it.pool, it.createdAt) }
            .sortedBy { it.mint }.shuffled(Random(seed))
    }
}
