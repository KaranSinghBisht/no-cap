package com.no_cap.core.wallet

import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.AgeBucket
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.verdict.BaselineEntry
import com.no_cap.core.verdict.Verdict
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YouGradedTest {
    private val at = Instant.parse("2026-12-01T12:00:00Z")
    private var n = 0

    private fun pick(value: Double, age: Duration? = null, state: GradeState = GradeState.GRADED): GradedPick =
        GradedPick(
            Pick("M${n++}", at),
            GradeResult(GradeState.GRADED, horizons = mapOf(Horizon.D1 to HorizonGrade(state, value, value))),
            age?.let { at.minus(it) },
        )

    private fun baseline(
        overall: Double,
        vararg byBucket: Pair<AgeBucket, Double>,
        horizon: Horizon = Horizon.D1,
    ): Baseline {
        val entries = mutableMapOf<Pair<AgeBucket, Horizon>, BaselineEntry>()
        entries[AgeBucket.ALL to horizon] = BaselineEntry(overall, overall, 1000)
        byBucket.forEach { (b, m) -> entries[b to horizon] = BaselineEntry(m, m, 1000) }
        return Baseline(entries, LocalDate.of(2026, 12, 9))
    }

    @Test
    fun `randomBack sums each pick's age-bucket median`() {
        val b = baseline(
            5.0,
            AgeBucket.UNDER_1H to 2.0,
            AgeBucket.H1_TO_24H to 4.0,
            AgeBucket.D1_TO_7D to 6.0,
            AgeBucket.OLDER to 8.0,
        )
        val picks = listOf(
            pick(10.0, Duration.ofMinutes(30)), // UNDER_1H -> 2
            pick(10.0, Duration.ofHours(12)),   // H1_TO_24H -> 4
            pick(10.0, Duration.ofDays(2)),     // D1_TO_7D -> 6
            pick(10.0, Duration.ofDays(10)),    // OLDER -> 8
        )
        assertEquals(20.0, YouGraded.summarize(picks, b).randomBack!!, 1e-9)
    }

    @Test
    fun `an unknown age uses the overall entry`() {
        val b = baseline(5.0)
        val s = YouGraded.summarize(listOf(pick(10.0, null), pick(10.0, null)), b)
        assertEquals(10.0, s.randomBack!!, 1e-9) // 5 + 5
    }

    @Test
    fun `too-new picks are left out of n, back and randomBack`() {
        val b = baseline(5.0)
        val picks = listOf(
            pick(10.0, Duration.ofDays(1)),
            pick(10.0, Duration.ofDays(1), state = GradeState.TOO_NEW),
            pick(10.0, Duration.ofDays(1), state = GradeState.NO_TRADES),
        )
        val s = YouGraded.summarize(picks, b)
        assertEquals(1, s.n)
        assertEquals(10.0, s.back, 1e-9)
        assertEquals(5.0, s.randomBack!!, 1e-9)
    }

    /** 22 picks at 7 (OLDER -> 8) and 1 at 17 (D1_TO_7D -> 12): back 171, randomBack 188. */
    @Test
    fun `headline reads like the spec`() {
        val b = baseline(5.0, AgeBucket.OLDER to 8.0, AgeBucket.D1_TO_7D to 12.0)
        val picks = List(22) { pick(7.0, Duration.ofDays(10)) } + pick(17.0, Duration.ofDays(2))
        val s = YouGraded.summarize(picks, b)
        assertEquals(23, s.n)
        assertEquals(171.0, s.back, 1e-9)
        assertEquals(188.0, s.randomBack!!, 1e-9)
        assertEquals(
            "Your 23 picks, sold a day later: \$230 in, \$171 back. Random coins of the same age: \$188.",
            s.headline(),
        )
    }

    @Test
    fun `a singular pick and other horizons are worded`() {
        val b = baseline(5.0)
        val one = YouGraded.summarize(listOf(pick(12.6, Duration.ofDays(1))), b)
        assertEquals("Your 1 pick, sold a day later: \$10 in, \$13 back. Random coins of the same age: \$5.", one.headline())

        val p = GradedPick(
            Pick("M0", at),
            GradeResult(GradeState.GRADED, horizons = mapOf(Horizon.D7 to HorizonGrade(GradeState.GRADED, 4.0, 4.0))),
            null,
        )
        val week = YouGraded.summarize(List(10) { p }, baseline(5.0, horizon = Horizon.D7), Horizon.D7)
        assertEquals("Your 10 picks, sold a week later: \$100 in, \$40 back. Random coins of the same age: \$50.", week.headline())
    }

    @Test
    fun `the verdict follows the group rules`() {
        val b = baseline(5.0)
        assertEquals(Verdict.NO_CAP, YouGraded.summarize(List(10) { pick(20.0, Duration.ofDays(1)) }, b).verdict)
        assertEquals(Verdict.MID, YouGraded.summarize(List(10) { pick(6.0, Duration.ofDays(1)) }, b).verdict)
        assertEquals(Verdict.CAP, YouGraded.summarize(List(10) { pick(3.0, Duration.ofDays(1)) }, b).verdict)
        assertEquals(Verdict.TOO_FEW, YouGraded.summarize(List(9) { pick(20.0, Duration.ofDays(1)) }, b).verdict)
    }

    @Test
    fun `randomBack is null without any baseline entry`() {
        val empty = Baseline(emptyMap(), LocalDate.of(2026, 12, 9))
        val s = YouGraded.summarize(List(10) { pick(6.0, Duration.ofDays(1)) }, empty)
        assertNull(s.randomBack)
        assertEquals(Verdict.CAP, s.verdict)
        assertEquals("Your 10 picks, sold a day later: \$100 in, \$60 back", s.headline())
    }
}
