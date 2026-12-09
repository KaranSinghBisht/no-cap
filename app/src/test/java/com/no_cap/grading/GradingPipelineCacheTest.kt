package com.no_cap.grading

import com.no_cap.core.calls.Resolved
import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.CandleSet
import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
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
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

private const val POSTED = 1_700_000_100L
private const val ADDRESS = "G5UtW8NyJEBraDGACruWsVvC2Hiv61cn3PT8Xnb1kkX"

/** Counts server calls. Candles double the price, the same shape the other pipeline tests use. */
private class CountingApi : NoCapApi {
    val resolves = AtomicInteger()
    val candles = AtomicInteger()

    override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> {
        resolves.incrementAndGet()
        return addresses.associateWith { address ->
            ResolvedToken(address, Resolved(ResolvedKind.TOKEN, address), "NET", "Network", null, null, null)
        }
    }

    override suspend fun candles(mint: String, postMinute: Long): CandleSet {
        candles.incrementAndGet()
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

class GradingPipelineCacheTest {
    @Test fun warmSettledCacheMakesNoApiCalls() = runBlocking {
        val api = CountingApi()
        val store = NoCapStore.memory()
        val count = 12
        val lastPosted = POSTED + (count - 1) * 3_600L
        val now = Instant.ofEpochSecond(lastPosted).plus(Duration.ofDays(8)).plus(Duration.ofDays(30))
        repeat(count) { i ->
            val posted = POSTED + i * 3_600L
            val address = ADDRESSES[i]
            val fetched = Instant.ofEpochSecond(posted).plus(Duration.ofDays(7)).plus(Duration.ofHours(24))
            store.saveGrade(address, posted / 60, settled(posted), fetched)
            store.saveToken(address, token(address), now)
        }
        val report = run(count, api, store, now)
        assertEquals(0, api.resolves.get())
        assertEquals(0, api.candles.get())
        assertEquals(count, report.calls.size)
        assertEquals(42.0, report.calls[0].d1.value!!, 1e-9)
    }

    @Test fun unsettledGradeAtExactlyFiveMinutesSkipsTheNetwork() = runBlocking {
        val api = CountingApi()
        val store = NoCapStore.memory()
        val now = Instant.ofEpochSecond(POSTED + 3 * 86_400)
        store.saveToken(ADDRESS, token(ADDRESS), now)
        store.saveGrade(ADDRESS, POSTED / 60, freshPartial(), now.minus(Duration.ofMinutes(5)))
        val report = run(1, api, store, now)
        assertEquals(0, api.resolves.get())
        assertEquals(0, api.candles.get())
        assertEquals(GradeState.TOO_NEW, report.calls.single().d1.state)
    }

    @Test fun unsettledGradeOneSecondPastFiveMinutesIsRefetched() = runBlocking {
        val api = CountingApi()
        val store = NoCapStore.memory()
        val now = Instant.ofEpochSecond(POSTED + 3 * 86_400)
        store.saveToken(ADDRESS, token(ADDRESS), now)
        store.saveGrade(ADDRESS, POSTED / 60, freshPartial(), now.minus(Duration.ofMinutes(5)).minusSeconds(1))
        val report = run(1, api, store, now)
        assertEquals(0, api.resolves.get())
        assertEquals(1, api.candles.get())
        assertEquals(20.0, report.calls.single().d1.value!!, 1e-9)
    }

    private fun settled(entryAt: Long) = GradeResult(
        state = GradeState.GRADED,
        entryPrice = 1.0,
        entryAt = entryAt,
        horizons = Horizon.entries.associateWith { HorizonGrade(GradeState.GRADED, 42.0, 42.0, false) },
        peakValue = 50.0,
        peakAt = entryAt + 10,
    )

    private fun freshPartial() = GradeResult(
        state = GradeState.GRADED,
        entryPrice = 1.0,
        entryAt = POSTED,
        horizons = mapOf(
            Horizon.H1 to HorizonGrade(GradeState.GRADED, 42.0, 42.0, false),
            Horizon.D1 to HorizonGrade(GradeState.TOO_NEW),
            Horizon.D7 to HorizonGrade(GradeState.TOO_NEW),
        ),
    )

    private fun token(address: String) = ResolvedToken(
        address, Resolved(ResolvedKind.TOKEN, address), "T", "Coin", null, 1.0, Instant.ofEpochSecond(POSTED - 7200),
    )

    private suspend fun run(count: Int, api: NoCapApi, store: NoCapStore, now: Instant): GroupReport {
        val posts = ADDRESSES.take(count).mapIndexed { i, address ->
            SamplePost(i + 1L, POSTED + i * 3_600L, "new coin $address", emptyList(), emptyList())
        }
        val src = SampleSource(SampleFile(note = "n", groups = listOf(SampleGroup(-1, "G (sample)", "a rule", posts))))
        val baseline = Baseline(emptyMap(), LocalDate.of(2026, 12, 9))
        val events = GradingPipeline(api, baseline, store) { now }.run(src, src.groups().single(), src.ruleOf(-1)).toList()
        return (events.last() as GradingEvent.Finished).report
    }
}

private val ADDRESSES = listOf(
    ADDRESS,
    "HxehLPhrk8e93kZx4sW3u5MZnSdv9N4vo2FUTYH7W3oR",
    "Bapx7eN9wZVmKxcjWompneMDS5rCELBJkEd8dCnaojJ7",
    "4eyyLEujRBjGJLQcmqJ4287W2cFzhdCTVC4po5MxDYR2",
    "FLimMAc9h535g7brHF1g5UVYFddYKoM5MewpbngcfkC7",
    "6Mrj7MhWw37TbGZW4988Nd62hrtNeYgCZdrGRoAoLGJw",
    "hzKEN8pNySZwRHTjVhaA4tEeJNuWwuEzA38qqrhohDz",
    "GHVT5aEeLzZ11eS6PWbtznkLmbqC4CH7ecXtoxk27pex",
    "F7eagjPLPFgKbTKF6kuvwwSMSoJCnnTPJd3qtKcRCHXg",
    "GuU6WZmGyn7DCHJh7so9WaWqB6ymGuJ45VHFW3wUrjqC",
    "4xFVnb6etHFjnes3NQFr1zZny2pLJXeEJ4BZL373WwKy",
    "JBHfxzp2CYGGwjug7CACXnK8LGX3JdfHS4fZ6HgwxSUw",
)
