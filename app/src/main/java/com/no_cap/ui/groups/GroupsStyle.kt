package com.no_cap.ui.groups

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.Verdict
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapType
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class GradeMark(val letter: String, val word: String, val description: String)

/** Colours, type, and the words on the groups screens. */
object GroupsStyle {
    val padding = 14.dp
    val gap = 8.dp
    val tight = 4.dp

    const val MASTHEAD = "NO CAP"
    const val STUDENT = "STUDENT"
    const val BRAGGING = "Bragging check:"
    const val SIGN_OFF = "Signed, a friend who checked the receipts"

    @Composable
    fun verdictColor(verdict: Verdict): Color = NoCapColors.verdictInk(verdict)

    fun verdictLabel(verdict: Verdict): String = when (verdict) {
        Verdict.NO_CAP -> "No cap"
        Verdict.MID -> "Mid"
        Verdict.CAP -> "Cap"
        Verdict.TOO_FEW -> "Too few to judge"
    }

    fun gradeMark(verdict: Verdict): GradeMark = when (verdict) {
        Verdict.NO_CAP -> GradeMark("NO CAP", "NO CAP", "Verdict: no cap")
        Verdict.MID -> GradeMark("MID", "MID", "Verdict: mid")
        Verdict.CAP -> GradeMark("CAP", "CAP", "Verdict: cap")
        Verdict.TOO_FEW -> GradeMark("TOO FEW", "TOO FEW", "Verdict: too few")
    }

    private val timeFormat = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.getDefault()).withZone(ZoneId.systemDefault())
    private val monthFormat = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)

    fun time(at: Instant): String = timeFormat.format(at)

    fun reportMonth(today: LocalDate = LocalDate.now()): String = monthFormat.format(today)

    /** "updated 5 min ago". Whole minutes, and 0 when the report was just saved. */
    fun updatedAgo(at: Instant, now: Instant = Instant.now()): String {
        val minutes = Duration.between(at, now).toMinutes().coerceAtLeast(0)
        return "updated $minutes min ago"
    }

    fun dollars(x: Double): String = String.format(Locale.US, "$%.2f", x)

    /** "$6.20" for a graded horizon, otherwise the reason it has no value. */
    fun horizonText(h: HorizonGrade): String = when (h.state) {
        GradeState.GRADED -> dollars(h.value ?: 0.0)
        GradeState.TOO_NEW -> "not yet"
        GradeState.NO_TRADES -> "no trade in the first hour"
        GradeState.UNKNOWN -> "no price"
    }

    @Composable fun mastheadStyle(): TextStyle = NoCapType.masthead
    @Composable fun subtitleStyle(): TextStyle = NoCapType.subtitle
    @Composable fun nameStyle(): TextStyle = NoCapType.name
    @Composable fun bodyStyle(): TextStyle = NoCapType.body
    @Composable fun largeStyle(): TextStyle = NoCapType.bodyLarge
    @Composable fun smallStyle(): TextStyle = NoCapType.small
    @Composable fun creditStyle(): TextStyle = NoCapType.credit
    @Composable fun labelStyle(): TextStyle = NoCapType.label
}
