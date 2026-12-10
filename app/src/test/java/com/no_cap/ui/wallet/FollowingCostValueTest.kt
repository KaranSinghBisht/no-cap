package com.no_cap.ui.wallet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FollowingCostValueTest {
    @Test fun nullPriceMeansUnknown() {
        assertNull(FollowingCostValue.holdingUsd(100.0, null, 10_000.0))
    }

    @Test fun unknownLiquidityKeepsPaper() {
        assertEquals(50.0, FollowingCostValue.holdingUsd(10.0, 5.0, null)!!, 1e-9)
    }

    @Test fun knownLiquidityAppliesHaircut() {
        // paper $100, q = $50 -> 100 * 50 / 150
        val value = FollowingCostValue.holdingUsd(10.0, 10.0, 100.0)!!
        assertEquals(100.0 * 50.0 / 150.0, value, 1e-9)
    }

    @Test fun zeroLiquidityPoolValuesAtZero() {
        assertEquals(0.0, FollowingCostValue.holdingUsd(10.0, 5.0, 0.0)!!, 1e-9)
    }
}