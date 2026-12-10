package com.no_cap.core.wallet

import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.AgeBucket
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.verdict.GradedCall
import com.no_cap.core.verdict.Verdict
import com.no_cap.core.verdict.Verdicts
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToLong

/** One graded pick, plus the token's [createdAt] (null when unknown) to place it in an age bucket. */
data class GradedPick(val pick: Pick, val grade: GradeResult, val createdAt: Instant?)

/** What your picks returned, against what random coins of the same age returned. */
data class YouGradedSummary(
    val n: Int,
    val invested: Double,
    val back: Double,
    val randomBack: Double?,
    val verdict: Verdict,
    val horizon: Horizon,
) {
    /** "Your 23 picks, sold a day later: $230 in, $171 back. Random coins of the same age: $188." */
    /** [whose] is "Its" for a wallet that isn't the user's. */
    fun headline(whose: String = "Your"): String {
        val picks = if (n == 1) "pick" else "picks"
        val base = "$whose $n $picks, sold ${later(horizon)}: \$${dollars(invested)} in, \$${dollars(back)} back"
        return if (randomBack != null) "$base. Random coins of the same age: \$${dollars(randomBack)}." else base
    }

    private fun dollars(x: Double) = x.roundToLong()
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
        val graded = picks.filter { it.grade.horizons[horizon]?.state == GradeState.GRADED }
        return YouGradedSummary(
            n = group.summary.n,
            invested = group.summary.invested,
            back = group.summary.back,
            randomBack = randomBack(graded, baseline, horizon),
            verdict = group.verdict,
            horizon = horizon,
        )
    }

    private fun age(p: GradedPick): Duration? = p.createdAt?.let { Duration.between(it, p.pick.at) }

    /** Sums the baseline median for each graded pick's age bucket; null when any pick has no entry. */
    private fun randomBack(graded: List<GradedPick>, baseline: Baseline, horizon: Horizon): Double? {
        var sum = 0.0
        for (p in graded) {
            val median = baseline.lookup(AgeBucket.of(age(p)), horizon)?.median ?: return null
            sum += median
        }
        return sum
    }
}
