package com.no_cap.ui.call

import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.nextUp
import kotlin.math.sqrt

class ChartMathTest {
    private val post = 28_333_334L * ChartMath.MINUTE

    @Test fun logScaleStartsStrictlyAboveEight() {
        assertEquals(8.0, ChartMath.LOG_BORDER, 0.0)
        assertFalse(ChartMath.useLogScale(1.0, 8.0))
        assertFalse(ChartMath.useLogScale(2.0, 16.0))
        assertTrue(ChartMath.useLogScale(1.0, 8.0.nextUp()))
        assertTrue(ChartMath.useLogScale(1.0, 9.0))
        assertTrue(ChartMath.useLogScale(1.0, 20.0))
        assertFalse(ChartMath.useLogScale(0.0, 100.0))
        assertFalse(ChartMath.useLogScale(-1.0, 100.0))

        val later = post + 3 * ChartMath.HOUR
        val linear = chart(1.0 to post - ChartMath.HOUR, 8.0 to later)
        assertFalse(linear.logScale)
        assertEquals(3, linear.priceTicks.size)
        assertEquals(listOf("1", "4.5", "8"), linear.priceTicks.map { it.label })
        assertEquals(0.5, ChartMath.yFraction(4.5, 1.0, 8.0, false), 1e-9)

        val log = chart(1.0 to post - ChartMath.HOUR, 10.0 to later)
        assertTrue(log.logScale)
        assertEquals(3, log.priceTicks.size)
        val mid = sqrt(10.0)
        assertEquals(ChartMath.priceLabel(mid), log.priceTicks[1].label)
        assertEquals(0.5, ChartMath.yFraction(mid, 1.0, 10.0, true), 1e-9)
        assertEquals(listOf("1", "10", "100"), ChartMath.priceTicks(1.0, 100.0, true).map { ChartMath.priceLabel(it) })
    }

    @Test fun priceLabelsForTinyAndLargePrices() {
        assertEquals("0.0000123", ChartMath.priceLabel(0.0000123))
        assertEquals("1.24", ChartMath.priceLabel(1.24))
        assertEquals("312", ChartMath.priceLabel(312.0))
        assertEquals("1230000", ChartMath.priceLabel(1_234_567.0))
        assertEquals(
            listOf("0.00001", "0.00002", "0.00003"),
            ChartMath.priceTicks(0.00001, 0.00003, false).map { ChartMath.priceLabel(it) },
        )
        assertEquals(
            listOf("1000", "2000", "3000"),
            ChartMath.priceTicks(1000.0, 3000.0, false).map { ChartMath.priceLabel(it) },
        )
    }

    @Test fun flatLineStaysLevel() {
        val minutes = listOf(post, post + ChartMath.HOUR).map { candle(it, 4.0) }
        val hours = listOf(post - ChartMath.HOUR, post + 3 * ChartMath.HOUR).map { candle(it, 4.0) }
        val layout = ChartMath.buildChart(minutes, hours, post, post + ChartMath.WEEK, null, emptyList())
        assertFalse(layout.logScale)
        assertEquals(4, layout.points.size)
        assertTrue(layout.points.all { it.price == 4.0 && it.y == 0.5 })
        assertEquals(listOf(FractionTick(0.5, "4")), layout.priceTicks)
        assertEquals(0.5, ChartMath.yFraction(4.0, 4.0, 4.0, false), 0.0)
    }

    @Test fun twoCandlesStillDraw() {
        val minutes = listOf(candle(post + ChartMath.HOUR, 8.0), candle(post, 2.0))
        val layout = ChartMath.buildChart(minutes, emptyList(), post, post + ChartMath.WEEK, null, emptyList())
        assertEquals(2, layout.points.size)
        assertEquals(2.0, layout.points[0].price, 0.0)
        assertEquals(8.0, layout.points[1].price, 0.0)
        assertTrue(layout.points[0].x < layout.points[1].x)
        assertTrue(layout.gaps.isEmpty())
    }

    @Test fun missingHourIsJoinedNotZeroed() {
        val start = post + 2 * ChartMath.HOUR
        val hours = listOf(candle(start, 2.0), candle(start + ChartMath.HOUR, 0.0), candle(start + 2 * ChartMath.HOUR, 5.0))
        val layout = ChartMath.buildChart(emptyList(), hours, post, post + ChartMath.WEEK, null, emptyList())
        assertEquals(listOf(2.0, 5.0), layout.points.map { it.price })
        val gap = layout.gaps.single()
        assertEquals(start, gap.from)
        assertEquals(start + 2 * ChartMath.HOUR, gap.to)
        assertEquals(1, gap.missingHours)
    }

    @Test fun firstTwoHoursUseMinuteCloses() {
        val minutes = listOf(
            candle(post + ChartMath.MINUTE, 2.0),
            candle(post + 8 * ChartMath.MINUTE, 50.0),
            candle(post + 3 * ChartMath.HOUR, 9.0),
        )
        val hours = listOf(
            candle(post - ChartMath.HOUR, 1.5),
            candle(post, 2.0),
            candle(post + ChartMath.HOUR, 2.2),
            candle(post + 2 * ChartMath.HOUR, 3.0),
            candle(post + 4 * ChartMath.HOUR, 4.0),
        )
        val series = ChartMath.chartSeries(minutes, hours, post, post - ChartMath.HOUR, post + ChartMath.WEEK)
        assertEquals(listOf(1.5, 2.0, 50.0, 3.0, 4.0), series.map { it.price })
    }

    @Test fun legendUsesSignificantDigits() {
        assertEquals("Post · Entry $0.0000123 · Entry price", ChartMath.legend(0.0000123))
        assertEquals("Post · Entry $1.24 · Entry price", ChartMath.legend(1.24))
        assertEquals("Post · Entry $863 · Entry price", ChartMath.legend(863.0))
        assertEquals("Post", ChartMath.legend(null))
        assertEquals("Post", ChartMath.legend(0.0))
    }

    @Test fun entryOpenIsTheFirstMinuteAfterThePost() {
        val from = post + ChartMath.MINUTE
        val minutes = listOf(
            candle(post, 9.0),
            candle(from + 180, 1.5),
            candle(from, 0.0),
            candle(from + 90, 2.0),
            candle(from + 60 * ChartMath.MINUTE, 8.0),
        )
        assertEquals(2.0, ChartMath.entryOpen(minutes, post)!!, 0.0)
        assertNull(ChartMath.entryOpen(emptyList(), post))
        assertNull(ChartMath.entryOpen(listOf(candle(post, 3.0)), post))
    }

    @Test fun postMarkSitsOnThePostMinute() {
        val postedAt = post + 30
        assertEquals(post, ChartMath.minuteStart(postedAt))
        val now = post + ChartMath.WEEK
        val layout = ChartMath.buildChart(emptyList(), emptyList(), ChartMath.minuteStart(postedAt), now, null, emptyList())
        val mark = layout.marks.single { it.kind == MarkKind.POST }
        val window = ChartMath.timeWindow(post, now)
        assertEquals("post", mark.label)
        assertNull(mark.y)
        assertEquals(ChartMath.xFraction(post, window.start, window.end), mark.x, 0.0)
        assertTrue(mark.x > 0.0)
        assertTrue(mark.x < ChartMath.xFraction(postedAt, window.start, window.end))
    }

    @Test fun youngerThanSevenDaysStopsAtNow() {
        assertEquals(604_800L, ChartMath.WEEK)
        assertEquals(3_600L, ChartMath.HOUR)
        val now = post + 2 * ChartMath.DAY + 3 * ChartMath.HOUR
        val hours = listOf(candle(post - ChartMath.HOUR, 1.0), candle(post + ChartMath.DAY, 2.0), candle(post + 6 * ChartMath.DAY, 9.0))
        val layout = ChartMath.buildChart(emptyList(), hours, post, now, null, emptyList())
        val window = ChartMath.timeWindow(post, now)
        assertEquals(post - ChartMath.HOUR, window.start)
        assertEquals(now, window.end)
        assertEquals(listOf(1.0, 2.0), layout.points.map { it.price })
        assertEquals(listOf("post", "+1 day", "+2 days"), layout.timeTicks.map { it.label })
        assertEquals(post + ChartMath.WEEK, ChartMath.timeWindow(post, post + ChartMath.WEEK).end)
        assertEquals(post + ChartMath.WEEK - 1, ChartMath.timeWindow(post, post + ChartMath.WEEK - 1).end)
    }

    @Test fun timeTicksStepOneDayFromThePost() {
        val ticks = ChartMath.timeTicks(post, post + ChartMath.WEEK)
        assertEquals(
            listOf("post", "+1 day", "+2 days", "+3 days", "+4 days", "+5 days", "+6 days", "+7 days"),
            ticks.map { it.label },
        )
        assertEquals(post + 2 * ChartMath.DAY, ticks[2].t)
    }

    @Test fun peakMarkUsesTheHighAfterEntry() {
        val entry = post + ChartMath.MINUTE
        val peakAt = entry + 3 * ChartMath.HOUR
        val minutes = listOf(candle(entry, 1.0), candle(peakAt, 2.0, high = 5.0))
        val hours = listOf(candle(post - ChartMath.HOUR, 1.0, high = 100.0), candle(post, 1.2))
        val now = post + ChartMath.WEEK + 10
        val layout = ChartMath.buildChart(minutes, hours, post, now, 1.0, emptyList())
        val peak = layout.marks.single { it.kind == MarkKind.PEAK }
        val window = ChartMath.timeWindow(post, now)
        assertEquals("peak", peak.label)
        assertEquals(ChartMath.xFraction(peakAt, window.start, window.end), peak.x, 1e-9)
        assertEquals(3 * ChartMath.HOUR, layout.peakSecondsAfterEntry)
    }

    @Test fun onlyGradedHorizonsAreMarked() {
        val marks = ChartMath.gradedHorizons(
            HorizonGrade(GradeState.GRADED, paper = 13.8, value = 13.8),
            HorizonGrade(GradeState.TOO_NEW),
            HorizonGrade(GradeState.GRADED, paper = 4.0, value = 1.0, dead = true),
        )
        assertEquals(listOf("1h", "7d"), marks.map { it.label })
        assertEquals(13.8, marks[0].paper, 0.0)
        assertEquals(4.0, marks[1].paper, 0.0)
    }

    @Test fun horizonMarkSitsAtItsTime() {
        val entry = post + ChartMath.MINUTE
        val now = post + ChartMath.WEEK + ChartMath.DAY
        val layout = ChartMath.buildChart(
            listOf(candle(entry, 1.0)),
            listOf(candle(post, 2.0)),
            post,
            now,
            1.0,
            listOf(HorizonMark("1h", ChartMath.HOUR, 20.0)),
        )
        val mark = layout.marks.single { it.label == "1h" }
        val window = ChartMath.timeWindow(post, now)
        assertEquals(ChartMath.xFraction(entry + ChartMath.HOUR, window.start, window.end), mark.x, 1e-9)
    }

    private fun chart(vararg prices: Pair<Double, Long>) =
        ChartMath.buildChart(emptyList(), prices.map { candle(it.second, it.first) }, post, post + ChartMath.WEEK, null, emptyList())

    private fun candle(t: Long, open: Double, high: Double = open, low: Double = open, close: Double = open) =
        Candle(t, open, high, low, close, 1.0)
}
