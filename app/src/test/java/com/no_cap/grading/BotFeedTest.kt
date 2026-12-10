package com.no_cap.grading

import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.CandleSet
import com.no_cap.core.verdict.Baseline
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.ResolvedToken
import com.no_cap.data.api.SampleLive
import com.no_cap.core.calls.Resolved
import com.no_cap.core.calls.ResolvedKind
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.HistoryScan
import com.no_cap.telegram.MessageSource
import com.no_cap.telegram.RawPost
import com.no_cap.telegram.ReadStop
import com.no_cap.telegram.SourceState
import com.no_cap.ui.telegram.readFactsLine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

private const val ADDR = "G5UtW8NyJEBraDGACruWsVvC2Hiv61cn3PT8Xnb1kkX"
private const val GROUP = -7L
private val NOW = Instant.parse("2026-12-10T12:00:00Z")
private val POSTED = Instant.parse("2026-12-09T12:00:00Z")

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
)

class BotFeedTest {
    @Test fun nineBotPostsAreNotAFeedAndTenAre() {
        assertFalse(isBotFeed(0, 9))
        assertTrue(isBotFeed(0, 10))
        assertFalse(isBotFeed(0, 0))
    }

    @Test fun theRatioBorderIsFourTimesThePeople() {
        assertFalse(isBotFeed(5, 19))
        assertTrue(isBotFeed(5, 20))
        assertFalse(isBotFeed(3, 11))
        assertTrue(isBotFeed(3, 12))
    }

    @Test fun nineAddressBotsAreDroppedAndTenAreKept() {
        val nine = postsToGrade(mixed(0, 9))
        assertFalse(nine.botFeed)
        assertTrue(nine.posts.isEmpty())
        assertEquals(9, nine.ignoredBotPosts)

        val ten = postsToGrade(mixed(0, 10))
        assertTrue(ten.botFeed)
        assertEquals(10, ten.posts.size)
        assertEquals(0, ten.ignoredBotPosts)
    }

    @Test fun justUnderFourTimesDropsBotsAndFourTimesKeepsThem() {
        val under = postsToGrade(mixed(5, 19))
        assertFalse(under.botFeed)
        assertEquals(5, under.posts.size)
        assertEquals(19, under.ignoredBotPosts)

        val over = postsToGrade(mixed(5, 20))
        assertTrue(over.botFeed)
        assertEquals(25, over.posts.size)
        assertEquals(0, over.ignoredBotPosts)
    }

    @Test fun botPostsWithoutAnAddressDoNotMakeAFeed() {
        val chatter = postsToGrade(mixed(0, 10, "hello"))
        assertFalse(chatter.botFeed)
        assertTrue(chatter.posts.isEmpty())
        assertEquals(10, chatter.ignoredBotPosts)
    }

    @Test fun aWarningDoesNotCountTowardTheBotTotal() {
        val posts = mixed(0, 9) + raw(100, "rug $ADDR", bot = true)
        val graded = postsToGrade(posts)
        assertFalse(graded.botFeed)
        assertTrue(graded.posts.isEmpty())
        assertEquals(10, graded.ignoredBotPosts)
    }

    @Test fun aBotFeedIsGradedIncludingTheBotsPosts() = runBlocking {
        val posts = ADDRESSES.mapIndexed { i, address -> raw(i + 1L, "new coin $address", bot = true) }
        val oldest = Instant.parse("2026-12-06T00:00:00Z")
        val scan = HistoryScan(NOW, 3000, ReadStop.CAP, oldest)
        val report = grade(posts, scan)
        assertEquals(10, report.calls.size)
        assertTrue(report.read.botFeed)
        assertEquals(0, report.read.ignoredBotPosts)
        assertEquals(oldest, report.read.oldestAt)
        val line = readFactsLine(report.read, NOW)
        assertEquals(
            "Read the newest 3,000 posts (back to Dec 6). Calls here are posted by a bot, so its posts are graded.",
            line,
        )
        assertFalse(line.contains("90"))
    }

    @Test fun nineBotCallsStayOutAndThePersonIsGraded() = runBlocking {
        val bots = ADDRESSES.take(9).mapIndexed { i, address -> raw(i + 1L, "new coin $address", bot = true) }
        val human = raw(10, "new coin ${ADDRESSES[9]}", bot = false)
        val report = grade(bots + human, null)
        assertEquals(listOf(ADDRESSES[9]), report.calls.map { it.mint })
        assertFalse(report.read.botFeed)
        assertEquals(9, report.read.ignoredBotPosts)
    }

    private fun mixed(human: Int, bot: Int, text: String = "new coin $ADDR"): List<RawPost> {
        val people = List(human) { raw(it.toLong(), text, bot = false) }
        val bots = List(bot) { raw((human + it).toLong(), text, bot = true) }
        return people + bots
    }

    private fun raw(id: Long, text: String, bot: Boolean) =
        RawPost(GROUP, id, POSTED, null, text, emptyList(), emptyList(), fromBot = bot)

    private suspend fun grade(posts: List<RawPost>, scan: HistoryScan?): GroupReport {
        val baseline = Baseline(emptyMap(), LocalDate.of(2026, 12, 9))
        val events = GradingPipeline(TinyApi(), baseline) { NOW }
            .run(FixedSource(posts, scan), GroupInfo(GROUP, "Feed", false, null), null)
            .toList()
        return (events.last() as GradingEvent.Finished).report
    }
}

private class FixedSource(private val posts: List<RawPost>, private val scan: HistoryScan?) : MessageSource {
    override val state: StateFlow<SourceState> = MutableStateFlow(SourceState.Ready)

    override suspend fun groups(): List<GroupInfo> = emptyList()

    override fun history(groupId: Long, since: Instant, resumeFrom: Long?): Flow<RawPost> =
        posts.filter { it.postedAt >= since }.asFlow()

    override fun historyScan(groupId: Long): HistoryScan? = scan

    override fun live(groupIds: Set<Long>): Flow<RawPost> = emptyFlow()

    override suspend fun disconnect() = Unit
}

/** Resolve knows every address; candles double the price. No network. */
private class TinyApi : NoCapApi {
    override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> =
        addresses.associateWith {
            ResolvedToken(it, Resolved(ResolvedKind.TOKEN, it), "T" + it.take(3), "Coin", null, null, POSTED.minusSeconds(7200))
        }

    override suspend fun candles(mint: String, postMinute: Long): CandleSet {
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
