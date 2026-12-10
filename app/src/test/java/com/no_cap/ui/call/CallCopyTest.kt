package com.no_cap.ui.call

import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class CallCopyTest {
    @Test fun horizonLines() {
        val graded = HorizonGrade(GradeState.GRADED, paper = 13.8, value = 13.8)
        assertEquals("After 1 hour: $10 → $13.80", CallCopy.horizonLine("1 hour", graded))
        assertEquals("After 1 day: not yet", CallCopy.horizonLine("1 day", HorizonGrade(GradeState.TOO_NEW)))
        val dead = HorizonGrade(GradeState.GRADED, paper = 20.0, value = 4.0, dead = true)
        assertEquals(
            "After 7 days: $10 → $4.00, no trades for 6 h, valued at what the pool would pay",
            CallCopy.horizonLine("7 days", dead),
        )
        assertEquals("After 1 hour: no trades", CallCopy.horizonLine("1 hour", HorizonGrade(GradeState.NO_TRADES)))
        assertEquals("After 1 hour: no price", CallCopy.horizonLine("1 hour", HorizonGrade(GradeState.UNKNOWN)))
    }

    @Test fun peakLine() {
        assertEquals("Your $10 peaked at $21.40, 3 h after the entry.", CallCopy.peakLine(21.4, 3 * 3600))
        assertEquals("Your $10 peaked at $21.40.", CallCopy.peakLine(21.4, null))
        assertEquals("Your $10 peaked at $21.40, under 1 h after the entry.", CallCopy.peakLine(21.4, 120))
        assertNull(CallCopy.peakLine(null, 3 * 3600))
        assertEquals("Your $10 peaked at $1.90, 2 h after the entry. See me.", CallCopy.peakLine(1.9, 2 * 3600, seeMe = true))
        assertEquals("peak $881.98", CallCopy.peakNote(881.98))
    }

    @Test fun seeMeAndQuizMarks() {
        assertTrue(CallCopy.seeMe(HorizonGrade(GradeState.GRADED, paper = 6.0, value = 4.9)))
        assertFalse(CallCopy.seeMe(HorizonGrade(GradeState.GRADED, paper = 4.0, value = 5.0)))
        assertFalse(CallCopy.seeMe(HorizonGrade(GradeState.TOO_NEW)))
        assertEquals(QuizMark.TICK, CallCopy.quizMark(HorizonGrade(GradeState.GRADED, paper = 13.8, value = 13.8)))
        assertEquals(QuizMark.CROSS, CallCopy.quizMark(HorizonGrade(GradeState.GRADED, paper = 6.2, value = 6.2)))
        assertNull(CallCopy.quizMark(HorizonGrade(GradeState.GRADED, paper = 10.0, value = 10.0)))
        assertNull(CallCopy.quizMark(HorizonGrade(GradeState.TOO_NEW)))
    }

    @Test fun entrySampleAndMint() {
        val post = 1_700_000_000L
        assertEquals("Entry 1 min after the post: $10 at $0.0000123", CallCopy.entryText(0.0000123, null, post))
        assertEquals("Entry 1 min after the post: loading…", CallCopy.entryText(null, null, post))
        assertEquals("Entry 1 min after the post: no trade in the first hour", CallCopy.entryText(null, emptyList(), post))
        val from = post + 60
        val minutes = listOf(
            Candle(post, 9.0, 9.0, 9.0, 9.0, 1.0),
            Candle(from + 120, 1.5, 1.5, 1.5, 1.5, 1.0),
            Candle(from, 1.25, 1.25, 1.25, 1.25, 1.0),
            Candle(from + 3600, 8.0, 8.0, 8.0, 8.0, 1.0),
        )
        assertEquals("Entry 1 min after the post: $10 at $1.25", CallCopy.entryText(null, minutes, post))
        assertEquals("Entry 1 min after the post: $10 at $2", CallCopy.entryText(2.0, minutes, post))
        assertEquals("Sample post, written by this rule: first mint in the message", CallCopy.sampleLine("first mint in the message"))
        assertEquals("BONK", CallCopy.symbolOrMint("BONK", "AbcdEFGHwxyz"))
        assertEquals("Abcd…wxyz", CallCopy.symbolOrMint(null, "AbcdEFGHwxyz"))
        assertEquals("Abcd…wxyz", CallCopy.symbolOrMint("  ", "AbcdEFGHwxyz"))
        assertEquals("Abcd…wxyz", CallCopy.symbolOrMint("N/A", "AbcdEFGHwxyz"))
        assertEquals("Abcd…wxyz", CallCopy.symbolOrMint("n/a", "AbcdEFGHwxyz"))
        assertEquals("short", CallCopy.shortMint("short"))
    }

    @Test fun postTimeIsLocal() {
        val at = Instant.parse("2026-12-08T19:20:00Z")
        assertEquals("Tue Dec 8, 2:20 PM", CallStyle.postTime(at, ZoneOffset.ofHours(-5)))
        assertEquals("Tue Dec 8, 7:20 PM", CallStyle.postTime(at, ZoneOffset.UTC))
    }
}
