package com.no_cap.tools.baseline

import com.no_cap.core.verdict.AgeBucket
import com.no_cap.tools.coingecko.BudgetExceeded
import com.no_cap.tools.coingecko.CoinGeckoClient
import com.no_cap.tools.coingecko.CoinGeckoException
import com.no_cap.tools.coingecko.Pools
import com.no_cap.tools.coingecko.TOKEN_BATCH
import com.no_cap.tools.coingecko.TokenInfo
import com.no_cap.tools.parallelMap

val BUCKETS = AgeBucket.entries.filter { it != AgeBucket.ALL }
private const val PARALLEL = 4
private const val MIN_ROUND = 4

/** How the attempts ended. Only graded pairs count towards the baseline. */
class Tally {
    val graded = BUCKETS.associateWith { mutableListOf<PairOutcome.Graded>() }
    var noEntry = 0
    var noActiveHour = 0
    var failed = 0

    val gradedCount get() = graded.values.sumOf { it.size }
    val attempts get() = gradedCount + noEntry + noActiveHour + failed

    fun add(outcome: PairOutcome?) {
        when (outcome) {
            is PairOutcome.Graded -> graded.getValue(outcome.result.bucket) += outcome
            PairOutcome.NoEntry -> noEntry++
            PairOutcome.NoActiveHour -> noActiveHour++
            null -> failed++
        }
    }
}

/** Looks tokens up 30 at a time, then grades them in small parallel rounds so no bucket overshoots by much. */
class BaselineCollector(
    private val client: CoinGeckoClient,
    private val runner: PairRunner,
    private val perBucket: Int,
    private val seed: Long,
) {
    val tally = Tally()

    private fun open() = BUCKETS.filter { tally.graded.getValue(it).size < perBucket }

    /** Returns true when the call budget ran out before every bucket was full. */
    fun collect(mints: List<String>): Boolean {
        try {
            for (batch in mints.chunked(TOKEN_BATCH)) {
                if (open().isEmpty()) return false
                val infos = Pools.tokens(client, batch)
                var rest = batch.mapNotNull { infos[it]?.takeIf { t -> t.createdAt != null } }
                while (rest.isNotEmpty() && open().isNotEmpty()) rest = round(rest)
            }
        } catch (_: BudgetExceeded) {
            return true
        }
        return false
    }

    /** Grades the first few of [tokens]; returns the rest. */
    private fun round(tokens: List<TokenInfo>): List<TokenInfo> {
        val buckets = open()
        val size = minOf(tokens.size, maxOf(MIN_ROUND, buckets.sumOf { perBucket - tally.graded.getValue(it).size }))
        val outcomes = tokens.take(size).parallelMap(PARALLEL) { attempt(it, buckets) }
        outcomes.forEach { tally.add(it) }
        System.err.println(BUCKETS.joinToString(" ") { "${it.name}=${tally.graded.getValue(it).size}" } + "  calls=${client.callsUsed}")
        return tokens.drop(size)
    }

    private fun attempt(token: TokenInfo, buckets: List<AgeBucket>): PairOutcome? = try {
        val reachable = buckets.filter { CallTimes.range(it, token.createdAt!!, runner.window) != null }
        runner.run(token, reachable, seed xor (token.mint.hashCode().toLong() shl 7))
    } catch (_: CoinGeckoException) {
        null
    } catch (_: BudgetExceeded) {
        null
    }
}
