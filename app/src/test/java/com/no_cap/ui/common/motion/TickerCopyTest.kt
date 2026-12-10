package com.no_cap.ui.common.motion

import com.no_cap.core.grade.Horizon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TickerCopyTest {
    @Test fun linesUseRealCallsNewestFirst() {
        val calls = listOf(
            TickerCall("SMOL", "mintmintmint", 1_000),
            TickerCall("BONK", "othermintmint", 1_180),
        )
        val lines = tickerLines("Early Birds (sample)", calls, nowSec = 1_180)
        assertEquals("Early Birds (sample) called \$BONK 0 min ago", lines[0])
        assertEquals("Early Birds (sample) called \$SMOL 3 min ago", lines[1])
    }

    @Test fun emptyHourIsNotAnInventedCall() {
        assertTrue(tickerLines("Early Birds", emptyList(), 1_000).isEmpty())
        assertEquals("No live calls in the last hour", NO_LIVE_CALLS)
    }

    @Test fun missingSymbolUsesTheShortMint() {
        val call = TickerCall("N/A", "AbcdEFGHwxyz", 60)
        val lines = tickerLines("Volume Watch", listOf(call), nowSec = 120)
        assertEquals("Volume Watch (sample) called Abcd…wxyz 1 min ago", lines.single())
    }

    @Test fun minutesNeverGoNegative() {
        assertEquals(0L, minutesAgo(100, 130))
        assertEquals(4L, minutesAgo(300, 60))
    }

    @Test fun figuresKeepWholeDollarsAndRealCounts() {
        assertEquals("EB", initials("Early Birds (sample)"))
        assertEquals("Early Birds" to true, splitSample("Early Birds (sample)"))
        assertEquals("$370", moneyWhole(370.4))
        assertEquals("−$12", moneyWhole(-12.2))
        assertEquals(-14, percentChange(370.0, 318.0))
        assertEquals("−14%", percentText(-14))
        assertEquals("37 calls · sold a day later", callsLine(37, Horizon.D1))
        val bars = bragBars(12, 7, 37, Horizon.D1)
        assertEquals("Doubled at some point", bars[0].label)
        assertEquals("12/37", bars[0].value)
        assertEquals("Still up a day later", bars[1].label)
        assertEquals("7/37", bars[1].value)
        val compared = typicalBars(7.0, 8.25)
        assertEquals(70, compared[0].count)
        assertEquals(83, compared[1].count)
        assertEquals("$7.00", compared[0].value)
        assertEquals("$8.25", compared[1].value)
        assertEquals(1, typicalBars(7.0, null).size)
    }
}
