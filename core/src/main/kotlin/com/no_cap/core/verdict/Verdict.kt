package com.no_cap.core.verdict

import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import java.time.Duration
import java.time.LocalDate
import kotlin.math.roundToLong

enum class AgeBucket { UNDER_1H, H1_TO_24H, D1_TO_7D, OLDER, ALL;
    companion object {
        /** The bucket for a token age; unknown age uses [ALL]. */
        fun of(age: Duration?): AgeBucket = when {
            age == null -> ALL
            age < Duration.ofHours(1) -> UNDER_1H
            age < Duration.ofHours(24) -> H1_TO_24H
            age < Duration.ofDays(7) -> D1_TO_7D
            else -> OLDER
        }
    }
}

/** What $10 on random coins of one age bucket became at one horizon. */
data class BaselineEntry(val median: Double, val mean: Double, val sample: Int)

/** The random-coin benchmark, dated. */
data class Baseline(val entries: Map<Pair<AgeBucket, Horizon>, BaselineEntry>, val date: LocalDate) {
    /** The entry for [bucket], or the overall one when that bucket is missing. */
    fun lookup(bucket: AgeBucket, horizon: Horizon): BaselineEntry? =
        entries[bucket to horizon] ?: entries[AgeBucket.ALL to horizon]
}

/** One graded call and the token's age when it was called. */
data class GradedCall(val grade: GradeResult, val age: Duration?)

enum class Verdict { TOO_FEW, NO_CAP, MID, CAP }

data class GroupSummary(
    val n: Int,
    val invested: Double,
    val back: Double,
    val median: Double,
    val best: Double,
    val worst: Double,
    val upCount: Int,
    val doubledCount: Int,
    val horizon: Horizon,
)

data class GroupVerdict(val verdict: Verdict, val summary: GroupSummary) {
    /** "$10 on each of 41 calls, sold a day later: $410 in, $268 back". */
    fun headline(): String {
        val s = summary
        val calls = if (s.n == 1) "call" else "calls"
        return "\$10 on each of ${s.n} $calls, sold ${later(s.horizon)}: \$${dollars(s.invested)} in, \$${dollars(s.back)} back"
    }

    /** "18 of 41 calls doubled at some point. 5 were still up a day later." */
    fun braggingCheck(): String {
        val s = summary
        val calls = if (s.n == 1) "call" else "calls"
        val verb = if (s.upCount == 1) "was" else "were"
        return "${s.doubledCount} of ${s.n} $calls doubled at some point. ${s.upCount} $verb still up ${later(s.horizon)}."
    }

    private fun dollars(x: Double) = x.roundToLong()
    private fun later(h: Horizon) = when (h) {
        Horizon.H1 -> "an hour later"
        Horizon.D1 -> "a day later"
        Horizon.D7 -> "a week later"
    }
}

private const val MIN_CALLS = 10
private const val STAKE = 10.0
private const val MID_MARGIN = 1.0
private const val EPS = 1e-9

/** Turns a group's graded calls into a verdict. */
object Verdicts {
    /**
     * The horizon a group is judged at: a day, unless too few of its calls are a day old yet and enough are
     * an hour old. A feed that posts thousands of times a day is judged on "sold an hour later".
     */
    fun headlineHorizon(calls: List<GradedCall>): Horizon {
        fun gradedAt(h: Horizon) = calls.count { it.grade.horizons[h]?.state == GradeState.GRADED }
        return if (gradedAt(Horizon.D1) < MIN_CALLS && gradedAt(Horizon.H1) >= MIN_CALLS) Horizon.H1 else Horizon.D1
    }

    fun judge(calls: List<GradedCall>, baseline: Baseline, horizon: Horizon = Horizon.D1): GroupVerdict {
        val graded = calls.filter { it.grade.horizons[horizon]?.state == GradeState.GRADED }
        val values = graded.map { it.grade.horizons.getValue(horizon).value ?: 0.0 }
        val summary = summarize(graded, values, horizon)
        val verdict = when {
            summary.n < MIN_CALLS -> Verdict.TOO_FEW
            summary.back >= summary.invested - EPS -> Verdict.NO_CAP
            beatsRandom(graded, summary.median, baseline, horizon) -> Verdict.MID
            else -> Verdict.CAP
        }
        return GroupVerdict(verdict, summary)
    }

    private fun summarize(graded: List<GradedCall>, values: List<Double>, h: Horizon) = GroupSummary(
        n = values.size,
        invested = STAKE * values.size,
        back = values.sum(),
        median = median(values),
        best = values.maxOrNull() ?: 0.0,
        worst = values.minOrNull() ?: 0.0,
        upCount = values.count { it > STAKE },
        doubledCount = graded.count { (it.grade.peakValue ?: 0.0) >= 2 * STAKE },
        horizon = h,
    )

    /** Median at least [MID_MARGIN] above the median of each call's age-matched baseline median. No baseline means no evidence. */
    private fun beatsRandom(graded: List<GradedCall>, median: Double, baseline: Baseline, h: Horizon): Boolean {
        val random = typicalRandom(graded, baseline, h) ?: return false
        return median >= random + MID_MARGIN - EPS
    }

    /**
     * What $10 on a typical random coin became: the median of each graded call's age-matched baseline median.
     * Null when nothing is graded at [horizon] or a call's age has no baseline entry.
     * MID asks the typical call to beat this by a dollar, so screens that show a comparison show this number.
     */
    fun typicalRandom(calls: List<GradedCall>, baseline: Baseline, horizon: Horizon = Horizon.D1): Double? {
        val graded = calls.filter { it.grade.horizons[horizon]?.state == GradeState.GRADED }
        if (graded.isEmpty()) return null
        val medians = graded.map { baseline.lookup(AgeBucket.of(it.age), horizon)?.median ?: return null }
        return median(medians)
    }

    private fun median(xs: List<Double>): Double {
        if (xs.isEmpty()) return 0.0
        val s = xs.sorted()
        val mid = s.size / 2
        return if (s.size % 2 == 1) s[mid] else (s[mid - 1] + s[mid]) / 2
    }
}
