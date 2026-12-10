package com.no_cap.ui.telegram

import com.no_cap.telegram.GroupInfo
import com.no_cap.ui.groups.GroupRow
import com.no_cap.ui.groups.RowStatus
import com.no_cap.ui.groups.mergeOwnRows
import com.no_cap.ui.groups.ranked
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
