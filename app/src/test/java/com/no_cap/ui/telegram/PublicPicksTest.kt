package com.no_cap.ui.telegram

import com.no_cap.telegram.GroupInfo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class PublicPicksTest {
    @Test fun aPublicPickSurvivesARestartByResolvingTheName() = runBlocking {
        val stored = formatPicks(listOf(SavedPick(1, null), SavedPick(9, "signals")))
        assertEquals("1,9@signals", stored)
        val parsed = parsePicks(stored)
        assertEquals(listOf(SavedPick(1, null), SavedPick(9, "signals")), parsed)
        val listed = listOf(GroupInfo(1, "Joined", false, 10, lastPostAt = Instant.parse("2026-12-09T00:00:00Z")))
        val channel = GroupInfo(
            42, "Signals", true, 1000,
            lastPostAt = Instant.parse("2026-12-01T00:00:00Z"),
            username = "signals",
        )
        val plan = planOwnPicks(listed, parsed) { Result.success(channel) }
        assertEquals(listOf(SavedPick(1, null), SavedPick(42, "signals")), plan.picks)
        assertEquals(listOf(1L, 42L), plan.chosen.map { it.id })
        assertEquals(setOf(1L), plan.joinedIds)
        assertNull(plan.dropped)
        assertEquals("1,42@signals", formatPicks(plan.picks))
    }

    @Test fun aDeadUsernameIsDropped() = runBlocking {
        val stored = listOf(SavedPick(9, "deadchan"), SavedPick(3, "liveone"))
        val live = GroupInfo(3, "Live", true, 5, username = "liveone")
        val plan = planOwnPicks(emptyList(), stored) { name ->
            if (name == "liveone") Result.success(live)
            else Result.failure(IllegalArgumentException("No public channel with that name."))
        }
        assertEquals(listOf(SavedPick(3, "liveone")), plan.picks)
        assertEquals(listOf(3L), plan.chosen.map { it.id })
        assertEquals("Dropped @deadchan: that name no longer resolves.", plan.dropped)
    }

    @Test fun aJoinedChatIsKeptWhenItsNameFails() = runBlocking {
        val still = GroupInfo(9, "Still here", true, 2, username = "oldname")
        val plan = planOwnPicks(listOf(still), listOf(SavedPick(9, "oldname"))) {
            Result.failure(IllegalArgumentException("No public channel with that name."))
        }
        assertEquals(listOf(SavedPick(9, "oldname")), plan.picks)
        assertEquals(listOf(9L), plan.chosen.map { it.id })
        assertNull(plan.dropped)
    }
}
