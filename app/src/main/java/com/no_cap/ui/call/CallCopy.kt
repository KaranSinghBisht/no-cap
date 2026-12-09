package com.no_cap.ui.call

import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.ui.groups.GroupsStyle

/** The sentences on the call page. Money uses [GroupsStyle.dollars]. */
object CallCopy {
    fun symbolOrMint(symbol: String?, mint: String): String {
        val named = symbol?.trim()?.takeIf { it.isNotEmpty() }
        return named ?: shortMint(mint)
    }

    fun shortMint(mint: String): String {
        if (mint.length <= 8) return mint
        return mint.take(4) + "…" + mint.takeLast(4)
    }

    fun entryLine(price: Double?): String {
        if (price == null || !price.isFinite() || price <= 0.0) return "Entry 1 min after the post: no trade"
        return "Entry 1 min after the post: $10 at $${ChartMath.priceLabel(price)}"
    }

    fun horizonLine(title: String, grade: HorizonGrade): String = when (grade.state) {
        GradeState.TOO_NEW -> "After $title: not yet"
        GradeState.NO_TRADES -> "After $title: no trades"
        GradeState.UNKNOWN -> "After $title: no price"
        GradeState.GRADED -> gradedLine(title, grade)
    }

    fun peakLine(value: Double?, secondsAfterEntry: Long?): String? {
        if (value == null || !value.isFinite()) return null
        val money = "Peaked at ${GroupsStyle.dollars(value)}"
        if (secondsAfterEntry == null || secondsAfterEntry < 0) return "$money."
        val hours = secondsAfterEntry / 3600
        val whenText = if (hours < 1) "under 1 h after the entry" else "$hours h after the entry"
        return "$money, $whenText."
    }

    fun sampleLine(rule: String) = "Sample post, written by this rule: $rule"

    private fun gradedLine(title: String, grade: HorizonGrade): String {
        val shown = grade.value ?: grade.paper
        if (shown == null || !shown.isFinite()) return "After $title: no price"
        val money = "After $title: $10 → ${GroupsStyle.dollars(shown)}"
        if (!grade.dead) return money
        return "$money, no trades for 6 h, valued at what the pool would pay"
    }
}
