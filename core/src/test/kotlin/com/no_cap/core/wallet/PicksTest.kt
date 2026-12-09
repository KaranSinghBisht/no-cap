package com.no_cap.core.wallet

import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every trade is written for this test; mints are short made-up labels. */
class PicksTest {
    private val t0 = Instant.parse("2026-11-01T12:00:00Z")
    private var seq = 0L

    private fun buy(mint: String, at: Instant) = WalletTrade("tx${++seq}", at, Side.BUY, mint, 1.0, 10.0)
    private fun sell(mint: String, at: Instant) = WalletTrade("tx${++seq}", at, Side.SELL, mint, 1.0, 10.0)

    @Test
    fun `a repeat within 30 days is not a pick, after 31 days it is`() {
        val trades = listOf(
            buy("M0", t0),
            buy("M0", t0.plus(Duration.ofDays(10))),
            buy("M0", t0.plus(Duration.ofDays(41))),
        )
        val picks = Picks.fromTrades(trades)
        assertEquals(listOf(t0, t0.plus(Duration.ofDays(41))), picks.map { it.at })
    }

    @Test
    fun `sells are ignored`() {
        val trades = listOf(
            sell("M0", t0),
            buy("M0", t0.plus(Duration.ofHours(1))),
            sell("M0", t0.plus(Duration.ofHours(2))),
        )
        assertEquals(listOf(t0.plus(Duration.ofHours(1))), Picks.fromTrades(trades).map { it.at })
    }

    @Test
    fun `exactly 30 days is still a repeat`() {
        assertEquals(1, Picks.fromTrades(listOf(buy("M0", t0), buy("M0", t0.plus(Duration.ofDays(30))))).size)
    }

    @Test
    fun `follow-ups extend the window`() {
        val trades = listOf(
            buy("M0", t0),
            buy("M0", t0.plus(Duration.ofDays(25))),
            buy("M0", t0.plus(Duration.ofDays(50))),
        )
        assertEquals(1, Picks.fromTrades(trades).size)
    }

    @Test
    fun `trades are processed in time order whatever the input order`() {
        val late = buy("M0", t0.plus(Duration.ofDays(40)))
        val early = buy("M0", t0)
        val picks = Picks.fromTrades(listOf(late, early))
        assertEquals(listOf(t0, t0.plus(Duration.ofDays(40))), picks.map { it.at })
    }

    @Test
    fun `150 or fewer picks are kept whole`() {
        val trades = (0 until 150).map { i -> buy("M$i", t0.plusSeconds(i * 3_600L)) }
        assertEquals(150, Picks.fromTrades(trades).size)
    }

    /** 400 picks capped to 150: index i * 399 / 149, so gaps are 2 or 3 apart, first and last kept. */
    @Test
    fun `more than 150 picks are spread evenly over time`() {
        val trades = (0 until 400).map { i -> buy("M$i", t0.plusSeconds(i * 3_600L)) }
        val picks = Picks.fromTrades(trades)
        assertEquals(150, picks.size)
        assertEquals("M0", picks.first().mint)
        assertEquals("M399", picks.last().mint)
        val idx = picks.map { it.mint.drop(1).toInt() }
        assertTrue(idx.zipWithNext { x, y -> y - x }.all { it in 2..3 })
        assertEquals(picks, Picks.fromTrades(trades), "deterministic")
    }
}
