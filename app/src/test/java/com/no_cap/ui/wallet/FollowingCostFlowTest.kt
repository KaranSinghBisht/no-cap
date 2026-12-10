package com.no_cap.ui.wallet

import com.no_cap.core.calls.CallStats
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.GroupSummary
import com.no_cap.core.verdict.Verdict
import com.no_cap.core.wallet.Side
import com.no_cap.core.wallet.WalletTrade
import com.no_cap.data.api.MintPrice
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.ResolvedToken
import com.no_cap.data.api.SampleLive
import com.no_cap.core.grade.CandleSet
import com.no_cap.data.auth.AuthApi
import com.no_cap.data.auth.AuthSession
import com.no_cap.data.auth.AuthStart
import com.no_cap.data.auth.SampleWallet
import com.no_cap.data.auth.WalletTrades
import com.no_cap.data.store.NoCapStore
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport
import com.no_cap.telegram.GroupInfo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

private val T0 = Instant.parse("2026-12-01T10:00:00Z")
private val BUY_AT = T0.plusSeconds(30 * 60)
private const val MINT = "MintAaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
private const val GROUP = -1L

class FollowingCostFlowTest {
    @Test fun aBuyAfterACallMatchesAndValuesWhatsLeft() = runBlocking {
        val store = NoCapStore.memory()
        store.saveReport(report(), T0)
        val done = loader(store, matchTrades(), priceApi(2.0, null)).run("tok") as FollowingCostOutcome.Done
        assertEquals(1, done.report.positions.size)
        assertEquals(100.0, done.report.totals.bought, 1e-9)
        assertEquals(140.0, done.report.totals.left, 1e-9)
        assertEquals(90.0, done.report.totals.result, 1e-9)
    }

    @Test fun withoutACallInTheWindowNothingMatches() = runBlocking {
        val store = NoCapStore.memory()
        store.saveReport(report(), T0)
        val buyOnly = listOf(buy(BUY_AT.minusSeconds(3 * 3600)))
        val done = loader(store, buyOnly, priceApi(1.0, null)).run("tok") as FollowingCostOutcome.Done
        assertTrue(done.report.positions.isEmpty())
    }

    @Test fun aMissingPriceShowsUnknownLeft() = runBlocking {
        val store = NoCapStore.memory()
        store.saveReport(report(), T0)
        val api = object : NoCapApi {
            override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> = emptyMap()
            override suspend fun candles(mint: String, postMinute: Long): CandleSet = error("unused")
            override suspend fun prices(mints: List<String>): Map<String, MintPrice> = emptyMap()
            override suspend fun sampleLive(): SampleLive = error("unused")
        }
        val done = loader(store, matchTrades(), api).run("tok") as FollowingCostOutcome.Done
        assertTrue(done.report.positions.single().leftUnknown)
    }

    private fun matchTrades() = listOf(
        buy(BUY_AT),
        WalletTrade("tx2", BUY_AT.plusSeconds(600), Side.SELL, MINT, 30.0, 50.0),
    )

    private fun buy(at: Instant) = WalletTrade("tx1", at, Side.BUY, MINT, 100.0, 100.0)

    private fun loader(store: NoCapStore, trades: List<WalletTrade>, api: NoCapApi) =
        FollowingCostLoader(auth(trades), api, store, listOf(GROUP)) { T0 }

    private fun priceApi(priceUsd: Double?, liquidityUsd: Double?): NoCapApi {
        val quote = MintPrice(MINT, priceUsd, liquidityUsd)
        return object : NoCapApi {
            override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> = emptyMap()
            override suspend fun candles(mint: String, postMinute: Long): CandleSet = error("unused")
            override suspend fun prices(mints: List<String>): Map<String, MintPrice> =
                mints.associateWith { quote.copy(mint = it) }
            override suspend fun sampleLive(): SampleLive = error("unused")
        }
    }

    private fun auth(trades: List<WalletTrade>) = object : AuthApi {
        override suspend fun start(): AuthStart = error("unused")
        override suspend fun verify(address: String, signedMessageB64: String, signatureB64: String): AuthSession =
            error("unused")
        override suspend fun trades(token: String, fromSec: Long, toSec: Long): WalletTrades =
            WalletTrades("addr", fromSec, toSec, false, 0, trades)
        override suspend fun sampleWallet(): SampleWallet = error("unused")
    }

    private fun report() = GroupReport(
        group = GroupInfo(GROUP, "Early Birds", false, null),
        rule = "rule",
        verdict = Verdict.TOO_FEW,
        summary = GroupSummary(1, 10.0, 10.0, 10.0, 10.0, 10.0, 0, 0, Horizon.D1),
        headline = "",
        braggingCheck = "",
        stats = CallStats(0, 0, 0, 0),
        capped = false,
        totalBeforeCap = 1,
        calls = listOf(
            CallReport(
                mint = MINT,
                symbol = "AAA",
                name = null,
                logoUrl = null,
                postedAt = T0,
                state = GradeState.GRADED,
                entryPrice = 1.0,
                h1 = HorizonGrade(GradeState.GRADED, 10.0, 10.0, false),
                d1 = HorizonGrade(GradeState.GRADED, 10.0, 10.0, false),
                d7 = HorizonGrade(GradeState.GRADED, 10.0, 10.0, false),
                peakValue = 12.0,
            ),
        ),
    )
}