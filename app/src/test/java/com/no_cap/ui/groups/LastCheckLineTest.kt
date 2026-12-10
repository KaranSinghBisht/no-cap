package com.no_cap.ui.groups

import com.no_cap.data.store.AlertCheck
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class LastCheckLineTest {
    private val at = Instant.parse("2026-12-10T19:42:00Z").epochSecond
    private fun line(check: AlertCheck) = lastCheckLine(check, ZoneOffset.UTC)

    @Test fun `a clean check names the groups and the calls`() {
        assertEquals("Last check 7:42 PM: read 4 of 4 groups, 2 new calls", line(AlertCheck(at, 4, 4, 0, 2)))
        assertEquals("Last check 7:42 PM: read 1 of 1 group, 1 new call", line(AlertCheck(at, 1, 1, 0, 1)))
        assertEquals("Last check 7:42 PM: read 3 of 3 groups, no new calls", line(AlertCheck(at, 3, 3, 0, 0)))
    }

    @Test fun `a first check says it has started watching`() {
        assertEquals("Last check 7:42 PM: read 0 of 4 groups, now watching 4, no new calls", line(AlertCheck(at, 4, 0, 4, 0)))
    }

    @Test fun `trouble is said after the counts`() {
        assertEquals(
            "Last check 7:42 PM: read 3 of 4 groups, 1 new call. Couldn't read one group: FLOOD_WAIT_30",
            line(AlertCheck(at, 4, 3, 0, 1, "Couldn't read one group: FLOOD_WAIT_30")),
        )
    }

    @Test fun `a skipped check gives only its reason`() {
        assertEquals("Last check 7:42 PM: Telegram wasn't ready.", line(AlertCheck(at, note = "Telegram wasn't ready.")))
        assertEquals("Last check 7:42 PM", line(AlertCheck(at)))
    }
}
