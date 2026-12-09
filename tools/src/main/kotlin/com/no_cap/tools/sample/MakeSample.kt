package com.no_cap.tools.sample

import com.no_cap.tools.Args
import com.no_cap.tools.MINUTE
import com.no_cap.tools.Window
import com.no_cap.tools.coingecko.BudgetExceeded
import com.no_cap.tools.coingecko.CoinGeckoClient
import com.no_cap.tools.coingecko.Pools
import com.no_cap.tools.coingecko.TOKEN_BATCH
import java.nio.file.Files
import java.nio.file.Path

private const val MAX_POSTS = 40
private const val MIN_TOKENS = 15

class PostBody(val text: String, val links: List<String>, val codeSpans: List<String> = emptyList())

/** One sample group: where to look, the rule, and how its post is written. */
class GroupSpec(
    val id: Long,
    val title: String,
    val rule: String,
    val candidates: List<Candidate>,
    val scanCap: Int,
    val finder: Finder,
    val write: (Candidate, String) -> PostBody,
)

class GroupOutcome(val group: SampleGroup, val candidates: Int, val scan: ScanResult, val qualifying: Int)

/** `symbol` as a cashtag-safe word. */
internal fun cashtag(symbol: String?): String = symbol.orEmpty().filter { it.isLetterOrDigit() }.take(12).ifEmpty { "TOKEN" }

private fun log(message: String) = System.err.println(message)

fun main(rawArgs: Array<String>) {
    val args = Args(rawArgs)
    val generatedAt = args.long("now", System.currentTimeMillis() / 1000)
    val seed = args.long("seed", 20261209)
    val client = CoinGeckoClient.fromEnv(args.int("max-calls", 900), Path.of(args.string("cache", "build/cg-cache")))
    val window = Window(generatedAt)
    val outcomes = try {
        specs(client, window, args, seed).map { run(client, it, window, args, seed) }
    } catch (e: BudgetExceeded) {
        log("Stopped: ${e.message}. Nothing written.")
        return
    }
    val file = SampleFile(generatedAt = generatedAt, seed = seed, windowFrom = window.from, windowTo = window.to, groups = outcomes.map { it.group })
    val out = Path.of(args.string("out", "../app/src/main/assets/sample-groups.json"))
    Files.createDirectories(out.toAbsolutePath().parent)
    Files.writeString(out, file.toJson())
    outcomes.forEach { println("${it.group.title}: ${it.candidates} candidates, ${it.scan.scanned} scanned, ${it.qualifying} qualifying, ${it.group.posts.size} posts, ${it.scan.failed} failed") }
    outcomes.filter { it.qualifying < MIN_TOKENS }.forEach { println("WARNING: ${it.group.title} found only ${it.qualifying} tokens; change its threshold") }
    println("CoinGecko calls: ${client.callsUsed}. Wrote $out")
}

/** About one megafilter page (20 pools, fewer after filters) per 8 candidates to scan. */
private fun discoveryCalls(scanCap: Int) = maxOf(3, scanCap / 8)

private fun specs(client: CoinGeckoClient, window: Window, args: Args, seed: Long): List<GroupSpec> {
    val finders = Finders(client, window)
    val earlyCap = args.int("early-cap", 700)
    val chaseCap = args.int("chase-cap", 500)
    val watchCap = args.int("watch-cap", 250)
    val early = EarlyBirdRule(args.double("early-volume", 10_000.0))
    val chase = PumpChaserRule(args.double("chase-ratio", 2.0))
    val watch = VolumeWatchRule(args.double("watch-volume", 250_000.0))
    val earlyPools = Candidates.search(
        client, mapOf("dexes" to "pump-fun", "sort" to "pool_created_at_desc"),
        192, 2000, args.int("early-discover", discoveryCalls(earlyCap)), seed,
    ) { it.mint.endsWith("pump") }
    val chasePools = Candidates.search(
        client, mapOf("sort" to "pool_created_at_desc"), 192, 2000, args.int("chase-discover", discoveryCalls(chaseCap)), seed + 1,
    )
    val watchPools = Candidates.search(
        client, mapOf("sort" to "pool_created_at_desc"), 360, 2000, args.int("watch-discover", discoveryCalls(watchCap)), seed + 2,
    )
    return listOf(
        GroupSpec(-9001, "Early Birds (sample)", early.text, earlyPools, earlyCap, finders.earlyBird(early)) { c, sym ->
            PostBody("Early Birds (sample) call: \$${cashtag(sym)}", listOf("https://pump.fun/coin/${c.mint}"))
        },
        GroupSpec(-9002, "Pump Chasers (sample)", chase.text, chasePools, chaseCap, finders.pumpChaser(chase)) { c, sym ->
            PostBody("Pump Chasers (sample) call: \$${cashtag(sym)}", listOf("https://dexscreener.com/solana/${c.pool}"))
        },
        GroupSpec(-9003, "Volume Watch (sample)", watch.text, watchPools, watchCap, finders.volumeWatch(watch)) { c, _ ->
            PostBody(c.mint, emptyList(), listOf(c.mint))
        },
    )
}

private fun run(client: CoinGeckoClient, spec: GroupSpec, window: Window, args: Args, seed: Long): GroupOutcome {
    log("${spec.title}: ${spec.candidates.size} candidates")
    val scan = SampleBuilder.scan(spec.candidates, spec.finder, args.int("stop-at", 60), spec.scanCap, ::log)
    val qualifying = scan.found.filter { it.postedAt in window.from..window.to }.distinctBy { it.candidate.mint }.size
    val picked = SampleBuilder.pick(scan.found, window.from, window.to, seed + spec.id, MAX_POSTS)
    val symbols = picked.map { it.candidate.mint }.chunked(TOKEN_BATCH).flatMap { Pools.tokens(client, it).values }.associate { it.mint to it.symbol }
    val posts = picked.mapIndexed { i, f ->
        val body = spec.write(f.candidate, symbols[f.candidate.mint].orEmpty())
        SamplePost(i + 1, f.postedAt / MINUTE * MINUTE, body.text, body.links, body.codeSpans)
    }
    return GroupOutcome(SampleGroup(spec.id, spec.title, spec.rule, posts), spec.candidates.size, scan, qualifying)
}
