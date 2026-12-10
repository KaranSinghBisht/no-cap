package com.no_cap.ui.groups

import com.no_cap.grading.GradePhase
import java.util.Locale

/** The sentence under a group's progress bar. */
fun gradingStatusLine(done: Int, total: Int, phase: GradePhase): String = when (phase) {
    GradePhase.WAITING -> "Waiting for the price server…"
    GradePhase.RESOLVING -> "Resolving ${grouped(total)} ${if (total == 1) "address" else "addresses"}…"
    GradePhase.GRADING -> if (total == 0) "Reading posts" else "Grading $done of $total calls"
}

private fun grouped(n: Int): String = if (n < 1000) n.toString() else String.format(Locale.US, "%,d", n)
