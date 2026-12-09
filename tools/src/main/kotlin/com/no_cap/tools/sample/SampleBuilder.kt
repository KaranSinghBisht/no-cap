package com.no_cap.tools.sample

import com.no_cap.tools.coingecko.BudgetExceeded
import com.no_cap.tools.coingecko.CoinGeckoException
import com.no_cap.tools.parallelMap
import com.no_cap.tools.pickSeeded

/** A token a rule can be tried on: where it lives and when its pool was created (Unix seconds). */
data class Candidate(val mint: String, val pool: String, val createdAt: Long)

/** A candidate that a rule fired on, and the Unix second the call is posted. */
data class Found(val candidate: Candidate, val postedAt: Long)

fun interface Finder {
    fun find(candidate: Candidate): Long?
}

data class ScanResult(val found: List<Found>, val scanned: Int, val failed: Int, val budgetHit: Boolean)

private const val CHUNK = 12
private const val PARALLEL = 8

object SampleBuilder {
    /** Tries [finder] on [candidates] in order, stopping at [stopAt] finds, [maxScans] scans or the call budget. */
    fun scan(candidates: List<Candidate>, finder: Finder, stopAt: Int, maxScans: Int, onProgress: (String) -> Unit): ScanResult {
        val found = mutableListOf<Found>()
        var scanned = 0
        var failed = 0
        var budgetHit = false
        for (chunk in candidates.take(maxScans).chunked(CHUNK)) {
            val results = chunk.parallelMap(PARALLEL) { tryFind(finder, it) }
            for (r in results) {
                when (r) {
                    is Attempt.Hit -> found += Found(r.candidate, r.postedAt)
                    Attempt.Failed -> failed++
                    Attempt.OutOfBudget -> budgetHit = true
                    Attempt.Miss -> Unit
                }
            }
            scanned += chunk.size
            onProgress("scanned $scanned, found ${found.size}, failed $failed")
            if (found.size >= stopAt || budgetHit) break
        }
        return ScanResult(found, scanned, failed, budgetHit)
    }

    private sealed interface Attempt {
        class Hit(val candidate: Candidate, val postedAt: Long) : Attempt
        object Miss : Attempt
        object Failed : Attempt
        object OutOfBudget : Attempt
    }

    private fun tryFind(finder: Finder, c: Candidate): Attempt = try {
        finder.find(c)?.let { Attempt.Hit(c, it) } ?: Attempt.Miss
    } catch (_: BudgetExceeded) {
        Attempt.OutOfBudget
    } catch (_: CoinGeckoException) {
        Attempt.Failed
    }

    /** At most [max] finds with distinct mints and a post time in [from]..[to], picked by seed, oldest post first. */
    fun pick(found: List<Found>, from: Long, to: Long, seed: Long, max: Int): List<Found> {
        val inWindow = found.filter { it.postedAt in from..to }
            .sortedWith(compareBy({ it.candidate.mint }, { it.postedAt })).distinctBy { it.candidate.mint }
        return pickSeeded(inWindow, seed, max) { it.candidate.mint }.sortedWith(compareBy({ it.postedAt }, { it.candidate.mint }))
    }
}
