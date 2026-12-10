package com.no_cap.tools.snapshot

import com.no_cap.core.calls.Resolved
import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.CandleSet
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.verdict.Verdict
import com.no_cap.tools.sample.SampleGroup
import com.no_cap.tools.sample.SamplePost
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

private const val POSTED = 1_700_000_100L
private val NOW = Instant.ofEpochSecond(POSTED + 20 * 86_400)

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
    "JBHfxzp2CYGGwjug7CACXnK8LGX3JdfHS4fZ6HgwxSUw",
)
private val ADDR_FAIL = ADDRESSES[2]
private val ADDR_NEW = ADDRESSES[3]

private class FakeSnapshotApi(
    private val noCandles: Set<String> = emptySet(),
    private val tooNew: Set<String> = emptySet(),
) : SnapshotApi {
    override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> =
        addresses.associateWith { addr ->
            ResolvedToken(
                addr,
                Resolved(ResolvedKind.TOKEN, "mint-$addr"),
                "SYM",
                "Coin",
                null,
                50_000.0,
                Instant.ofEpochSecond(POSTED - 7_200),
            )
        }

    override suspend fun candles(mint: String, postMinute: Long): CandleSet {
        if (mint.removePrefix("mint-") in noCandles) throw SnapshotApiException("down", retryable = false)
        val entry = (postMinute + 1) * 60
        fun c(t: Long, p: Double) = Candle(t, p, p, p, p, 1.0)
        val asOf = if (mint.removePrefix("mint-") in tooNew) entry + 3_600 else entry + 8 * 86_400
        val hour = if (mint.removePrefix("mint-") in tooNew) emptyList() else listOf(c(entry + 82_800, 2.0), c(entry + 7 * 86_400 - 3_600, 2.0))
        return CandleSet(minute = listOf(c(entry, 1.0)), hour = hour, lastTradeAt = asOf, asOf = asOf)
    }
}

class SnapshotBuilderTest {
    private val baseline = Baseline(emptyMap(), LocalDate.of(2026, 12, 9))

    private fun group(id: Long, title: String, posts: List<SamplePost>) =
        SampleGroup(id, title, "rule for $title", posts)

    private fun post(id: Int, address: String) =
        SamplePost(id, POSTED + id * 3_600L, "call $address", listOf("https://pump.fun/coin/$address"), emptyList())

    private fun grade(groups: List<SampleGroup>, api: SnapshotApi): List<ReportFile> = runBlocking {
        groups.map { SnapshotBuilder.gradeGroup(it, api, baseline, NOW) }
    }

    @Test
    fun twoGroupsFailedCallAndTooNewHorizon() {
        val posts = ADDRESSES.mapIndexed { i, addr -> post(i + 1, addr) }
        val groups = listOf(
            group(-1, "Alpha (sample)", posts),
            group(-2, "Beta (sample)", posts.take(10)),
        )
        val reports = grade(groups, FakeSnapshotApi(noCandles = setOf(ADDR_FAIL), tooNew = setOf(ADDR_NEW)))
        assertEquals(2, reports.size)
        val first = reports[0]
        assertEquals(12, first.calls.size)
        assertEquals(1, first.calls.count { it.failed })
        val tooNewCall = first.calls.first { it.mint == "mint-$ADDR_NEW" }
        assertEquals(GradeState.TOO_NEW.name, tooNewCall.d1.state)
        assertEquals(Verdict.NO_CAP, Verdict.valueOf(first.verdict))
        assertEquals("rule for Alpha (sample)", first.rule)
        assertTrue(first.headline.contains("\$10 on each of 10 calls"))
        assertEquals(10, reports[1].calls.size)
    }

    @Test
    fun snapshotWrapperHasVersionAndReports() {
        val report = grade(listOf(group(-1, "G", listOf(post(1, ADDRESSES[0])))), FakeSnapshotApi()).single()
        val file = SnapshotFile(generatedAt = 99, reports = listOf(report))
        val json = SnapshotStoreJson.encodeToString(SnapshotFile.serializer(), file)
        val back = SnapshotStoreJson.decodeFromString(SnapshotFile.serializer(), json)
        assertEquals(1, back.version)
        assertEquals(99, back.generatedAt)
        assertEquals(1, back.reports.size)
        assertEquals(Horizon.D1.name, back.reports[0].summary.horizon)
    }
}