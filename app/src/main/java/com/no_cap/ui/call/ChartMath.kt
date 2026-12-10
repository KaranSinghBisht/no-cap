package com.no_cap.ui.call

import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.CandleSet
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.exp
import kotlin.math.ln

/** One plotted close. Hours with no candle are absent, not filled with zero. */
data class TimedPrice(val t: Long, val price: Double)

data class TimeWindow(val start: Long, val end: Long)

data class TimeTick(val t: Long, val label: String)

/** A hole between two hourly closes. [missingHours] is how many candles are absent in between. */
data class HourGap(val from: Long, val to: Long, val missingHours: Int)

data class HorizonMark(val label: String, val seconds: Long, val paper: Double)

enum class MarkKind { POST, ENTRY, HORIZON, PEAK }

data class FractionPoint(val x: Double, val y: Double, val price: Double)

/** [y] is null for the post line, which spans the chart. Fractions run from 0 to 1. */
data class FractionMark(val kind: MarkKind, val x: Double, val y: Double?, val label: String, val price: Double? = null)

/** [at] is a y fraction for a price tick and an x fraction for a time tick. */
data class FractionTick(val at: Double, val label: String)

data class ChartLayout(
    val logScale: Boolean,
    val points: List<FractionPoint>,
    val marks: List<FractionMark>,
    val priceTicks: List<FractionTick>,
    val timeTicks: List<FractionTick>,
    val gaps: List<HourGap>,
    val peakSecondsAfterEntry: Long?,
)

private data class RawMark(val kind: MarkKind, val t: Long, val price: Double?, val label: String)

/**
 * Chart geometry with no Compose types.
 * [postSec] is the start of the post minute, from [ChartMath.minuteStart].
 * The line uses minute closes for the first two hours after the post, then hourly closes.
 * Missing hours stay missing so the line joins the candles on either side.
 */
object ChartMath {
    const val MINUTE = 60L
    const val HOUR = 3_600L
    const val DAY = 86_400L
    const val WEEK = 7 * DAY
    const val LOG_BORDER = 8.0

    private const val ENTRY_WINDOW = 60 * MINUTE
    private const val STAKE = 10.0
    private val PRICE_CONTEXT = MathContext(3, RoundingMode.HALF_UP)

    fun minuteStart(epochSec: Long): Long = epochSec / MINUTE * MINUTE

    /** Logarithmic only above [LOG_BORDER]. A ratio of exactly 8 stays linear. */
    fun useLogScale(min: Double, max: Double): Boolean {
        if (min <= 0.0 || max <= 0.0 || !min.isFinite() || !max.isFinite()) return false
        val low = minOf(min, max)
        val high = maxOf(min, max)
        return high / low > LOG_BORDER
    }

    /** Three significant digits, plain decimals, no scientific notation. */
    fun priceLabel(price: Double): String {
        if (!price.isFinite() || price == 0.0) return "0"
        val sign = if (price < 0.0) "-" else ""
        val rounded = BigDecimal(kotlin.math.abs(price).toString()).round(PRICE_CONTEXT)
        return sign + rounded.stripTrailingZeros().toPlainString()
    }

    /** Bottom, middle, and top. A flat price is a single tick so the labels do not stack. */
    fun priceTicks(min: Double, max: Double, log: Boolean): List<Double> {
        if (!min.isFinite() || !max.isFinite()) return emptyList()
        val low = minOf(min, max)
        val high = maxOf(min, max)
        if (low == high || (log && low <= 0.0)) return listOf(high)
        if (log) return List(3) { step -> exp(ln(low) + (ln(high) - ln(low)) * step / 2.0) }
        return List(3) { step -> low + (high - low) * step / 2.0 }
    }

    /**
     * From one hour before the post to seven days and two hours after it (the server's candle window, so the
     * 7-day mark, which is 7 days after the entry, never sits on the edge), or to [nowSec] when that is sooner.
     */
    fun timeWindow(postSec: Long, nowSec: Long): TimeWindow {
        val start = postSec - HOUR
        val matureEnd = postSec + WEEK + 2 * HOUR
        val end = if (nowSec < matureEnd) maxOf(nowSec, postSec) else matureEnd
        return TimeWindow(start, end)
    }

    fun timeTicks(postSec: Long, endSec: Long): List<TimeTick> {
        val ticks = ArrayList<TimeTick>(8)
        for (day in 0..7) {
            val t = postSec + day * DAY
            if (t > endSec) break
            ticks += TimeTick(t, dayLabel(day))
        }
        return ticks
    }

    fun xFraction(t: Long, start: Long, end: Long): Double {
        if (end <= start) return 0.0
        return ((t - start).toDouble() / (end - start).toDouble()).coerceIn(0.0, 1.0)
    }

    fun yFraction(price: Double, min: Double, max: Double, log: Boolean): Double {
        if (min == max || !price.isFinite() || !min.isFinite() || !max.isFinite()) return 0.5
        if (log) {
            if (price <= 0.0 || min <= 0.0 || max <= 0.0) return 0.5
            return ((ln(price) - ln(min)) / (ln(max) - ln(min))).coerceIn(0.0, 1.0)
        }
        return ((price - min) / (max - min)).coerceIn(0.0, 1.0)
    }

    fun hourlyCloses(hours: List<Candle>, start: Long, end: Long): List<TimedPrice> {
        if (end < start) return emptyList()
        return hours
            .filter { it.t in start..end && it.close.usable() }
            .sortedBy { it.t }
            .groupBy { it.t }
            .map { (_, rows) -> TimedPrice(rows.last().t, rows.last().close) }
    }

    /**
     * Minute closes from [postSec] until two hours later, then hourly closes outside that span.
     * A pump in the first hours stays a spike instead of vanishing into one hourly close.
     */
    fun chartSeries(
        minute: List<Candle>,
        hour: List<Candle>,
        postSec: Long,
        start: Long,
        end: Long,
    ): List<TimedPrice> {
        if (end < start) return emptyList()
        val minuteEnd = postSec + 2 * HOUR
        val early = minuteCloses(minute, postSec, minuteEnd, start, end)
        val later = hourlyCloses(hour, start, end).filter { it.t < postSec || it.t >= minuteEnd }
        return (early + later).sortedBy { it.t }
    }

    /** "Post · Entry $0.0000123 · Entry price". The price uses [priceLabel]. */
    fun legend(entryPrice: Double?): String {
        val price = entryPrice?.takeIf { it > 0.0 && it.isFinite() } ?: return "Post"
        return "Post · Entry $${priceLabel(price)} · Entry price"
    }

    fun gaps(points: List<TimedPrice>): List<HourGap> {
        val sorted = points.sortedBy { it.t }
        if (sorted.size < 2) return emptyList()
        val found = ArrayList<HourGap>()
        for (i in 0 until sorted.lastIndex) {
            val step = sorted[i + 1].t - sorted[i].t
            if (step < 2 * HOUR) continue
            found += HourGap(sorted[i].t, sorted[i + 1].t, (step / HOUR - 1).toInt())
        }
        return found
    }

    /** Short labels for graded horizons only. The dot uses [HorizonGrade.paper], the market price. */
    fun gradedHorizons(h1: HorizonGrade, d1: HorizonGrade, d7: HorizonGrade): List<HorizonMark> = listOfNotNull(
        horizonMark("1h", Horizon.H1.seconds, h1),
        horizonMark("1d", Horizon.D1.seconds, d1),
        horizonMark("7d", Horizon.D7.seconds, d7),
    )

    fun buildChart(candles: CandleSet, postSec: Long, entryPrice: Double?, horizons: List<HorizonMark>): ChartLayout =
        buildChart(candles.minute, candles.hour, postSec, candles.asOf, entryPrice, horizons)

    fun buildChart(
        minute: List<Candle>,
        hour: List<Candle>,
        postSec: Long,
        nowSec: Long,
        entryPrice: Double?,
        horizons: List<HorizonMark>,
    ): ChartLayout {
        val window = timeWindow(postSec, nowSec)
        val closes = chartSeries(minute, hour, postSec, window.start, window.end)
        val entry = findEntry(minute, postSec)
        val entrySec = entry?.t ?: (postSec + MINUTE)
        val entryPx = entry?.open ?: entryPrice?.takeIf { it.usable() }
        val peak = findPeak(minute, hour, entrySec)?.takeIf { it.t <= maxOf(nowSec, postSec) }
        val marks = markList(postSec, entrySec, entryPx, horizons, peak, nowSec)
        val peakAfter = peak?.let { (it.t - entrySec).coerceAtLeast(0) }
        return place(window, postSec, closes, marks, peakAfter)
    }

    private fun minuteCloses(
        minute: List<Candle>,
        postSec: Long,
        minuteEnd: Long,
        start: Long,
        end: Long,
    ): List<TimedPrice> = minute
        .filter { it.t >= postSec && it.t < minuteEnd && it.t in start..end && it.close.usable() }
        .sortedBy { it.t }
        .groupBy { it.t }
        .map { (_, rows) -> TimedPrice(rows.last().t, rows.last().close) }

    private fun dayLabel(day: Int): String = when (day) {
        0 -> "post"
        1 -> "+1 day"
        else -> "+$day days"
    }

    private fun horizonMark(label: String, seconds: Long, grade: HorizonGrade): HorizonMark? {
        if (grade.state != GradeState.GRADED) return null
        val paper = grade.paper?.takeIf { it.usable() } ?: return null
        return HorizonMark(label, seconds, paper)
    }

    /** Open of the first minute candle at or after the minute following [postSec], within 60 minutes. */
    fun entryOpen(minute: List<Candle>, postSec: Long): Double? = findEntry(minute, postSec)?.open

    /** Same entry window as [com.no_cap.core.grade.Grader]: the first minute candle in the hour after the post. */
    private fun findEntry(minute: List<Candle>, postSec: Long): Candle? {
        val from = postSec + MINUTE
        return minute.filter { it.t >= from && it.t < from + ENTRY_WINDOW && it.open.usable() }.minByOrNull { it.t }
    }

    /** Same peak window as the grader: highs from the entry until seven days later. */
    private fun findPeak(minute: List<Candle>, hour: List<Candle>, entrySec: Long): Candle? {
        val end = entrySec + WEEK
        val firstFullHour = (entrySec + HOUR - 1) / HOUR * HOUR
        val minutes = minute.filter { it.t >= entrySec && it.t < end && it.high.usable() }
        val hours = hour.filter { it.t >= firstFullHour && it.t < end && it.high.usable() }
        return (minutes + hours).maxByOrNull { it.high }
    }

    private fun markList(
        postSec: Long,
        entrySec: Long,
        entryPx: Double?,
        horizons: List<HorizonMark>,
        peak: Candle?,
        nowSec: Long,
    ): List<RawMark> {
        val marks = ArrayList<RawMark>()
        marks += RawMark(MarkKind.POST, postSec, null, "post")
        if (entryPx != null && entryPx.usable()) marks += RawMark(MarkKind.ENTRY, entrySec, entryPx, "")
        addHorizons(marks, entrySec, entryPx, horizons, nowSec)
        if (peak != null && peak.high.usable()) marks += RawMark(MarkKind.PEAK, peak.t, peak.high, "peak")
        return marks
    }

    private fun addHorizons(
        marks: MutableList<RawMark>,
        entrySec: Long,
        entryPx: Double?,
        horizons: List<HorizonMark>,
        nowSec: Long,
    ) {
        if (entryPx == null || !entryPx.usable()) return
        for (horizon in horizons) {
            val at = entrySec + horizon.seconds
            if (at > nowSec) continue
            val price = entryPx * horizon.paper / STAKE
            if (price.usable()) marks += RawMark(MarkKind.HORIZON, at, price, horizon.label)
        }
    }

    private fun place(
        window: TimeWindow,
        postSec: Long,
        closes: List<TimedPrice>,
        marks: List<RawMark>,
        peakAfter: Long?,
    ): ChartLayout {
        val ticks = timeTicks(postSec, window.end).map { tick ->
            FractionTick(xFraction(tick.t, window.start, window.end), tick.label)
        }
        val prices = (closes.map { it.price } + marks.mapNotNull { it.price }).filter { it.usable() }
        val low = prices.minOrNull()
        val high = prices.maxOrNull()
        if (low == null || high == null) return emptyLayout(postSec, window, ticks)
        val log = useLogScale(low, high)
        return ChartLayout(
            logScale = log,
            points = closes.map { close ->
                FractionPoint(xFraction(close.t, window.start, window.end), yFraction(close.price, low, high, log), close.price)
            },
            marks = marks.map { mark -> placed(mark, window, low, high, log) },
            priceTicks = priceTickList(low, high, log),
            timeTicks = ticks,
            gaps = gaps(closes),
            peakSecondsAfterEntry = peakAfter,
        )
    }

    private fun emptyLayout(postSec: Long, window: TimeWindow, ticks: List<FractionTick>) = ChartLayout(
        logScale = false,
        points = emptyList(),
        marks = listOf(FractionMark(MarkKind.POST, xFraction(postSec, window.start, window.end), null, "post")),
        priceTicks = emptyList(),
        timeTicks = ticks,
        gaps = emptyList(),
        peakSecondsAfterEntry = null,
    )

    private fun placed(mark: RawMark, window: TimeWindow, low: Double, high: Double, log: Boolean) = FractionMark(
        mark.kind,
        xFraction(mark.t, window.start, window.end),
        mark.price?.let { yFraction(it, low, high, log) },
        mark.label,
        mark.price,
    )

    private fun priceTickList(low: Double, high: Double, log: Boolean): List<FractionTick> {
        if (low == high) return listOf(FractionTick(0.5, priceLabel(low)))
        return priceTicks(low, high, log).map { price -> FractionTick(yFraction(price, low, high, log), priceLabel(price)) }
    }
}

private fun Double.usable(): Boolean = this > 0.0 && isFinite()
