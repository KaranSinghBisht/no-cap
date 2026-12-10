package com.no_cap.grading

import com.no_cap.core.calls.CallStats
import com.no_cap.core.calls.Resolved
import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.CandleSet
import com.no_cap.core.verdict.Baseline
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.ResolvedToken
import com.no_cap.data.api.SampleLive
import com.no_cap.data.sample.SampleFile
import com.no_cap.data.sample.SampleGroup
import com.no_cap.data.sample.SamplePost
import com.no_cap.data.sample.SampleSource
import com.no_cap.data.store.NoCapStore
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate

/** Written for this test. Not a message from Telegram. */
private const val A0 = "G5UtW8NyJEBraDGACruWsVvC2Hiv61cn3PT8Xnb1kkX"
private const val A1 = "HxehLPhrk8e93kZx4sW3u5MZnSdv9N4vo2FUTYH7W3oR"
private const val A2 = "Bapx7eN9wZVmKxcjWompneMDS5rCELBJkEd8dCnaojJ7"
private const val A3 = "4eyyLEujRBjGJLQcmqJ4287W2cFzhdCTVC4po5MxDYR2"
private const val A4 = "FLimMAc9h535g7brHF1g5UVYFddYKoM5MewpbngcfkC7"
private const val A5 = "6Mrj7MhWw37TbGZW4988Nd62hrtNeYgCZdrGRoAoLGJw"
private const val A6 = "hzKEN8pNySZwRHTjVhaA4tEeJNuWwuEzA38qqrhohDz"
private const val A7 = "GHVT5aEeLzZ11eS6PWbtznkLmbqC4CH7ecXtoxk27pex"

private const val POSTED = 1_700_000_100L
private val NOW = Instant.ofEpochSecond(POSTED + 20 * 86_400)

/** Posts below were written for this test. */
class ReadFactsTest {
    @Test fun readFactsCountPostsAddressesAndHosts() = runBlocking {
        val api = KindApi()
        val report = grade(api)
        assertEquals(expectedRead(), report.read)
        assertEquals(CallStats(lists = 0, warnings = 1, tickerOnly = 1, unknown = 1), report.stats)
        assertEquals(setOf(A0, A4, A5, A6, A7), report.calls.map { it.mint }.toSet())
        assertFalse(api.asked.contains(A3))
        assertStored(report)
    }

    private suspend fun grade(api: NoCapApi): GroupReport {
        val src = SampleSource(SampleFile(note = "n", groups = listOf(SampleGroup(7, "Calls", "", posts()))))
        val baseline = Baseline(emptyMap(), LocalDate.of(2026, 12, 9))
        val events = GradingPipeline(api, baseline) { NOW }.run(src, src.groups().single(), src.ruleOf(7)).toList()
        return (events.last() as GradingEvent.Finished).report
    }

    private fun expectedRead() = ReadFacts(
        posts = 11,
        postsWithAddress = 7,
        distinctAddresses = 7,
        resolvedCoins = 5,
        unknownOrQuote = 2,
        hosts = listOf(
            HostCount("t.me", 3),
            HostCount("x.com", 2),
            HostCount("axiom.trade", 1),
            HostCount("bullx.io", 1),
            HostCount("gmgn.ai", 1),
        ),
    )

    private fun posts(): List<SamplePost> {
        fun p(id: Long, text: String, links: List<String> = emptyList()) = SamplePost(id, POSTED + id, text, links)
        val bot = "https://t.me/SomeBot?start=ref_abc_ca_$A0"
        return listOf(
            p(1, "new coin $A0 $bot", listOf(bot)),
            p(2, "check \$BONK today https://x.com/someone https://x.com/other"),
            p(3, "https://t.me/channel"),
            p(4, "quote $A1"),
            p(5, "mystery $A2"),
            p(6, "see https://solscan.io/tx/$A3"),
            p(7, "https://gmgn.ai/sol/token/ref123_$A4"),
            p(8, "https://axiom.trade/t/$A5/@ref"),
            p(9, "https://bullx.io/terminal?chainId=1399811149&address=$A6"),
            p(10, "https://pump.fun/$A7"),
            p(11, "total scam https://t.me/warn"),
        )
    }

    private suspend fun assertStored(report: GroupReport) {
        val root = Files.createTempDirectory("nocap-read").toFile()
        try {
            val store = NoCapStore(root)
            store.saveReport(report, NOW)
            val text = root.walkTopDown().filter { it.isFile }.joinToString("\n") { it.readText() }
            assertEquals(report.read, NoCapStore(File(root.path)).report(7)?.report?.read)
            assertTrue(text.contains("\"t.me\""))
            assertFalse(text.contains("t.me/"))
            assertFalse(text.contains("SomeBot"))
            assertFalse(text.contains("ref_abc"))
            assertFalse(text.contains("BONK"))
            assertFalse(text.contains("start="))
            assertFalse(text.contains(A3))
        } finally {
            root.deleteRecursively()
        }
    }
}

private class KindApi : NoCapApi {
    val asked = ArrayList<String>()

    override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> {
        asked += addresses
        return addresses.associateWith { address ->
            val kind = when (address) {
                A1 -> ResolvedKind.QUOTE
                A2 -> ResolvedKind.UNKNOWN
                else -> ResolvedKind.TOKEN
            }
            val mint = if (kind == ResolvedKind.TOKEN) address else null
            ResolvedToken(address, Resolved(kind, mint), "T", "Coin", null, null, null)
        }
    }

    override suspend fun candles(mint: String, postMinute: Long): CandleSet {
        val entry = (postMinute + 1) * 60
        fun c(t: Long, p: Double) = Candle(t, p, p, p, p, 1.0)
        return CandleSet(
            minute = listOf(c(entry, 1.0)),
            hour = listOf(c(entry + 82_800, 2.0)),
            lastTradeAt = entry + 86_400,
            asOf = entry + 86_400,
        )
    }

    override suspend fun sampleLive(): SampleLive = throw ApiError.NotConfigured()
}
