package com.no_cap.core.grade

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Hand-worked cases. Common setup: postMinute = 1000, so entry may start in
 * [1001 * 60, 1061 * 60) = [60060, 63660). All numbers are made up.
 */
class GraderTest {
    private val postMinute = 1000L
    private val far = 700_000L // asOf late enough for every horizon

    private fun c(t: Long, o: Double = 1.0, h: Double = o, l: Double = o, close: Double = o) =
        Candle(t, o, h, l, close, 100.0)

    private fun set(minute: List<Candle>, hour: List<Candle> = emptyList(), last: Long? = far, asOf: Long = far) =
        CandleSet(minute, hour, last, asOf)

    private fun grade(s: CandleSet, liquidity: Double? = 1_000.0) = Grader.grade(s, liquidity, postMinute)

    /**
     * Entry at +1 minute: the first allowed start is 60060. Open 0.5 is the entry price.
     */
    @Test
    fun `entry at plus 1 minute uses that candle's open`() {
        val r = grade(set(listOf(c(60060, o = 0.5, close = 0.6), c(60120, o = 9.0))))
        assertEquals(GradeState.GRADED, r.state)
        assertEquals(0.5, r.entryPrice)
        assertEquals(60060L, r.entryAt)
    }

    /** Entry at +59 minutes: (1000 + 59) * 60 = 63540 < 63660, still inside the window. */
    @Test
    fun `entry at plus 59 minutes is accepted`() {
        val r = grade(set(listOf(c(63540, o = 0.25))))
        assertEquals(GradeState.GRADED, r.state)
        assertEquals(0.25, r.entryPrice)
    }

    /** Candles at 60000 (the post minute+0, too early) and 63660 (+61 min, too late): no entry. */
    @Test
    fun `no entry within 60 minutes is NO_TRADES`() {
        val r = grade(set(listOf(c(60000), c(63660)), hour = listOf(c(57600))))
        assertEquals(GradeState.NO_TRADES, r.state)
        assertEquals(setOf(GradeState.NO_TRADES), r.horizons.values.map { it.state }.toSet())
        assertNull(r.peakValue)
    }

    @Test
    fun `no candles at all is UNKNOWN`() {
        assertEquals(GradeState.UNKNOWN, grade(set(emptyList())).state)
    }

    // Scenario: entry open 0.5 at t = 60060.
    private val minute = listOf(
        c(60060, o = 0.5, h = 0.9, close = 0.6),
        c(63540, o = 0.6, h = 1.2, close = 1.0),
        c(63600, o = 1.0, h = 3.0, close = 2.0),   // closes 63660 = target of H1
        c(63660, o = 2.0, h = 4.0, close = 9.0),   // closes 63720, after the target
    )
    private val hour = listOf(
        c(57600, o = 0.5, h = 100.0, close = 0.7), // starts before the first full hour after entry
        c(61200, o = 0.7, h = 2.0, close = 0.8),
        c(140400, o = 0.8, h = 5.0, close = 1.5),  // closes 144000 <= D1 target 146460
        c(144000, o = 1.5, h = 4.0, close = 3.0),  // closes 147600, after the D1 target
        c(661200, o = 0.2, h = 1.0, close = 0.25), // closes 664800 <= D7 target 664860
        c(664800, o = 0.25, h = 1.0, close = 7.0), // closes 668400, after the D7 target
        c(665000, o = 0.25, h = 99.0, close = 0.25), // starts after 7 days: not in the peak
    )

    /**
     * H1: target = 60060 + 3600 = 63660. Latest minute candle closing by then is 63600
     * (closes 63660), close 2.0. paper = 10 * 2.0 / 0.5 = 40. Last trade is recent: value 40.
     * D1: target 146460, latest hour closing by it is 140400, close 1.5: paper 30.
     * D7: target 664860, latest is 661200, close 0.25: paper 5.
     */
    @Test
    fun `each horizon picks the latest candle closing by its target`() {
        val r = grade(set(minute, hour))
        assertEquals(40.0, r.horizons.getValue(Horizon.H1).paper!!, 1e-9)
        assertEquals(30.0, r.horizons.getValue(Horizon.D1).paper!!, 1e-9)
        assertEquals(5.0, r.horizons.getValue(Horizon.D7).paper!!, 1e-9)
        assertEquals(30.0, r.horizons.getValue(Horizon.D1).value!!, 1e-9)
        assertEquals(false, r.horizons.getValue(Horizon.D1).dead)
    }

    /**
     * Peak: minute candles from entry on have highs 0.9, 1.2, 3.0, 4.0. Hours from the first
     * full hour after entry (ceil(60060 / 3600) * 3600 = 61200) up to entry + 7 d = 664860:
     * 2.0, 5.0, 4.0, 1.0, 1.0. (The 100.0 hour starts earlier and the 99.0 hour starts later.)
     * Highest is 5.0 at 140400: peakValue = 10 * 5.0 / 0.5 = 100.
     */
    @Test
    fun `peak is the highest high in range`() {
        val r = grade(set(minute, hour))
        assertEquals(100.0, r.peakValue!!, 1e-9)
        assertEquals(140400L, r.peakAt)
    }

    /** asOf = 100000: H1 target 63660 is fine, D1 target 146460 and D7 are in the future. */
    @Test
    fun `horizons in the future are TOO_NEW`() {
        val r = grade(set(minute, hour, last = 100_000, asOf = 100_000))
        assertEquals(GradeState.GRADED, r.horizons.getValue(Horizon.H1).state)
        assertEquals(GradeState.TOO_NEW, r.horizons.getValue(Horizon.D1).state)
        assertEquals(GradeState.TOO_NEW, r.horizons.getValue(Horizon.D7).state)
        assertNull(r.horizons.getValue(Horizon.D1).value)
    }

    /** A target exactly equal to asOf is allowed. D1 target = 146460. */
    @Test
    fun `target equal to asOf is graded`() {
        val r = grade(set(minute, hour, last = 146_460, asOf = 146_460))
        assertEquals(GradeState.GRADED, r.horizons.getValue(Horizon.D1).state)
    }

    /**
     * Last trade at 61000. D1 target 146460, minus 6 h (21600) = 124860 > 61000: dead.
     * With liquidity 100: q = 50, paper = 30, value = 30 * 50 / (50 + 30) = 18.75.
     * H1: 63660 - 21600 = 42060 < 61000, so H1 is not dead.
     */
    @Test
    fun `dead coin sells into half its liquidity`() {
        val r = grade(set(minute, hour, last = 61_000), liquidity = 100.0)
        val d1 = r.horizons.getValue(Horizon.D1)
        assertEquals(true, d1.dead)
        assertEquals(30.0, d1.paper!!, 1e-9)
        assertEquals(18.75, d1.value!!, 1e-9)
        assertEquals(false, r.horizons.getValue(Horizon.H1).dead)
        assertEquals(40.0, r.horizons.getValue(Horizon.H1).value!!, 1e-9)
    }

    /** Known zero liquidity: q = 0, so a dead coin is worth 0. */
    @Test
    fun `dead coin with zero liquidity is worth nothing`() {
        val d1 = grade(set(minute, hour, last = 61_000), liquidity = 0.0).horizons.getValue(Horizon.D1)
        assertEquals(true, d1.dead)
        assertEquals(0.0, d1.value!!, 1e-9)
        assertEquals(30.0, d1.paper!!, 1e-9)
    }

    /** Unknown liquidity (a coin still on pump.fun's bonding curve): no haircut, value = paper = 30. Still marked dead. */
    @Test
    fun `dead coin with unknown liquidity keeps its last-trade value`() {
        val d1 = grade(set(minute, hour, last = 61_000), liquidity = null).horizons.getValue(Horizon.D1)
        assertEquals(true, d1.dead)
        assertEquals(30.0, d1.value!!, 1e-9)
        assertEquals(30.0, d1.paper!!, 1e-9)
    }

    /** A coin that is not dead keeps its paper value whatever the liquidity. */
    @Test
    fun `live coin ignores liquidity`() {
        val d1 = grade(set(minute, hour), liquidity = 0.0).horizons.getValue(Horizon.D1)
        assertEquals(30.0, d1.value!!, 1e-9)
    }

    /**
     * lastTradeAt null: use the latest candle's start, 144000 here (hours). D1 target - 6 h =
     * 124860 <= 144000, so not dead. Remove the late hours and the latest is 61200 < 124860: dead.
     */
    @Test
    fun `null lastTradeAt falls back to the latest candle`() {
        val live = grade(set(minute, hour.take(4), last = null, asOf = 146_460))
        assertEquals(false, live.horizons.getValue(Horizon.D1).dead)
        val stale = grade(set(minute, hour.take(2), last = null, asOf = 146_460), liquidity = 100.0)
        val d1 = stale.horizons.getValue(Horizon.D1)
        assertEquals(true, d1.dead)
        // latest hour closing by target is 61200 (close 0.8): paper = 16, q = 50, value = 16 * 50 / 66.
        assertEquals(16.0 * 50 / 66, d1.value!!, 1e-9)
    }

    /** No hour candle closes by the D1 target: use the entry candle's close (2.0): paper = 10 * 2 / 1 = 20. */
    @Test
    fun `falls back to the entry candle's close`() {
        val r = grade(set(listOf(c(60060, o = 1.0, close = 2.0)), hour = emptyList()))
        assertEquals(20.0, r.horizons.getValue(Horizon.D1).paper!!, 1e-9)
    }

    /** The only hour candle closing by the target closes before the entry (hour 54000 closes 57600 < 60060). */
    @Test
    fun `a candle that closed before the entry is not used`() {
        val r = grade(set(listOf(c(60060, o = 1.0, close = 2.0)), hour = listOf(c(54000, close = 50.0))))
        assertEquals(20.0, r.horizons.getValue(Horizon.D1).paper!!, 1e-9)
    }
}
