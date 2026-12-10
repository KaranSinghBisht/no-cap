package com.no_cap.core.receipt

import kotlin.test.Test
import kotlin.test.assertEquals

class ReceiptHashTest {
    @Test
    fun `known lines hash to a fixed digest`() {
        val lines = listOf(
            ReceiptLine("ZZZ", 10, 2.0),
            ReceiptLine("MMM", 11, 3.25),
            ReceiptLine("AAA", 10, 1.5),
        )
        assertEquals(
            "6d7d230cd3fab2de932c39cb9af97289897b5f879e91c4ec1d641aab77dc5285",
            ReceiptHash.of(lines),
        )
    }

    @Test
    fun `order does not change the digest`() {
        val forward = listOf(ReceiptLine("AAA", 10, 1.5), ReceiptLine("ZZZ", 10, 2.0), ReceiptLine("MMM", 11, 3.25))
        val backward = forward.asReversed()
        assertEquals(ReceiptHash.of(forward), ReceiptHash.of(backward))
        assertEquals(
            "6d7d230cd3fab2de932c39cb9af97289897b5f879e91c4ec1d641aab77dc5285",
            ReceiptHash.of(backward),
        )
    }

    @Test
    fun `an empty list hashes the empty string`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            ReceiptHash.of(emptyList()),
        )
    }

    @Test
    fun `values use two decimals`() {
        assertEquals("1.50", ReceiptHash.formatValue(1.5))
        assertEquals("3.26", ReceiptHash.formatValue(3.256))
        assertEquals("0.00", ReceiptHash.formatValue(Double.NaN))
    }
}
