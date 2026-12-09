package com.no_cap.tools.baseline

import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.AgeBucket
import com.no_cap.tools.Args
import com.no_cap.tools.Window
import com.no_cap.tools.coingecko.BudgetExceeded
import com.no_cap.tools.coingecko.CoinGeckoClient
import com.no_cap.tools.sample.Candidates
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset

fun main(rawArgs: Array<String>) {
    val args = Args(rawArgs)
    val now = args.long("now", System.currentTimeMillis() / 1000)
    val seed = args.long("seed", 20261209)
    val perBucket = args.int("per-bucket", 100)
    val minVolume = args.double("min-hour-volume", 50.0)
    val slices = args.int("discover-calls", 40)
    val client = CoinGeckoClient.fromEnv(args.int("max-calls", 1500), Path.of(args.string("cache", "build/cg-cache")))
    val runner = PairRunner(client, Window(now), minVolume)
    val candidates = Candidates.search(client, mapOf("sort" to "pool_created_at_desc"), 192, 2000, slices, seed)
    System.err.println("${candidates.size} candidate tokens")
    val collector = BaselineCollector(client, runner, perBucket, seed)
    val budgetHit = collector.collect(candidates.map { it.mint })
    val results = BUCKETS.flatMap { b -> collector.tally.graded.getValue(b).take(perBucket).map { it.result } }
    val rows = BaselineStats.rows(results)
    val file = BaselineFile(
        generatedAt = now,
        date = Instant.ofEpochSecond(now).atZone(ZoneOffset.UTC).toLocalDate().toString(),
        seed = seed,
        method = method(candidates.size, slices, collector.tally, perBucket, minVolume),
        entries = rows,
    )
    val out = Path.of(args.string("out", "../app/src/main/assets/baseline.json"))
    Files.createDirectories(out.toAbsolutePath().parent)
    Files.writeString(out, file.toJson())
    printSummary(rows, results, collector.tally, perBucket)
    verify(runner, collector.tally, args.int("verify", 3))
    println("CoinGecko calls: ${client.callsUsed}${if (budgetHit) " (stopped at the call budget before every bucket was full)" else ""}. Wrote $out")
}

/** Re-fetches a few pairs the way the server does and says whether the candles are identical. */
private fun verify(runner: PairRunner, tally: Tally, count: Int) {
    val sample = BUCKETS.mapNotNull { tally.graded.getValue(it).firstOrNull() }.take(count)
    try {
        val mismatches = sample.mapNotNull { runner.mismatch(it) }
        println("Checked ${sample.size} pairs against the server's candle windows: ${mismatches.size} differ ${mismatches.joinToString("; ")}")
    } catch (_: BudgetExceeded) {
        println("Check against the server's candle windows skipped: call budget used up")
    }
}

private fun method(candidates: Int, slices: Int, tally: Tally, perBucket: Int, minVolume: Double): String {
    val sizes = BUCKETS.joinToString(", ") { "${tally.graded.getValue(it).size.coerceAtMost(perBucket)} in ${it.name}" }
    return "Tokens: $candidates Solana pools from CoinGecko megafilter, the 20 newest pools in each of $slices equal slices of pool " +
        "age between 8 and about 83 days (any DEX, no other filter); one pair per token. Each token was scanned once for the hours " +
        "in which it traded at least \$${minVolume.toLong()}, then given a random age bucket that still had room and that those hours " +
        "could serve inside the 90-to-8-day window, and a random call minute inside such an hour. Token age is its top pool's " +
        "creation time, as the server's resolve reports it. Each pair was graded by the app's own code (:core Grader) from the same " +
        "candle windows as /v1/candles, with the token's liquidity today. Pairs with no trade within an hour of the call were " +
        "dropped, as the app does not grade those: ${tally.noEntry} of ${tally.attempts} attempts; ${tally.noActiveHour} tokens had no " +
        "trading hour in any open bucket. Sizes: $sizes. Known biases: megafilter lists pools that still exist and keeps the newest " +
        "in each slice; only tokens that traded in the window can be drawn, so dead-on-arrival launches are under-counted; OLDER " +
        "holds only tokens at most about 90 days old; liquidity is today's, not the call's."
}

private fun printSummary(rows: List<BaselineRow>, results: List<PairResult>, tally: Tally, perBucket: Int) {
    println("bucket       horizon     n   median     mean      best")
    rows.forEach {
        val best = BaselineStats.values(results, AgeBucket.valueOf(it.bucket), Horizon.valueOf(it.horizon)).max()
        println("%-12s %-7s %4d %8.2f %8.2f %9.2f".format(it.bucket, it.horizon, it.n, it.median, it.mean, best))
    }
    println("Attempts ${tally.attempts}: ${tally.gradedCount} graded (target $perBucket per bucket), ${tally.noEntry} no entry, " +
        "${tally.noActiveHour} no trading hour, ${tally.failed} failed")
    BUCKETS.forEach { println("${it.name}: ${tally.graded.getValue(it).size} graded") }
}
