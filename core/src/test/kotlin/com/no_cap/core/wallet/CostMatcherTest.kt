package com.no_cap.core.wallet

import com.no_cap.core.calls.Call
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Every trade and call is written for this test; mints are short made-up labels. */
class CostMatcherTest {
    private val t0 = Instant.parse("2026-11-01T12:00:00Z")
    private var seq = 0L

    private fun buy(mint: String, at: Instant, tokens: Double, usd: Double) =
        WalletTrade("tx${++seq}", at, Side.BUY, mint, tokens, usd)

    private fun sell(mint: String, at: Instant, tokens: Double, usd: Double) =
        WalletTrade("tx${++seq}", at, Side.SELL, mint, tokens, usd)

    private fun call(group: Long, mint: String, at: Instant) = Call(group, 1L, mint, at, edited = false)

    /** Values holdings at a flat price per token; a mint with no price is unknown. */
    private fun prices(vararg pairs: Pair<String, Double?>): (String, Double) -> Double? {
        val map = mapOf(*pairs)
        return { mint, tokens -> map[mint]?.let { it * tokens } }
    }

    private fun min(m: Long) = Duration.ofMinutes(m)

    // --- credit window ---

    @Test
    fun `a call exactly 60 minutes before counts, 60 minutes and 1 second does not`() {
        val at = t0.plus(min(60))
        val r = CostMatcher.match(listOf(buy("M0", at, 100.0, 100.0)), listOf(call(1, "M0", t0)), prices("M0" to 1.0))
        assertEquals(1, r.positions.size)
        assertEquals(1L, r.positions[0].groupId)

        val later = t0.plus(min(60)).plusSeconds(1)
        val r2 = CostMatcher.match(listOf(buy("M0", later, 100.0, 100.0)), listOf(call(1, "M0", t0)), prices("M0" to 1.0))
        assertEquals(0, r2.positions.size)
    }

    @Test
    fun `a buy just before the call is not credited`() {
        val r = CostMatcher.match(
            listOf(buy("M0", t0, 100.0, 100.0)),
            listOf(call(1, "M0", t0.plusSeconds(1))),
            prices("M0" to 1.0),
        )
        assertEquals(0, r.positions.size)
    }

    @Test
    fun `the latest qualifying group wins and marks shared credit`() {
        val buyAt = t0.plus(min(60))
        val calls = listOf(
            call(1, "M0", buyAt.minus(min(50))),
            call(2, "M0", buyAt.minus(min(10))),
        )
        val r = CostMatcher.match(listOf(buy("M0", buyAt, 100.0, 100.0)), calls, prices("M0" to 1.0))
        assertEquals(1, r.positions.size)
        assertEquals(2L, r.positions[0].groupId)
        assertTrue(r.positions[0].sharedCredit)
    }

    @Test
    fun `a tie goes to the lower group id`() {
        val buyAt = t0.plus(min(60))
        val tieAt = buyAt.minus(min(10))
        val r = CostMatcher.match(
            listOf(buy("M0", buyAt, 100.0, 100.0)),
            listOf(call(5, "M0", tieAt), call(3, "M0", tieAt)),
            prices("M0" to 1.0),
        )
        assertEquals(3L, r.positions[0].groupId)
        assertTrue(r.positions[0].sharedCredit)
    }

    @Test
    fun `one group calling twice is not shared credit`() {
        val buyAt = t0.plus(min(60))
        val r = CostMatcher.match(
            listOf(buy("M0", buyAt, 100.0, 100.0)),
            listOf(call(1, "M0", buyAt.minus(min(30))), call(1, "M0", buyAt.minus(min(10)))),
            prices("M0" to 1.0),
        )
        assertEquals(1L, r.positions[0].groupId)
        assertFalse(r.positions[0].sharedCredit)
    }

    // --- positions ---

    @Test
    fun `later buys add to the open position and partial sells keep it open`() {
        // 100 + 50 tokens bought for $160, 60 sold for $72, 90 left at $1 = $90.
        val trades = listOf(
            buy("M0", t0.plus(min(10)), 100.0, 100.0),
            buy("M0", t0.plus(min(20)), 50.0, 60.0),
            sell("M0", t0.plus(min(30)), 60.0, 72.0),
        )
        val r = CostMatcher.match(trades, listOf(call(1, "M0", t0)), prices("M0" to 1.0))
        assertEquals(1, r.positions.size)
        val p = r.positions[0]
        assertEquals(160.0, p.bought, 1e-9)
        assertEquals(72.0, p.sold, 1e-9)
        assertEquals(90.0, p.left, 1e-9) // (150 - 60) tokens
        assertEquals(2.0, p.result, 1e-9) // 72 + 90 - 160
    }

    @Test
    fun `a position closes when the balance is 1 percent or less`() {
        // 100 bought, 99 sold: 1 token (1%) left, so it closes.
        val trades = listOf(
            buy("M0", t0.plus(min(10)), 100.0, 100.0),
            sell("M0", t0.plus(min(20)), 99.0, 99.0),
        )
        val r = CostMatcher.match(trades, listOf(call(1, "M0", t0)), prices("M0" to 2.0))
        assertEquals(1, r.positions.size)
        assertEquals(2.0, r.positions[0].left, 1e-9) // 1 token at $2
        assertEquals(1.0, r.positions[0].result, 1e-9) // 99 + 2 - 100
    }

    @Test
    fun `a position reopens after it closes`() {
        val trades = listOf(
            buy("M0", t0.plus(min(10)), 100.0, 100.0),
            sell("M0", t0.plus(min(20)), 100.0, 100.0),
            buy("M0", t0.plus(min(30)), 100.0, 100.0),
            sell("M0", t0.plus(min(40)), 50.0, 50.0),
        )
        val r = CostMatcher.match(trades, listOf(call(1, "M0", t0)), prices("M0" to 1.0))
        assertEquals(2, r.positions.size)
        assertEquals(listOf(1L, 1L), r.positions.map { it.groupId })
        assertEquals(0.0, r.positions[0].left, 1e-9) // fully sold
        assertEquals(50.0, r.positions[1].left, 1e-9) // reopened, 50 left
    }

    // --- skips ---

    @Test
    fun `a mint whose first trade is a sell is already held and skipped`() {
        val trades = listOf(
            sell("M0", t0.plus(min(10)), 100.0, 100.0),
            buy("M0", t0.plus(min(20)), 100.0, 100.0),
        )
        val r = CostMatcher.match(trades, listOf(call(1, "M0", t0)), prices("M0" to 1.0))
        assertEquals(0, r.positions.size)
        assertEquals(1, r.skips.alreadyHeld)
        assertEquals(0, r.skips.transferred)
    }

    @Test
    fun `selling more than bought by over 1 percent is a transfer`() {
        val trades = listOf(
            buy("M0", t0.plus(min(10)), 100.0, 100.0),
            sell("M0", t0.plus(min(20)), 120.0, 120.0), // 120 > 101 tokens bought
        )
        val r = CostMatcher.match(trades, listOf(call(1, "M0", t0)), prices("M0" to 1.0))
        assertEquals(0, r.positions.size)
        assertEquals(1, r.skips.transferred)
        assertEquals(0, r.skips.alreadyHeld)
    }

    @Test
    fun `an unknown price marks left unknown and zero`() {
        val trades = listOf(
            buy("M0", t0.plus(min(10)), 100.0, 100.0),
            sell("M0", t0.plus(min(20)), 99.0, 99.0),
        )
        val r = CostMatcher.match(trades, listOf(call(1, "M0", t0)), prices())
        assertEquals(1, r.positions.size)
        assertTrue(r.positions[0].leftUnknown)
        assertEquals(0.0, r.positions[0].left)
        assertEquals(-1.0, r.positions[0].result, 1e-9) // 99 + 0 - 100
    }

    @Test
    fun `tokens bought before the call and still held make the mint already held`() {
        // 50 bought before the call (not credited), 100 after it, then everything sold: we can't split it, so skip.
        val trades = listOf(
            buy("M0", t0.minus(min(5)), 50.0, 50.0),
            buy("M0", t0.plus(min(10)), 100.0, 100.0),
            sell("M0", t0.plus(min(30)), 150.0, 120.0),
        )
        val r = CostMatcher.match(trades, listOf(call(1, "M0", t0)), prices("M0" to 1.0))
        assertEquals(0, r.positions.size)
        assertEquals(1, r.skips.alreadyHeld)
        assertEquals(0, r.skips.transferred)
    }

    @Test
    fun `tokens bought before the call but sold first don't block a later position`() {
        // 50 bought and sold before the call; the credited buy of 100 then opens a clean position.
        val trades = listOf(
            buy("M0", t0.minus(min(50)), 50.0, 50.0),
            sell("M0", t0.minus(min(40)), 50.0, 40.0),
            buy("M0", t0.plus(min(10)), 100.0, 100.0),
            sell("M0", t0.plus(min(30)), 100.0, 80.0),
        )
        val r = CostMatcher.match(trades, listOf(call(1, "M0", t0)), prices("M0" to 1.0))
        assertEquals(1, r.positions.size)
        assertEquals(-20.0, r.positions[0].result, 1e-9) // 80 - 100
        assertEquals(0, r.skips.alreadyHeld)
    }

    @Test
    fun `what is left is valued for the amount held, so a liquidity limit can apply`() {
        // 100 bought, 40 sold for 30: 60 left. Valued by a function that caps any holding at $5.
        val trades = listOf(buy("M0", t0.plus(min(10)), 100.0, 100.0), sell("M0", t0.plus(min(20)), 40.0, 30.0))
        val r = CostMatcher.match(trades, listOf(call(1, "M0", t0))) { _, tokens -> minOf(tokens * 1.0, 5.0) }
        assertEquals(5.0, r.positions[0].left, 1e-9)
        assertEquals(-65.0, r.positions[0].result, 1e-9) // 30 + 5 - 100
    }

    // --- report ---

    @Test
    fun `groups and totals are summed`() {
        // M0 to group 1 (bought 100, sold 100 at $90 -> result -10), M1 to group 2 (bought 100, sold 50 -> +10).
        val trades = listOf(
            buy("M0", t0.plus(min(10)), 100.0, 100.0),
            buy("M1", t0.plus(min(10)), 100.0, 100.0),
            sell("M0", t0.plus(min(20)), 100.0, 90.0),
            sell("M1", t0.plus(min(20)), 50.0, 60.0),
        )
        val r = CostMatcher.match(trades, listOf(call(1, "M0", t0), call(2, "M1", t0)), prices("M0" to 1.0, "M1" to 1.0))
        assertEquals(listOf(1L, 2L), r.groups.map { it.groupId })

        val g1 = r.groups[0]
        assertEquals(1, g1.positions)
        assertEquals(100.0, g1.bought, 1e-9)
        assertEquals(90.0, g1.sold, 1e-9)
        assertEquals(0.0, g1.left, 1e-9)
        assertEquals(-10.0, g1.result, 1e-9)

        val g2 = r.groups[1]
        assertEquals(1, g2.positions)
        assertEquals(100.0, g2.bought, 1e-9)
        assertEquals(60.0, g2.sold, 1e-9)
        assertEquals(50.0, g2.left, 1e-9)
        assertEquals(10.0, g2.result, 1e-9)

        assertEquals(2, r.totals.positions)
        assertEquals(200.0, r.totals.bought, 1e-9)
        assertEquals(150.0, r.totals.sold, 1e-9)
        assertEquals(50.0, r.totals.left, 1e-9)
        assertEquals(0.0, r.totals.result, 1e-9)
    }

    @Test
    fun `shared credit is counted per group`() {
        val buyAt = t0.plus(min(60))
        val r = CostMatcher.match(
            listOf(buy("M0", buyAt, 100.0, 100.0)),
            listOf(call(1, "M0", buyAt.minus(min(50))), call(2, "M0", buyAt.minus(min(10)))),
            prices("M0" to 1.0),
        )
        assertEquals(2L, r.groups[0].groupId)
        assertEquals(1, r.groups[0].sharedCredit)
        assertEquals(1, r.totals.sharedCredit)
    }
}
