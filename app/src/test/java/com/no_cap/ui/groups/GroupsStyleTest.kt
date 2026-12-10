package com.no_cap.ui.groups

import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.Verdict
import com.no_cap.ui.common.coinSubtitle
import com.no_cap.ui.common.coinTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        assertEquals(GradeMark("NO CAP", "NO CAP", "Verdict: no cap"), GroupsStyle.gradeMark(Verdict.NO_CAP))
        assertEquals(GradeMark("MID", "MID", "Verdict: mid"), GroupsStyle.gradeMark(Verdict.MID))
        assertEquals(GradeMark("CAP", "CAP", "Verdict: cap"), GroupsStyle.gradeMark(Verdict.CAP))
        assertEquals(GradeMark("TOO FEW", "TOO FEW", "Verdict: too few"), GroupsStyle.gradeMark(Verdict.TOO_FEW))
        assertEquals("Dec 2026", GroupsStyle.reportMonth(LocalDate.of(2026, 12, 10)))
    }

    @Test fun listStatesAreSentences() {
        assertEquals("not yet", GroupsStyle.horizonText(HorizonGrade(GradeState.TOO_NEW)))
        assertEquals("no trade in the first hour", GroupsStyle.horizonText(HorizonGrade(GradeState.NO_TRADES)))
        assertEquals("no price", GroupsStyle.horizonText(HorizonGrade(GradeState.UNKNOWN)))
        assertEquals("$6.20", GroupsStyle.horizonText(HorizonGrade(GradeState.GRADED, value = 6.2)))
    }

    @Test fun missingNamesUseTheShortMint() {
        val mint = "AbcdEFGHwxyz"
        assertEquals("Abcd…wxyz", coinTitle(null, null, mint))
        assertEquals("Abcd…wxyz", coinTitle("N/A", "n/a", mint))
        assertEquals("Bonk", coinTitle("N/A", "Bonk", mint))
        assertEquals("BONK", coinTitle("BONK", "N/A", mint))
        assertEquals("Bonk the dog", coinSubtitle("BONK", "Bonk the dog"))
        assertNull(coinSubtitle("N/A", "N/A"))
        assertNull(coinSubtitle(null, "Bonk"))
    }
}
