package com.no_cap.grading

import com.no_cap.core.calls.Resolved
import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.CandleSet
import com.no_cap.core.grade.GradeState
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.verdict.Verdict
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.ResolvedToken
import com.no_cap.data.api.SampleLive
import com.no_cap.data.sample.SampleFile
import com.no_cap.data.sample.SampleGroup
import com.no_cap.data.sample.SamplePost
import com.no_cap.data.sample.SampleSource
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

private val ADDRESSES = listOf(
        "G5UtW8NyJEBraDGACruWsVvC2Hiv61cn3PT8Xnb1kkX",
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
        "JBHfxzp2CYGGwjug7CACXnK8LGX3JdfHS4fZ6HgwxSUw"
)

private const val POSTED = 1_700_000_100L
private val NOW = Instant.ofEpochSecond(POSTED + 20 * 86_400)

/** No network: resolve knows every address; candles double the price, except for [noCandles]. */
private class FakeApi(private val noCandles: Set<String> = emptySet()) : NoCapApi {
    override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> =
        addresses.associateWith {
            ResolvedToken(it, Resolved(ResolvedKind.TOKEN, it), "T" + it.take(3), "Coin", null, null, Instant.ofEpochSecond(POSTED - 7200))
        }

    override suspend fun candles(mint: String, postMinute: Long): CandleSet {
        if (mint in noCandles) throw ApiError.Server(502)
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

class GradingPipelineTest {
    private fun source(count: Int): SampleSource {
        val posts = ADDRESSES.take(count).mapIndexed { i, a ->
            SamplePost(i + 1L, POSTED + i * 3_600L, "new coin $a", emptyList(), emptyList())
        }
        return SampleSource(SampleFile(note = "n", groups = listOf(SampleGroup(-1, "G (sample)", "a rule", posts))))
    }

    private suspend fun run(count: Int, api: NoCapApi): List<GradingEvent> {
        val src = source(count)
        val baseline = Baseline(emptyMap(), LocalDate.of(2026, 12, 9))
        return GradingPipeline(api, baseline) { NOW }.run(src, src.groups().single(), src.ruleOf(-1)).toList()
    }

    @Test fun postsBecomeCallsGradesAndAVerdict() = runBlocking {
        val events = run(12, FakeApi())
        val report = (events.last() as GradingEvent.Finished).report
        assertEquals(12, report.calls.size)
        assertEquals(Verdict.NO_CAP, report.verdict)
        assertEquals("a rule", report.rule)
        assertTrue(report.headline.startsWith("\$10 on each of 12 calls"))
        assertEquals(20.0, report.calls[0].d1.value!!, 1e-9)
        assertEquals(GradeState.GRADED, report.calls[0].state)
        val progress = events.filterIsInstance<GradingEvent.Progress>()
        val grading = progress.filter { it.phase == GradePhase.GRADING }
        assertEquals(GradingEvent.Progress(0, 12), grading.first())
        assertEquals(GradingEvent.Progress(12, 12), grading.last())
        assertTrue(progress.any { it.phase == GradePhase.RESOLVING && it.total == 12 })
    }

    @Test fun fewCallsAreTooFew() = runBlocking {
        val report = (run(3, FakeApi()).last() as GradingEvent.Finished).report
        assertEquals(Verdict.TOO_FEW, report.verdict)
        assertEquals(3, report.calls.size)
    }

    @Test fun oneFailedCallDoesNotFailTheGroup() = runBlocking {
        val report = (run(12, FakeApi(noCandles = setOf(ADDRESSES[2]))).last() as GradingEvent.Finished).report
        assertEquals(1, report.failedCount)
        assertEquals(11, report.summary.n)
        assertEquals(Verdict.NO_CAP, report.verdict)
    }

    @Test fun hopelessPostsGiveNoCalls() = runBlocking {
        val report = (run(0, FakeApi()).last() as GradingEvent.Finished).report
        assertTrue(report.calls.isEmpty())
        assertEquals(Verdict.TOO_FEW, report.verdict)
    }
}
