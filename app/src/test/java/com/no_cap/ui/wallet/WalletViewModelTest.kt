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
import com.no_cap.data.store.MemoryFiles
import com.no_cap.data.store.NoCapStore
import com.no_cap.data.store.StoreFiles
import com.no_cap.ui.common.shortMint
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.KSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

private val NOW = Instant.parse("2026-12-01T00:00:00Z")
private val BOUGHT = NOW.minusSeconds(10 * 86_400)
private const val MINT = "MintAaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
private const val ADDR = "7xKXaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa9fQ2"
private const val RULE = "Among Solana pools created in the last 48 hours, this wallet bought the most."

class WalletViewModelTest {
    @Test fun ownThenSampleThenBackLeavesTheOwnPhase() = runBlocking {
        var ui = YouGradedUi(YouPhase.Empty("mine", NO_BUYS_MESSAGE), followingCost = FollowingCostUi.Loading)
        sample().load { ui = ui.copy(sample = it) }
        val shown = ui.sample as SampleUi.Showing
        assertEquals(RULE, shown.rule)
        assertEquals(ADDR, shown.address)
        assertEquals("7xKX…9fQ2", shortMint(shown.address))
        assertTrue(shown.outcome is GradeOutcome.Done)
        assertEquals("mine", (ui.phase as YouPhase.Empty).address)
        assertTrue(ui.followingCost is FollowingCostUi.Loading)
        ui = ui.copy(sample = SampleUi.Off)
        assertTrue(ui.sample is SampleUi.Off)
        assertEquals("mine", (ui.phase as YouPhase.Empty).address)
        assertTrue(ui.followingCost is FollowingCostUi.Loading)
    }

    @Test fun aFailedSampleKeepsTheOwnPhaseAndRetryRecovers() = runBlocking {
        var fail = true
        var ui = YouGradedUi(YouPhase.Idle("mine"))
        val flow = sample(auth = fakeAuth { if (fail) throw ApiError.Server(502) else samplePage() })
        flow.load { ui = ui.copy(sample = it) }
        assertEquals(SAMPLE_LOAD_FAILED, (ui.sample as SampleUi.Failed).message)
        assertTrue(ui.phase is YouPhase.Idle)
        fail = false
        flow.load { ui = ui.copy(sample = it) }
        assertTrue(ui.sample is SampleUi.Showing)
        assertEquals("mine", (ui.phase as YouPhase.Idle).address)
    }

    @Test fun sampleWhileSignedOutDoesNotReadTheUsersTrades() = runBlocking {
        var trades = 0
        var ui = YouGradedUi(YouPhase.SignedOut)
        val auth = fakeAuth(onTrades = { trades += 1 })
        sample(auth).load { ui = ui.copy(sample = it) }
        assertEquals(0, trades)
        assertTrue(ui.phase is YouPhase.SignedOut)
        assertTrue(ui.sample is SampleUi.Showing)
    }

    @Test fun sampleNeverWritesTheUsersStore() = runBlocking {
        val files = CountingFiles()
        val prices = SamplePriceApi()
        sample(store = NoCapStore(files), prices = prices).load { }
        assertTrue(prices.candles > 0)
        assertEquals(0, files.writes)
    }
}

private fun sample(
    auth: AuthApi = fakeAuth(),
    store: NoCapStore = NoCapStore.memory(),
    prices: SamplePriceApi = SamplePriceApi(),
) = WalletSample(auth, prices, store, baseline()) { NOW }

private fun fakeAuth(onTrades: () -> Unit = {}, load: () -> SampleWallet = { samplePage() }) = object : AuthApi {
    override suspend fun start(): AuthStart = error("unused")
    override suspend fun verify(address: String, signedMessageB64: String, signatureB64: String): AuthSession = error("unused")
    override suspend fun trades(token: String, fromSec: Long, toSec: Long): WalletTrades {
        onTrades()
        error("unused")
    }
    override suspend fun sampleWallet(): SampleWallet = load()
}

private fun samplePage() = SampleWallet(
    RULE,
    ADDR,
    NOW.epochSecond,
    WalletTrades(ADDR, NOW.epochSecond - 90 * 86_400, NOW.epochSecond, false, 0, listOf(buy())),
)

private fun buy() = WalletTrade("tx1", BOUGHT, Side.BUY, MINT, 10.0, 10.0)

private fun baseline(): Baseline {
    val entry = BaselineEntry(8.0, 8.0, 100)
    return Baseline(mapOf((AgeBucket.ALL to Horizon.D1) to entry), LocalDate.of(2026, 12, 9))
}

private class SamplePriceApi : NoCapApi {
    var candles = 0

    override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> =
        addresses.associateWith { mint ->
            ResolvedToken(mint, Resolved(ResolvedKind.TOKEN, mint), "AAA", "Aaa", null, null, BOUGHT.minusSeconds(3 * 86_400))
        }

    override suspend fun candles(mint: String, postMinute: Long): CandleSet {
        candles += 1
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

private class CountingFiles : StoreFiles {
    private val memory = MemoryFiles()
    var writes = 0

    override suspend fun <T> read(path: String, serializer: KSerializer<T>) = memory.read(path, serializer)

    override suspend fun <T> write(path: String, value: T, serializer: KSerializer<T>) {
        writes += 1
        memory.write(path, value, serializer)
    }

    override suspend fun <T> update(path: String, serializer: KSerializer<T>, default: T, block: (T) -> T) {
        writes += 1
        memory.update(path, serializer, default, block)
    }

    override suspend fun deleteEverything() {
        memory.deleteEverything()
    }
}
