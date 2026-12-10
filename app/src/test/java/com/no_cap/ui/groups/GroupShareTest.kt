package com.no_cap.ui.groups

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class GroupShareTest {
    private fun at(day: String) = Instant.parse("${day}T12:00:00Z")

    @Test fun `a period inside one year names the year once`() {
        assertEquals("Sep 11 to Dec 10, 2026", sharePeriod(listOf(at("2026-12-10"), at("2026-09-11"), at("2026-10-01")), ZoneOffset.UTC))
    }

    @Test fun `a period across new year names both years`() {
        assertEquals("Dec 28, 2026 to Jan 3, 2027", sharePeriod(listOf(at("2026-12-28"), at("2027-01-03")), ZoneOffset.UTC))
    }

    @Test fun `one day is one date, and no calls is empty`() {
        assertEquals("Dec 10, 2026", sharePeriod(listOf(at("2026-12-10"), at("2026-12-10")), ZoneOffset.UTC))
        assertEquals("", sharePeriod(emptyList(), ZoneOffset.UTC))
    }
}
