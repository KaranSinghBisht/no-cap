package com.no_cap.core.verdict

import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import java.time.Duration
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class VerdictsTest {
    private fun baseline(overall: Double, vararg byBucket: Pair<AgeBucket, Double>): Baseline {
        val e = mutableMapOf<Pair<AgeBucket, Horizon>, BaselineEntry>()
        e[AgeBucket.ALL to Horizon.D1] = BaselineEntry(overall, overall, 1000)
        byBucket.forEach { (b, m) -> e[b to Horizon.D1] = BaselineEntry(m, m, 1000) }
        return Baseline(e, LocalDate.of(2026, 12, 9))
    }

    private fun call(value: Double, peak: Double = value, age: Duration? = null, state: GradeState = GradeState.GRADED) =
        GradedCall(
            GradeResult(
                GradeState.GRADED,
                horizons = mapOf(Horizon.D1 to HorizonGrade(state, value, value, false)),
                peakValue = peak,
            ),
            age,
        )

    private fun same(n: Int, value: Double) = List(n) { call(value) }
    private val base5 = baseline(5.0)

    @Test
    fun `9 graded calls is too few and 10 is judged`() {
        assertEquals(Verdict.TOO_FEW, Verdicts.judge(same(9, 20.0), base5).verdict)
        assertEquals(Verdict.NO_CAP, Verdicts.judge(same(10, 20.0), base5).verdict)
    }

    @Test
    fun `only calls graded at the horizon count`() {
        val calls = same(9, 20.0) + call(20.0, state = GradeState.TOO_NEW) + call(20.0, state = GradeState.NO_TRADES)
        val v = Verdicts.judge(calls, base5)
        assertEquals(9, v.summary.n)
        assertEquals(Verdict.TOO_FEW, v.verdict)
    }

    @Test
    fun `exactly break-even is no cap, a cent short is not`() {
        assertEquals(Verdict.NO_CAP, Verdicts.judge(same(10, 10.0), base5).verdict)
        assertEquals(Verdict.CAP, Verdicts.judge(same(10, 9.99), baseline(9.99)).verdict)
    }

    @Test
    fun `mid needs the median at least 1 above the baseline median`() {
        assertEquals(Verdict.MID, Verdicts.judge(same(10, 6.0), base5).verdict)
        assertEquals(Verdict.CAP, Verdicts.judge(same(10, 5.99), base5).verdict)
        assertEquals(Verdict.MID, Verdicts.judge(same(10, 7.0), base5).verdict)
    }

    /** Five calls on fresh coins (baseline 2) and five on old ones (baseline 8): medians 2,2,2,2,2,8,8,8,8,8 -> 5. */
    @Test
    fun `baseline is matched to each call's age`() {
        val b = baseline(0.0, AgeBucket.UNDER_1H to 2.0, AgeBucket.OLDER to 8.0)
        val calls = List(5) { call(6.0, age = Duration.ofMinutes(10)) } + List(5) { call(6.0, age = Duration.ofDays(30)) }
        assertEquals(Verdict.MID, Verdicts.judge(calls, b).verdict)
        val worse = List(5) { call(5.99, age = Duration.ofMinutes(10)) } + List(5) { call(5.99, age = Duration.ofDays(30)) }
        assertEquals(Verdict.CAP, Verdicts.judge(worse, b).verdict)
    }

    @Test
    fun `age buckets split at 1 hour, 1 day and 7 days, unknown is overall`() {
        assertEquals(AgeBucket.UNDER_1H, AgeBucket.of(Duration.ofMinutes(59)))
        assertEquals(AgeBucket.H1_TO_24H, AgeBucket.of(Duration.ofHours(1)))
        assertEquals(AgeBucket.D1_TO_7D, AgeBucket.of(Duration.ofHours(24)))
        assertEquals(AgeBucket.OLDER, AgeBucket.of(Duration.ofDays(7)))
        assertEquals(AgeBucket.ALL, AgeBucket.of(null))
    }

    @Test
    fun `missing bucket falls back to overall, no baseline at all means cap`() {
        val calls = List(10) { call(6.0, age = Duration.ofDays(3)) }
        assertEquals(Verdict.MID, Verdicts.judge(calls, base5).verdict)
        assertEquals(Verdict.CAP, Verdicts.judge(calls, Baseline(emptyMap(), LocalDate.of(2026, 12, 9))).verdict)
    }

    @Test
    fun `summary figures`() {
        val calls = listOf(call(0.0, peak = 3.0), call(4.0, peak = 20.0), call(10.0), call(12.0, peak = 25.0), call(30.0, peak = 40.0))
        val s = Verdicts.judge(calls, base5).summary
        assertEquals(5, s.n)
        assertEquals(50.0, s.invested)
        assertEquals(56.0, s.back)
        assertEquals(10.0, s.median)
        assertEquals(30.0, s.best)
        assertEquals(0.0, s.worst)
        assertEquals(2, s.upCount) // 10.0 is not above 10
        assertEquals(3, s.doubledCount) // peaks 20, 25, 40
    }

    @Test
    fun `median of an even count averages the middle two`() {
        assertEquals(5.0, Verdicts.judge(listOf(call(2.0), call(4.0), call(6.0), call(8.0)), base5).summary.median)
    }

    /** 5 calls at 20 (up, peak 25), 30 at 5, 6 at 3: back = 100 + 150 + 18 = 268; 13 more peaked at 25 -> 18 doubled. */
    @Test
    fun `headline and bragging check read like the spec`() {
        val calls = List(5) { call(20.0, peak = 25.0) } +
            List(13) { call(5.0, peak = 25.0) } + List(17) { call(5.0, peak = 12.0) } + List(6) { call(3.0, peak = 12.0) }
        val v = Verdicts.judge(calls, base5)
        assertEquals("\$10 on each of 41 calls, sold a day later: \$410 in, \$268 back", v.headline())
        assertEquals("18 of 41 calls doubled at some point. 5 were still up a day later.", v.braggingCheck())
    }

    @Test
    fun `dollars are rounded and singular forms read right`() {
        val v = Verdicts.judge(listOf(call(12.6, peak = 25.0)), base5)
        assertEquals("\$10 on each of 1 call, sold a day later: \$10 in, \$13 back", v.headline())
        assertEquals("1 of 1 call doubled at some point. 1 was still up a day later.", v.braggingCheck())
    }

    @Test
    fun `a horizon other than the default is used and worded`() {
        val c = GradedCall(GradeResult(GradeState.GRADED, horizons = mapOf(Horizon.D7 to HorizonGrade(GradeState.GRADED, 4.0, 4.0))), null)
        val v = Verdicts.judge(List(10) { c }, baseline(0.0), Horizon.D7)
        assertEquals(10, v.summary.n)
        assertEquals("\$10 on each of 10 calls, sold a week later: \$100 in, \$40 back", v.headline())
    }

    private fun aged(hourGraded: Boolean, dayGraded: Boolean) = GradedCall(
        GradeResult(
            GradeState.GRADED,
            horizons = mapOf(
                Horizon.H1 to HorizonGrade(if (hourGraded) GradeState.GRADED else GradeState.TOO_NEW, 9.0, 9.0),
                Horizon.D1 to HorizonGrade(if (dayGraded) GradeState.GRADED else GradeState.TOO_NEW, 7.0, 7.0),
            ),
        ),
        null,
    )

    @Test
    fun `the headline is a day later when 10 calls are a day old`() {
        val calls = List(10) { aged(hourGraded = true, dayGraded = true) } + List(50) { aged(true, false) }
        assertEquals(Horizon.D1, Verdicts.headlineHorizon(calls))
    }

    @Test
    fun `a busy new feed is judged an hour later, from 10 hour-old calls`() {
        val nine = List(9) { aged(true, true) }
        assertEquals(Horizon.H1, Verdicts.headlineHorizon(nine + aged(true, false)))
        assertEquals(Horizon.D1, Verdicts.headlineHorizon(List(9) { aged(true, false) }))
        assertEquals(Horizon.D1, Verdicts.headlineHorizon(emptyList()))
    }

    @Test
    fun `an hour-later verdict reads an hour later`() {
        val calls = List(12) { aged(hourGraded = true, dayGraded = false) }
        val v = Verdicts.judge(calls, baseline(0.0), Verdicts.headlineHorizon(calls))
        assertEquals("\$10 on each of 12 calls, sold an hour later: \$120 in, \$108 back", v.headline())
    }
}
