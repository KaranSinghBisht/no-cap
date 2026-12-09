package com.no_cap.ui.groups

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.Verdict
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Everything about how the groups screens look lives here, until the visual direction is chosen. */
object GroupsStyle {
    val padding = 16.dp
    val gap = 8.dp

    @Composable
    fun verdictColor(verdict: Verdict): Color = when (verdict) {
        Verdict.NO_CAP -> Color(0xFF2E7D32)
        Verdict.MID -> Color(0xFFB26A00)
        Verdict.CAP -> Color(0xFFC62828)
        Verdict.TOO_FEW -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    fun verdictLabel(verdict: Verdict): String = when (verdict) {
        Verdict.NO_CAP -> "No cap"
        Verdict.MID -> "Mid"
        Verdict.CAP -> "Cap"
        Verdict.TOO_FEW -> "Too few to judge"
    }

    private val timeFormat = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.getDefault()).withZone(ZoneId.systemDefault())

    fun time(at: Instant): String = timeFormat.format(at)

    /** "updated 5 min ago". Whole minutes, and 0 when the report was just saved. */
    fun updatedAgo(at: Instant, now: Instant = Instant.now()): String {
        val minutes = Duration.between(at, now).toMinutes().coerceAtLeast(0)
        return "updated $minutes min ago"
    }

    fun dollars(x: Double): String = String.format(Locale.US, "$%.2f", x)

    /** "$6.20" for a graded horizon, otherwise the reason it has no value. */
    fun horizonText(h: HorizonGrade): String = when (h.state) {
        GradeState.GRADED -> dollars(h.value ?: 0.0)
        GradeState.TOO_NEW -> "TOO_NEW"
        GradeState.NO_TRADES -> "NO_TRADES"
        GradeState.UNKNOWN -> "n/a"
    }
}
