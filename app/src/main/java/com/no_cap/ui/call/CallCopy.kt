package com.no_cap.ui.call

import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.ui.common.coinTitle
import com.no_cap.ui.common.motion.percentChange
import com.no_cap.ui.groups.GroupsStyle

enum class QuizMark { TICK, CROSS }

/** The sentences on the call page. Money uses [GroupsStyle.dollars]. */
object CallCopy {
    private const val STAKE = 10.0

    fun symbolOrMint(symbol: String?, mint: String): String = coinTitle(symbol, null, mint)

    fun shortMint(mint: String): String = com.no_cap.ui.common.shortMint(mint)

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

    /** "not yet", "no trades", or "no price" when the horizon has no figure. */
    fun horizonPending(grade: HorizonGrade): String? = when (grade.state) {
        GradeState.TOO_NEW -> "not yet"
        GradeState.NO_TRADES -> "no trades"
        GradeState.UNKNOWN -> "no price"
        GradeState.GRADED -> if (shown(grade) == null) "no price" else null
    }

    fun horizonShown(grade: HorizonGrade): Double? = shown(grade)

    /** "$10 → $2.44". [shown] is the stake after the horizon, not the coin price. */
    fun horizonValue(shown: Double): String = "\$10 → ${GroupsStyle.dollars(shown)}"

    fun horizonChange(shown: Double): Int? = percentChange(STAKE, shown)

    fun horizonDeadNote(grade: HorizonGrade): String? =
        if (grade.state == GradeState.GRADED && grade.dead) "no trades for 6 h" else null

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

    fun peakLine(value: Double?, secondsAfterEntry: Long?): String? {
        if (value == null || !value.isFinite()) return null
        return peakSentence(value, secondsAfterEntry)
    }

    /** Price of one coin at the high, so it cannot be read as the $10 stake. */
    fun peakNote(price: Double): String = "peak ${GroupsStyle.dollars(price)}"

    fun sampleLine(rule: String) = "Sample post, written by this rule: $rule"

    private fun priced(price: Double) = "Entry 1 min after the post: $10 at $${ChartMath.priceLabel(price)}"

    private fun peakSentence(value: Double, secondsAfterEntry: Long?): String {
        val money = "Your \$10 peaked at ${GroupsStyle.dollars(value)}"
        if (secondsAfterEntry == null || secondsAfterEntry < 0) return "$money."
        val hours = secondsAfterEntry / 3600
        val whenText = if (hours < 1) "under 1 h after the entry" else "$hours h after the entry"
        return "$money, $whenText."
    }

    private fun shown(grade: HorizonGrade): Double? {
        if (grade.state != GradeState.GRADED) return null
        return (grade.value ?: grade.paper)?.takeIf { it.isFinite() }
    }
}
