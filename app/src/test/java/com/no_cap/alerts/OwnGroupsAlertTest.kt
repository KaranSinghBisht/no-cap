package com.no_cap.alerts

import com.no_cap.core.calls.ResolvedKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class OwnGroupsAlertTest {
    private val pick = AlertPick(11, "Signal calls")

    @Test fun theFirstRunSetsTheWatermarkAndAlertsNothing() = runBlocking {
        val box = OwnAlertBox()
        box.posts.items += box.post(pick.id, ALERT_MINTS[0], box.now.minusSeconds(5), 1)
        val found = box.source(pick).newCalls()
        assertTrue(found.isEmpty())
        assertTrue(box.posts.reads.isEmpty())
        assertEquals(box.now.epochSecond, box.store.watermark(pick.id))
    }

    @Test fun aNewCallAlertsOnceAndNotOnTheNextRun() = runBlocking {
        val box = OwnAlertBox()
        val src = box.source(pick)
        src.newCalls()
        box.now = box.now.plusSeconds(30)
        box.posts.items += box.post(pick.id, ALERT_MINTS[0], box.now, 1)
        val found = src.newCalls()
        assertEquals(ALERT_MINTS[0], found.single().mint)
        assertNull(found.single().rule)
        assertNull(found.single().volumeUsd)
        assertEquals(200, box.posts.lastLimit)
        val notice = AlertDecider(fixed(found), box.store) { box.now }.plan().single()
        box.store.rememberNotified(listOf(alertKey(pick.id, notice.mint)), box.now)
        box.now = box.now.plusSeconds(30)
        box.posts.items += box.post(pick.id, ALERT_MINTS[0], box.now, 2)
        assertTrue(src.newCalls().isEmpty())
    }

    @Test fun aLaterDifferentCoinStillAlerts() = runBlocking {
        val box = armed()
        box.posts.items += box.post(pick.id, ALERT_MINTS[0], box.now, 1)
        box.source(pick).newCalls()
        box.store.rememberNotified(listOf(alertKey(pick.id, ALERT_MINTS[0])), box.now)
        box.now = box.now.plusSeconds(10)
        box.posts.items += box.post(pick.id, ALERT_MINTS[1], box.now, 2)
        assertEquals(ALERT_MINTS[1], box.source(pick).newCalls().single().mint)
    }

    @Test fun aCoinAlreadyInTheStoredReportIsNotNew() = runBlocking {
        val box = OwnAlertBox()
        box.source(pick).newCalls()
        box.now = box.now.plusSeconds(15)
        val edge = box.now.minus(Duration.ofDays(30))
        box.store.saveReport(groupReport(pick.id, calls = listOf(storedCall(ALERT_MINTS[0], edge))), box.now)
        box.posts.items += box.post(pick.id, ALERT_MINTS[0], box.now, 1)
        box.posts.items += box.post(pick.id, ALERT_MINTS[1], box.now, 2)
        assertEquals(listOf(ALERT_MINTS[1]), box.source(pick).newCalls().map { it.mint })
    }

    @Test fun aCallOlderThanThirtyDaysCanAlertAgain() = runBlocking {
        val box = OwnAlertBox()
        box.source(pick).newCalls()
        box.now = box.now.plusSeconds(15)
        val older = box.now.minus(Duration.ofDays(30)).minusSeconds(1)
        box.store.saveReport(groupReport(pick.id, calls = listOf(storedCall(ALERT_MINTS[0], older))), box.now)
        box.posts.items += box.post(pick.id, ALERT_MINTS[0], box.now, 1)
        assertEquals(ALERT_MINTS[0], box.source(pick).newCalls().single().mint)
    }

    @Test fun botPostsAreIgnoredWithoutABotFeedReport() = runBlocking {
        assertEquals(listOf(ALERT_MINTS[1]), bots(saved = false, botFeed = false))
    }

    @Test fun botPostsAreIgnoredWhenTheReportSaysNotABotFeed() = runBlocking {
        assertEquals(listOf(ALERT_MINTS[1]), bots(saved = true, botFeed = false))
    }

    @Test fun botPostsCountWhenTheReportSaysBotFeed() = runBlocking {
        assertEquals(setOf(ALERT_MINTS[0], ALERT_MINTS[1]), bots(saved = true, botFeed = true).toSet())
    }

    @Test fun aListOfMoreThanThreeCoinsIsNotACall() = runBlocking {
        val box = armed()
        val start = box.now
        box.posts.items += box.listPost(pick.id, ALERT_MINTS.take(4), start.plusSeconds(30), 2)
        box.posts.items += box.post(pick.id, ALERT_MINTS[4], start.plusSeconds(20), 1)
        box.now = start.plusSeconds(40)
        assertEquals(ALERT_MINTS[4], box.source(pick).newCalls().single().mint)
    }

    @Test fun aPoolIsACallAndAQuoteIsNot() = runBlocking {
        val box = armed()
        box.kind = ResolvedKind.POOL
        box.posts.items += box.post(pick.id, ALERT_MINTS[0], box.now, 1)
        assertEquals(ALERT_MINTS[0], box.source(pick).newCalls().single().mint)
        val quote = OwnAlertBox()
        val again = quote.source(pick)
        again.newCalls()
        quote.kind = ResolvedKind.QUOTE
        quote.now = quote.now.plusSeconds(20)
        quote.posts.items += quote.post(pick.id, ALERT_MINTS[1], quote.now, 1)
        assertTrue(again.newCalls().isEmpty())
        assertEquals(quote.now.epochSecond, quote.store.watermark(pick.id))
    }

    private fun armed(): OwnAlertBox {
        val box = OwnAlertBox()
        runBlocking { box.source(pick).newCalls() }
        box.now = box.now.plusSeconds(30)
        return box
    }

    private fun bots(saved: Boolean, botFeed: Boolean): List<String> = runBlocking {
        val box = OwnAlertBox()
        if (saved) box.store.saveReport(groupReport(pick.id, botFeed = botFeed), box.now)
        box.source(pick).newCalls()
        box.now = box.now.plusSeconds(10)
        box.posts.items += box.post(pick.id, ALERT_MINTS[0], box.now, 1, fromBot = true)
        box.posts.items += box.post(pick.id, ALERT_MINTS[1], box.now, 2, fromBot = false)
        box.source(pick).newCalls().map { it.mint }
    }
}

private fun fixed(calls: List<LiveCall>) = object : AlertSource {
    override suspend fun newCalls(): List<LiveCall> = calls
}
