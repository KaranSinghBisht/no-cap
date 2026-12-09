package com.no_cap.ui.groups

import com.no_cap.core.verdict.Verdict
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class GroupsStyleTest {
    @Test fun updatedLineIsWholeMinutes() {
        val at = Instant.parse("2026-06-01T00:00:00Z")
        assertEquals("updated 0 min ago", GroupsStyle.updatedAgo(at, at))
        assertEquals("updated 5 min ago", GroupsStyle.updatedAgo(at, at.plus(Duration.ofMinutes(5)).plusSeconds(30)))
        assertEquals("updated 0 min ago", GroupsStyle.updatedAgo(at, at.minusSeconds(10)))
    }

    @Test fun gradesMatchTheReportCard() {
        assertEquals(GradeMark("A", "NO CAP", "Grade A, no cap"), GroupsStyle.gradeMark(Verdict.NO_CAP))
        assertEquals(GradeMark("C−", "MID", "Grade C minus, mid"), GroupsStyle.gradeMark(Verdict.MID))
        assertEquals(GradeMark("F", "CAP", "Grade F, cap"), GroupsStyle.gradeMark(Verdict.CAP))
        assertEquals(GradeMark("Inc.", "TOO FEW", "Grade Inc., too few"), GroupsStyle.gradeMark(Verdict.TOO_FEW))
        assertEquals("Dec 2026", GroupsStyle.reportMonth(LocalDate.of(2026, 12, 10)))
    }
}
