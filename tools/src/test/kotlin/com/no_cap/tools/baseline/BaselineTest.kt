package com.no_cap.tools.baseline

import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Grader
import com.no_cap.core.grade.CandleSet
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.AgeBucket
import com.no_cap.tools.DAY
import com.no_cap.tools.HOUR
import com.no_cap.tools.Window
import com.no_cap.tools.candle
import com.no_cap.tools.coingecko.CandleWindows
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import kotlin.random.Random

class BaselineTest {
    private val window = Window(generatedAt = 1_800_000_000L)

    @Test
    fun rangeKeepsTheCallTimeInsideTheBucketAndTheWindow() {
        val createdAt = window.from + 10 * DAY
        for (bucket in AgeBucket.entries.filter { it != AgeBucket.ALL }) {
            val range = CallTimes.range(bucket, createdAt, window)
            assertNotNull(bucket.name, range)
            for (t in listOf(range!!.first, range.last)) {
                assertEquals(0L, t % 60)
                assertTrue(t in window.from..window.to)
                assertEquals(bucket, AgeBucket.of(Duration.ofSeconds(t - createdAt)))
            }
        }
    }

    @Test
    fun rangeIsNullWhenTheTokenCannotReachTheBucketInTheWindow() {
        assertNull(CallTimes.range(AgeBucket.OLDER, window.to - 2 * DAY, window))
        assertNull(CallTimes.range(AgeBucket.UNDER_1H, window.to + DAY, window))
        assertNull(CallTimes.range(AgeBucket.UNDER_1H, window.from - 2 * DAY, window))
    }

    @Test
    fun bucketBoundariesMatchAgeBucketOf() {
        val c = window.from + DAY
        assertEquals(c..c + HOUR - 60, CallTimes.range(AgeBucket.UNDER_1H, c, window))
        assertEquals(c + HOUR..c + DAY - 60, CallTimes.range(AgeBucket.H1_TO_24H, c, window))
        assertEquals(c + DAY..c + 7 * DAY - 60, CallTimes.range(AgeBucket.D1_TO_7D, c, window))
        assertEquals(c + 7 * DAY, CallTimes.range(AgeBucket.OLDER, c, window)?.first)
        assertEquals(window.to / 60 * 60, CallTimes.range(AgeBucket.OLDER, c, window)?.last)
    }

    @Test
    fun pickLandsInATradingHourAndIsRepeatable() {
        val createdAt = window.from + 2 * DAY
        val hours = listOf(
            candle(createdAt + 5 * DAY, volume = 10.0),
            candle(createdAt + 5 * DAY + 3 * HOUR, volume = 400.0),
            candle(createdAt + 5 * DAY + 9 * HOUR, volume = 900.0),
        )
        val a = CallTimes.pick(Random(1), AgeBucket.D1_TO_7D, createdAt, hours, window, 50.0)!!
        assertEquals(a, CallTimes.pick(Random(1), AgeBucket.D1_TO_7D, createdAt, hours, window, 50.0))
        val hourStarts = hours.filter { it.volumeUsd >= 50 }.map { it.t }
        assertTrue(hourStarts.any { a >= it && a < it + HOUR })
        assertEquals(0L, a % 60)
    }

    @Test
    fun pickIsNullWhenNoHourTradedEnoughInTheBucket() {
        val createdAt = window.from + 2 * DAY
        val quiet = listOf(candle(createdAt + 2 * DAY, volume = 49.0))
        assertNull(CallTimes.pick(Random(1), AgeBucket.D1_TO_7D, createdAt, quiet, window, 50.0))
        val wrongAge = listOf(candle(createdAt + 20 * DAY, volume = 500.0))
        assertNull(CallTimes.pick(Random(1), AgeBucket.D1_TO_7D, createdAt, wrongAge, window, 50.0))
    }

    @Test
    fun hourWindowMatchesWhatTheServerAsksFor() {
        val post = 29_780_412L
        val history = (-5L..200L).map { candle(post * 60 + it * HOUR, close = 1.0) }
        val hour = CandleWindows.hour(history, post)
        assertTrue(hour.all { it.t >= post * 60 - HOUR && it.t < CandleWindows.hourBefore(post) })
        assertEquals(172, history.filter { it.t < CandleWindows.hourBefore(post) }.takeLast(172).size)
        val minute = CandleWindows.minute(listOf(candle(post * 60), candle((post + 1) * 60), candle((post + 125) * 60), candle((post + 126) * 60)), post)
        assertEquals(listOf((post + 1) * 60, (post + 125) * 60), minute.map { it.t })
    }

    private fun graded(bucket: AgeBucket, d1: Double?, state: GradeState = GradeState.GRADED) = PairResult(
        bucket,
        GradeResult(
            GradeState.GRADED,
            horizons = mapOf(
                Horizon.H1 to HorizonGrade(GradeState.GRADED, 10.0, 10.0),
                Horizon.D1 to HorizonGrade(state, d1, d1),
                Horizon.D7 to HorizonGrade(GradeState.TOO_NEW),
            ),
        ),
    )

    @Test
    fun statsCountOnlyGradedHorizonsAndAddAnAllRow() {
        val rows = BaselineStats.rows(
            listOf(
                graded(AgeBucket.UNDER_1H, 4.0), graded(AgeBucket.UNDER_1H, 8.0), graded(AgeBucket.UNDER_1H, 30.0),
                graded(AgeBucket.OLDER, 10.0), graded(AgeBucket.OLDER, null, GradeState.TOO_NEW),
            ),
        )
        val under = rows.single { it.bucket == "UNDER_1H" && it.horizon == "D1" }
        assertEquals(3, under.n)
        assertEquals(8.0, under.median, 1e-9)
        assertEquals(14.0, under.mean, 1e-9)
        assertEquals(1, rows.single { it.bucket == "OLDER" && it.horizon == "D1" }.n)
        assertEquals(4, rows.single { it.bucket == "ALL" && it.horizon == "D1" }.n)
        assertTrue(rows.none { it.horizon == "D7" })
    }

    @Test
    fun theAppsOwnGraderTurnsCandlesIntoTheValueTheBaselineAverages() {
        val post = 1_000L
        val entry = (post + 1) * 60
        val minute = listOf(candle(entry, close = 1.0, open = 1.0), candle(entry + 3_540, close = 1.5))
        val hour = listOf(candle(entry - entry % HOUR + HOUR, close = 2.0))
        val set = CandleSet(minute, hour + (1..30).map { candle(entry - entry % HOUR + (it + 1) * HOUR, close = 2.0) }, entry, entry + 3 * DAY)
        val grade = Grader.grade(set, 1_000.0, post)
        assertEquals(GradeState.GRADED, grade.state)
        assertEquals(15.0, grade.horizons.getValue(Horizon.H1).value!!, 1e-9)
    }

    @Test
    fun baselineFileHasTheDocumentedShape() {
        val file = BaselineFile(generatedAt = 5, date = "2026-12-09", seed = 1, method = "m", entries = listOf(BaselineRow("UNDER_1H", "D1", 100, 7.5, 8.25)))
        val json = Json.parseToJsonElement(file.toJson()).jsonObject
        assertEquals(listOf("version", "generatedAt", "date", "seed", "method", "entries"), json.keys.toList())
        val entry = json.getValue("entries").jsonArray.single().jsonObject
        assertEquals(listOf("bucket", "horizon", "n", "median", "mean"), entry.keys.toList())
    }
}
