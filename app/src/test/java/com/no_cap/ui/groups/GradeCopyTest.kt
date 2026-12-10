package com.no_cap.ui.groups

import com.no_cap.grading.GradePhase
import org.junit.Assert.assertEquals
import org.junit.Test

class GradeCopyTest {
    @Test fun eachPhaseHasItsOwnLine() {
        assertEquals("Reading posts", gradingStatusLine(0, 0, GradePhase.GRADING))
        assertEquals("Grading 3 of 12 calls", gradingStatusLine(3, 12, GradePhase.GRADING))
        assertEquals("Resolving 1,240 addresses…", gradingStatusLine(0, 1240, GradePhase.RESOLVING))
        assertEquals("Resolving 1 address…", gradingStatusLine(1, 1, GradePhase.RESOLVING))
        assertEquals("Waiting for the price server…", gradingStatusLine(3, 12, GradePhase.WAITING))
    }
}
