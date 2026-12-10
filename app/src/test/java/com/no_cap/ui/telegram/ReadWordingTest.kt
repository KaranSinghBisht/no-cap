package com.no_cap.ui.telegram

import com.no_cap.core.calls.CallStats
import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.GroupSummary
import com.no_cap.core.verdict.Verdict
import com.no_cap.grading.GroupReport
import com.no_cap.grading.ReadFacts
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.ReadStop
import org.junit.Assert.assertEquals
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

        val capped = facts(3000, 3000, "2026-12-01T00:00:00Z", ReadStop.CAP)
        val capLine = readFactsLine(capped, now)
        assertTrue(capLine.contains("3,000"))
        assertTrue(capLine.contains("Reading stopped at the 3,000-post cap."))

        val aged = facts(2, 40, "2026-12-01T00:00:00Z", ReadStop.AGE)
        assertTrue(readFactsLine(aged, now).endsWith("Reading stopped at 90 days back."))

        val none = facts(0, 0, null, ReadStop.END)
        assertEquals("Telegram returned no messages, so there is nothing to grade.", readFactsLine(none, now))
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
