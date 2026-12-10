package com.no_cap.ui.wallet

import org.junit.Assert.assertEquals
import org.junit.Test

class SkrFormatTest {
    @Test fun thousandsAndNoDecimals() {
        assertEquals("1,234 SKR", formatSkr(1234))
        assertEquals("1,000,000 SKR", formatSkr(1_000_000))
        assertEquals("0 SKR", formatSkr(0))
        assertEquals("0 SKR", formatSkr(-5))
    }
}
