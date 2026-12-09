package com.no_cap.ui.call

import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.ui.groups.GroupsStyle

enum class QuizMark { TICK, CROSS }

/** The sentences on the call page. Money uses [GroupsStyle.dollars]. */
object CallCopy {
    private const val STAKE = 10.0

    fun symbolOrMint(symbol: String?, mint: String): String {
        val named = symbol?.trim()?.takeIf { it.isNotEmpty() }
        return named ?: shortMint(mint)
    }

    fun shortMint(mint: String): String {
        if (mint.length <= 8) return mint
        return mint.take(4) + "…" + mint.takeLast(4)
    }

    /**
     * Entry sentence. A report price wins. With no report price, [minutes] null means the candles
     * have not loaded; an empty or miss window is a real "no trade".
     * [postSec] is the start of the post minute.
     */
    fun entryText(reportPrice: Double?, minutes: List<Candle>?, postSec: Long): String {
        val known = reportPrice?.takeIf { it > 0.0 && it.isFinite() }
        if (known != null) return priced(known)
        if (minutes == null) return "Entry 1 min after the post: loading…"
        val open = ChartMath.entryOpen(minutes, postSec) ?: return "Entry 1 min after the post: no trade in the first hour"
        return priced(open)
    }

    fun horizonLine(title: String, grade: HorizonGrade): String = when (grade.state) {
        GradeState.TOO_NEW -> "After $title: not yet"
        GradeState.NO_TRADES -> "After $title: no trades"
        GradeState.UNKNOWN -> "After $title: no price"
        GradeState.GRADED -> gradedLine(title, grade)
    }

    /** Tick when the shown value is above $10, cross when it is below. Exactly $10 has neither. */
    fun quizMark(grade: HorizonGrade): QuizMark? {
        val shown = shown(grade) ?: return null
        return when {
            shown > STAKE -> QuizMark.TICK
            shown < STAKE -> QuizMark.CROSS
            else -> null
        }
    }

    /** The 7-day value, after the dead-pool rule, is under $5. */
    fun seeMe(d7: HorizonGrade): Boolean {
        val shown = shown(d7) ?: return false
        return shown < 5.0
    }

    fun peakLine(value: Double?, secondsAfterEntry: Long?, seeMe: Boolean = false): String? {
        if (value == null || !value.isFinite()) return null
        val line = peakSentence(value, secondsAfterEntry)
        return if (seeMe) "$line See me." else line
    }

    fun peakNote(price: Double): String = "peak, ${GroupsStyle.dollars(price)}"

    fun sampleLine(rule: String) = "Sample post, written by this rule: $rule"

    private fun priced(price: Double) = "Entry 1 min after the post: $10 at $${ChartMath.priceLabel(price)}"

    private fun peakSentence(value: Double, secondsAfterEntry: Long?): String {
        val money = "Peaked at ${GroupsStyle.dollars(value)}"
        if (secondsAfterEntry == null || secondsAfterEntry < 0) return "$money."
        val hours = secondsAfterEntry / 3600
        val whenText = if (hours < 1) "under 1 h after the entry" else "$hours h after the entry"
        return "$money, $whenText."
    }

    private fun gradedLine(title: String, grade: HorizonGrade): String {
        val shown = grade.value ?: grade.paper
        if (shown == null || !shown.isFinite()) return "After $title: no price"
        val money = "After $title: $10 → ${GroupsStyle.dollars(shown)}"
        if (!grade.dead) return money
        return "$money, no trades for 6 h, valued at what the pool would pay"
    }

    private fun shown(grade: HorizonGrade): Double? {
        if (grade.state != GradeState.GRADED) return null
        return (grade.value ?: grade.paper)?.takeIf { it.isFinite() }
    }
}
