package com.no_cap.ui.telegram

import com.no_cap.telegram.GroupInfo
import com.no_cap.ui.groups.GroupRow
import com.no_cap.ui.groups.PUBLIC_UNJOINED
import com.no_cap.ui.groups.RowStatus
import com.no_cap.ui.groups.YOUR_GROUP
import com.no_cap.ui.groups.membershipTag
import com.no_cap.ui.groups.mergeOwnRows
import com.no_cap.ui.groups.ranked
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class GroupPickTest {
    private val groups = listOf(
        GroupInfo(1, "Alpha Calls", false, 1200),
        GroupInfo(2, "beta chat", true, 1),
        GroupInfo(3, "Night Alpha", false, null),
    )

    @Test fun searchMatchesTheTitleInAnyCase() {
        assertEquals(listOf(1L, 3L), filterByTitle(groups, "aLpHa").map { it.id })
        assertEquals(listOf(2L), filterByTitle(groups, "  BETA ").map { it.id })
        assertEquals(emptyList<Long>(), filterByTitle(groups, "missing").map { it.id })
        assertEquals(groups, filterByTitle(groups, "   "))
    }

    @Test fun fiveGroupsIsTheLimitAndOrderIsKept() {
        var picked = emptyList<Long>()
        repeat(5) { index ->
            val change = togglePick(picked, index.toLong())
            assertFalse(change.atLimit)
            picked = change.picked
        }
        assertEquals(listOf(0L, 1L, 2L, 3L, 4L), picked)
        val blocked = togglePick(picked, 9)
        assertTrue(blocked.atLimit)
        assertEquals(picked, blocked.picked)
        val removed = togglePick(picked, 2)
        assertEquals(listOf(0L, 1L, 3L, 4L), removed.picked)
        assertFalse(removed.atLimit)
        assertEquals(listOf(0L, 1L, 3L, 4L, 8L), togglePick(removed.picked, 8).picked)
    }

    @Test fun savedIdsAreOnlyIdsAndStopAtFive() {
        assertEquals(listOf(4L, 5L), parsePickedIds("4, no, 5, 4"))
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), parsePickedIds("1,2,3,4,5,6,7"))
        assertEquals(emptyList<Long>(), parsePickedIds(null))
        assertEquals(emptyList<Long>(), parsePickedIds("nope"))
        assertEquals("1,2,3,4,5", formatPickedIds(listOf(1, 2, 2, 3, 4, 5, 6)))
        assertEquals("", formatPickedIds(emptyList()))
    }

    @Test fun aRefreshKeepsTicksThatAreStillListed() {
        val picked = listOf(1L, 2L, 3L)
        val listed = listOf(groups[2], groups[0])
        assertEquals(listOf(1L, 3L), stillPicked(picked, listed))
        assertEquals(emptyList<Long>(), stillPicked(picked, emptyList()))
        assertEquals(picked, stillPicked(picked, groups))
    }

    @Test fun memberCountsStayOnTheRow() {
        assertEquals("1,200 members", memberCountLabel(1200))
        assertEquals("1 member", memberCountLabel(1))
        assertEquals("members unknown", memberCountLabel(null))
        assertEquals("1 member · channel", groupMeta(groups[1]))
        assertEquals("1,200 members", groupMeta(groups[0]))
    }

    @Test fun yourGroupsStayAboveTheSamplesAndKeepTheirGrade() {
        val sample = GroupRow(GroupInfo(-9001, "Early Birds (sample)", false, null), "r", RowStatus.Waiting)
        val other = GroupRow(GroupInfo(-9003, "Volume Watch (sample)", false, null), "r", RowStatus.Waiting)
        val grading = GroupRow(GroupInfo(9, "Old", false, 1), null, RowStatus.Grading(1, 4), yours = true)
        val ranked = listOf(other, grading, sample).ranked()
        assertEquals(listOf("Old", "Early Birds (sample)", "Volume Watch (sample)"), ranked.map { it.group.title })
        val merged = mergeOwnRows(listOf(sample, grading), listOf(GroupInfo(9, "New title", true, 20)))
        assertEquals(listOf("New title", "Early Birds (sample)"), merged.map { it.group.title })
        assertEquals(RowStatus.Grading(1, 4), merged[0].status)
        assertTrue(merged[0].yours)
        assertEquals(20, merged[0].group.memberCount)
    }

    @Test fun lastPostLabelsAtTheBorders() {
        val now = Instant.parse("2026-12-10T12:00:00Z")
        assertEquals("last post just now", lastPostLabel(now, now))
        assertEquals("last post just now", lastPostLabel(now.minus(Duration.ofMinutes(59)), now))
        assertEquals("last post 1 h ago", lastPostLabel(now.minus(Duration.ofHours(1)), now))
        assertEquals("last post 2 h ago", lastPostLabel(now.minus(Duration.ofHours(2)), now))
        assertEquals("last post 1 day ago", lastPostLabel(now.minus(Duration.ofDays(1)), now))
        assertEquals("last post 3 days ago", lastPostLabel(now.minus(Duration.ofDays(3)), now))
        val edge = now.minus(Duration.ofDays(90))
        assertEquals("last post 90 days ago", lastPostLabel(edge, now))
        assertFalse(nothingInWindow(edge, now))
        val past = edge.minusSeconds(1)
        assertEquals("over 90 days ago", lastPostLabel(past, now))
        assertTrue(nothingInWindow(past, now))
        assertEquals("over 90 days ago", lastPostLabel(null, now))
        assertTrue(nothingInWindow(null, now))
    }

    @Test fun tickedChatsComeFirstThenTheMostRecent() {
        val now = Instant.parse("2026-12-10T12:00:00Z")
        val old = GroupInfo(1, "Old", false, 1, lastPostAt = now.minus(Duration.ofDays(10)))
        val fresh = GroupInfo(2, "Fresh", false, 1, lastPostAt = now)
        val none = GroupInfo(3, "None", false, 1, lastPostAt = null)
        assertEquals(listOf(1L, 2L, 3L), pickerOrder(listOf(fresh, none, old), listOf(1L)).map { it.id })
        val extra = GroupInfo(9, "Signals", true, 4, lastPostAt = now.minus(Duration.ofHours(2)), username = "signals")
        val rows = pickerRows(listOf(fresh, old), listOf(old, extra), "", listOf(9L))
        assertEquals(listOf(9L, 2L, 1L), rows.map { it.id })
    }

    @Test fun anUnjoinedPublicChannelIsTaggedThatWay() {
        assertEquals(YOUR_GROUP, membershipTag(yours = true, joined = true))
        assertEquals(PUBLIC_UNJOINED, membershipTag(yours = true, joined = false))
        assertNull(membershipTag(yours = false, joined = false))
        val channel = GroupInfo(9, "Signals", true, 4, username = "signals")
        val merged = mergeOwnRows(emptyList(), listOf(channel), joinedIds = emptySet())
        assertFalse(merged[0].joined)
        assertEquals(PUBLIC_UNJOINED, membershipTag(merged[0].yours, merged[0].joined))
    }
}
