package com.no_cap.ui.groups

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

class GroupsStyleTest {
    @Test fun updatedLineIsWholeMinutes() {
        val at = Instant.parse("2026-06-01T00:00:00Z")
        assertEquals("updated 0 min ago", GroupsStyle.updatedAgo(at, at))
        assertEquals("updated 5 min ago", GroupsStyle.updatedAgo(at, at.plus(Duration.ofMinutes(5)).plusSeconds(30)))
        assertEquals("updated 0 min ago", GroupsStyle.updatedAgo(at, at.minusSeconds(10)))
    }
}
