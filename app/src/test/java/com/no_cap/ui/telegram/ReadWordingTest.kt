package com.no_cap.ui.telegram

import com.no_cap.core.calls.CallStats
import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.GroupSummary
import com.no_cap.core.verdict.Verdict
import com.no_cap.grading.GroupReport
import com.no_cap.grading.ReadFacts
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.ReadStop
import com.no_cap.ui.common.motion.callsLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ReadWordingTest {
    private val now = Instant.parse("2026-12-10T00:00:00Z")

    @Test fun eachStopReasonIsSaidInTheReadLine() {
        val dead = facts(0, 3, "2026-06-03T00:00:00Z", ReadStop.AGE)
        val deadLine = "Telegram returned 3 messages. The newest is from Jun 3, over 90 days ago, so there is nothing to grade."
        assertEquals(deadLine, readFactsLine(dead, now))
        assertEquals(deadLine, ownGroupNote(report(dead)))

        val ended = facts(2, 2, "2026-09-11T00:00:00Z", ReadStop.END)
        assertEquals(
            "Read 2 posts from the last 90 days (the channel has posted 2 times since Sep 11).",
            readFactsLine(ended, now),
        )

        val capped = facts(3000, 3000, "2026-12-10T00:00:00Z", ReadStop.CAP).copy(
            oldestAt = Instant.parse("2026-12-06T00:00:00Z"),
        )
        val capLine = readFactsLine(capped, now)
        assertEquals("Read the newest 3,000 posts (back to Dec 6).", capLine)
        assertFalse(capLine.contains("90"))

        val aged = facts(2, 40, "2026-12-01T00:00:00Z", ReadStop.AGE)
        assertTrue(readFactsLine(aged, now).endsWith("Reading stopped at 90 days back."))

        val none = facts(0, 0, null, ReadStop.END)
        assertEquals("Telegram returned no messages, so there is nothing to grade.", readFactsLine(none, now))
    }

    @Test fun aCappedGroupSaysSinceTheOldestPostAndNotNinetyDays() {
        val read = facts(1200, 3000, "2026-12-10T00:00:00Z", ReadStop.CAP).copy(
            oldestAt = Instant.parse("2026-12-06T00:00:00Z"),
            postsWithAddress = 400,
        )
        val page = postsReadLine(report(read).copy(calls = emptyList()))
        assertEquals("Read 1,200 posts since Dec 6 · 400 with a coin address · 0 calls graded", page)
        assertEquals("12 calls · sold a day later · since Dec 6", callsLine(12, Horizon.D1, coveredSince(read)))
        assertEquals("No calls found since Dec 6.", noCallsFoundLine(read))
        assertFalse(page.contains("90"))
        assertFalse(noCallsFoundLine(read).contains("90"))
        val note = ownGroupNote(report(read))
        assertEquals(
            "Read the newest 3,000 posts (back to Dec 6). 400 had a coin address we could resolve.",
            note,
        )
        assertFalse(note!!.contains("90"))
    }

    @Test fun aBotFeedSaysItsPostsAreGraded() {
        val read = facts(40, 40, "2026-12-01T00:00:00Z", ReadStop.END).copy(botFeed = true)
        val line = readFactsLine(read, now)
        assertTrue(line.endsWith("Calls here are posted by a bot, so its posts are graded."))
        assertTrue(postsReadLine(report(read)).endsWith("Calls here are posted by a bot, so its posts are graded."))
    }

    @Test fun ignoredBotPostsAreCounted() {
        val read = facts(10, 222, "2026-12-01T00:00:00Z", ReadStop.END).copy(ignoredBotPosts = 212)
        val line = readFactsLine(read, now)
        assertTrue(line.endsWith("Ignored 212 posts by bots (buy bots and trackers)."))
        assertTrue(postsReadLine(report(read)).endsWith("Ignored 212 posts by bots (buy bots and trackers)."))
        val one = facts(1, 2, "2026-12-01T00:00:00Z", ReadStop.END).copy(ignoredBotPosts = 1)
        assertTrue(readFactsLine(one, now).endsWith("Ignored 1 post by bots (buy bots and trackers)."))
    }

    @Test fun aCappedReadWithNothingToGradeDoesNotClaimNinetyDays() {
        val read = facts(0, 3000, "2026-12-10T00:00:00Z", ReadStop.CAP).copy(
            oldestAt = Instant.parse("2026-12-06T00:00:00Z"),
            ignoredBotPosts = 212,
        )
        assertEquals(
            "Read the newest 3,000 posts (back to Dec 6). Telegram returned 3,000 messages, and none of them is a post we can grade. Ignored 212 posts by bots (buy bots and trackers).",
            readFactsLine(read, now),
        )
    }

    private fun facts(posts: Int, seen: Int, at: String?, stop: ReadStop) = ReadFacts(
        posts, 0, 0, 0, 0, emptyList(),
        newestAt = at?.let(Instant::parse),
        messagesSeen = seen,
        stop = stop,
    )

    private fun report(read: ReadFacts) = GroupReport(
        group = GroupInfo(1, "G", true, null),
        rule = null,
        verdict = Verdict.TOO_FEW,
        summary = GroupSummary(0, 10.0, 10.0, 10.0, 10.0, 10.0, 0, 0, Horizon.D1),
        headline = "",
        braggingCheck = "",
        stats = CallStats(0, 0, 0, 0),
        capped = false,
        totalBeforeCap = 0,
        calls = emptyList(),
        read = read,
    )
}
