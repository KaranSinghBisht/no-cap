package com.no_cap.core.wallet

import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.verdict.GradedCall
import com.no_cap.core.verdict.Verdict
import com.no_cap.core.verdict.Verdicts
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToLong

/** One graded pick, plus the token's [createdAt] (null when unknown) to place it in an age bucket. */
data class GradedPick(val pick: Pick, val grade: GradeResult, val createdAt: Instant?)

/**
 * What a wallet's picks returned.
 *
 * [typical] is the median pick: what $10 on a pick usually became. [typicalRandom] is the same for random
 * coins of the picks' ages, null when there is no baseline. The verdict compares exactly these two, so the
 * screen shows them side by side. (A total against a sum of medians would flatter the wallet: a few big
 * winners lift a total, and a median has none.)
 */
data class YouGradedSummary(
    val n: Int,
    val invested: Double,
    val back: Double,
    val typical: Double,
    val typicalRandom: Double?,
    val verdict: Verdict,
    val horizon: Horizon,
) {
    /** "Your 23 picks, sold a day later: $230 in, $171 back". [whose] is "Its" for a wallet that isn't the user's. */
    fun headline(whose: String = "Your"): String {
        val picks = if (n == 1) "pick" else "picks"
        return "$whose $n $picks, sold ${later(horizon)}: \$${dollars(invested)} in, \$${dollars(back)} back"
    }

    /** "A typical pick: $10 became $7.00. A typical random coin of the same age: $8.00." */
    fun typicalLine(): String {
        val pick = "A typical pick: \$10 became ${cents(typical)}."
        return if (typicalRandom == null) pick else "$pick A typical random coin of the same age: ${cents(typicalRandom)}."
    }

    private fun dollars(x: Double) = x.roundToLong()
    private fun cents(x: Double) = String.format(Locale.US, "$%.2f", x)
    private fun later(h: Horizon) = when (h) {
        Horizon.H1 -> "an hour later"
        Horizon.D1 -> "a day later"
        Horizon.D7 -> "a week later"
    }
}

/** Grades the wallet's picks exactly like a group's calls, and adds the random-coin comparison. */
object YouGraded {
    fun summarize(picks: List<GradedPick>, baseline: Baseline, horizon: Horizon = Horizon.D1): YouGradedSummary {
        val calls = picks.map { GradedCall(it.grade, age(it)) }
        val group = Verdicts.judge(calls, baseline, horizon)
        return YouGradedSummary(
            n = group.summary.n,
            invested = group.summary.invested,
            back = group.summary.back,
            typical = group.summary.median,
            typicalRandom = Verdicts.typicalRandom(calls, baseline, horizon),
            verdict = group.verdict,
            horizon = horizon,
        )
    }

    private fun age(p: GradedPick): Duration? = p.createdAt?.let { Duration.between(it, p.pick.at) }
}
