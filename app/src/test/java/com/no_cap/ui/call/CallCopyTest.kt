package com.no_cap.ui.call

import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        assertEquals("Peaked at $21.40, 3 h after the entry.", CallCopy.peakLine(21.4, 3 * 3600))
        assertEquals("Peaked at $21.40.", CallCopy.peakLine(21.4, null))
        assertEquals("Peaked at $21.40, under 1 h after the entry.", CallCopy.peakLine(21.4, 120))
        assertNull(CallCopy.peakLine(null, 3 * 3600))
    }

    @Test fun entrySampleAndMint() {
        assertEquals("Entry 1 min after the post: $10 at $0.0000123", CallCopy.entryLine(0.0000123))
        assertEquals("Entry 1 min after the post: no trade", CallCopy.entryLine(null))
        assertEquals("Sample post, written by this rule: first mint in the message", CallCopy.sampleLine("first mint in the message"))
        assertEquals("BONK", CallCopy.symbolOrMint("BONK", "AbcdEFGHwxyz"))
        assertEquals("Abcd…wxyz", CallCopy.symbolOrMint(null, "AbcdEFGHwxyz"))
        assertEquals("Abcd…wxyz", CallCopy.symbolOrMint("  ", "AbcdEFGHwxyz"))
        assertEquals("short", CallCopy.shortMint("short"))
    }

    @Test fun postTimeIsLocal() {
        val at = Instant.parse("2026-12-08T19:20:00Z")
        assertEquals("Tue Dec 8, 2:20 PM", CallStyle.postTime(at, ZoneOffset.ofHours(-5)))
        assertEquals("Tue Dec 8, 7:20 PM", CallStyle.postTime(at, ZoneOffset.UTC))
    }
}
