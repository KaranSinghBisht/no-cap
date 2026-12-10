package com.no_cap.ui.wallet

import com.no_cap.core.calls.Resolved
import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.CandleSet
import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.AgeBucket
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.verdict.BaselineEntry
import com.no_cap.core.wallet.Side
import com.no_cap.core.wallet.WalletTrade
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.ResolvedToken
import com.no_cap.data.api.SampleLive
import com.no_cap.data.auth.AuthApi
import com.no_cap.data.auth.AuthSession
import com.no_cap.data.auth.AuthStart
import com.no_cap.data.auth.SampleWallet
import com.no_cap.data.auth.WalletTrades
import com.no_cap.data.store.NoCapStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

private val NOW = Instant.parse("2026-12-01T00:00:00Z")
private val BOUGHT = NOW.minusSeconds(10 * 86_400)
private const val MINT_A = "MintAaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
private const val MINT_B = "MintBbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"

class YouGradedFlowTest {
    @Test fun tradesBecomePicksGradesAndTheSummary() = runBlocking {
        val auth = tradeAuth(buy(MINT_A, 1), buy(MINT_B, 2))
        val prices = PriceApi()
        val progress = ArrayList<Pair<Int, Int>>()
        val outcome = grader(auth, prices).run("tok") { done, total -> progress += done to total }
        val done = outcome as GradeOutcome.Done
        assertEquals(NOW.epochSecond - 90 * 86_400, auth.from)
        assertEquals(NOW.epochSecond, auth.to)
        assertEquals(
            "Your 2 picks, sold a day later: \$20 in, \$40 back. Random coins of the same age: \$16.",
            done.summary!!.headline(),
        )
        assertEquals(listOf("AAA", "BBB"), done.rows.map { it.symbol })
        assertEquals(0, done.failed)
        assertEquals(0 to 2, progress.first())
        assertTrue(progress.contains(2 to 2))
        assertEquals(2, prices.candles)
        grader(auth, prices, prices.store).run("tok") { _, _ -> }
        assertEquals(2, prices.candles)
    }

    @Test fun anEmptyWalletHasNoBuys() = runBlocking {
        val auth = tradeAuth(WalletTrade("s", BOUGHT, Side.SELL, MINT_A, 1.0, 5.0))
        val prices = PriceApi()
        val outcome = grader(auth, prices).run("tok") { _, _ -> fail("no picks to grade") }
        assertEquals(NO_BUYS_MESSAGE, (outcome as GradeOutcome.Empty).message)
        assertEquals(0, prices.resolves)
    }

    @Test fun oneFailedPickStillSummarizesTheRest() = runBlocking {
        val auth = tradeAuth(buy(MINT_A, 1), buy(MINT_B, 2))
        val prices = PriceApi(fail = setOf(MINT_B))
        val done = grader(auth, prices).run("tok") { _, _ -> } as GradeOutcome.Done
        assertEquals(
            "Your 1 pick, sold a day later: \$10 in, \$20 back. Random coins of the same age: \$8.",
            done.summary!!.headline(),
        )
        assertEquals(1, done.failed)
        assertNull(done.rows.first { it.mint == MINT_B }.grade)
        assertEquals("AAA", done.rows.first { it.mint == MINT_A }.symbol)
    }

    @Test fun anExpiredSessionAsksToSignInAgain() {
        val problem = gradeProblem(ApiError.Unauthorized("unauthorized"))
        assertTrue(problem is GradeProblem.SignInAgain)
        assertEquals("Server unreachable.", (gradeProblem(ApiError.Offline()) as GradeProblem.Message).text)
    }
}

private fun buy(mint: String, n: Int) = WalletTrade("tx$n", BOUGHT.plusSeconds(n.toLong()), Side.BUY, mint, 10.0, 10.0)

private fun tradeAuth(vararg trades: WalletTrade) = object : AuthApi {
    var from: Long = -1
    var to: Long = -1
    override suspend fun start(): AuthStart = error("unused")
    override suspend fun verify(address: String, signedMessageB64: String, signatureB64: String): AuthSession = error("unused")
    override suspend fun trades(token: String, fromSec: Long, toSec: Long): WalletTrades {
        from = fromSec
        to = toSec
        return WalletTrades("addr", fromSec, toSec, false, 0, trades.toList())
    }
    override suspend fun sampleWallet(): SampleWallet = error("unused")
}

private fun grader(auth: AuthApi, prices: PriceApi, store: NoCapStore = prices.store) =
    PickGrader(auth, prices, store, baseline()) { NOW }

private fun baseline(): Baseline {
    val entry = BaselineEntry(8.0, 8.0, 100)
    return Baseline(mapOf((AgeBucket.ALL to Horizon.D1) to entry), LocalDate.of(2026, 12, 9))
}

private class PriceApi(private val fail: Set<String> = emptySet()) : NoCapApi {
    val store = NoCapStore.memory()
    var candles = 0
    var resolves = 0

    override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> {
        resolves++
        return addresses.associateWith { mint ->
            val symbol = if (mint == MINT_A) "AAA" else "BBB"
            val created = BOUGHT.minusSeconds(3 * 86_400)
            ResolvedToken(mint, Resolved(ResolvedKind.TOKEN, mint), symbol, symbol, null, null, created)
        }
    }

    override suspend fun candles(mint: String, postMinute: Long): CandleSet {
        candles++
        if (mint in fail) throw ApiError.Server(502)
        val entry = (postMinute + 1) * 60
        fun c(t: Long, p: Double) = Candle(t, p, p, p, p, 1.0)
        return CandleSet(
            minute = listOf(c(entry, 1.0)),
            hour = listOf(c(entry + 82_800, 2.0), c(entry + 7 * 86_400 - 3_600, 2.0)),
            lastTradeAt = entry + 8 * 86_400,
            asOf = entry + 8 * 86_400,
        )
    }

    override suspend fun sampleLive(): SampleLive = throw ApiError.NotConfigured()
}
