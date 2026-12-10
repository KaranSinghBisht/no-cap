package com.no_cap.alerts

import com.no_cap.core.extract.Base58
import com.no_cap.data.api.ApiError
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class OwnGroupsAlertEdgesTest {
    private val pick = AlertPick(11, "Signal calls")

    @Test fun atMostThreeAlertsAndTheLastNamesTheRest() = runBlocking {
        val box = OwnAlertBox()
        box.source(pick).newCalls()
        val start = box.now
        ALERT_MINTS.forEachIndexed { index, mint ->
            box.posts.items += box.post(pick.id, mint, start.plusSeconds(10L + index), index + 1L)
        }
        box.now = start.plusSeconds(40)
        val found = box.source(pick).newCalls()
        assertEquals(3, found.size)
        assertEquals(ALERT_MINTS[14], found[0].mint)
        assertEquals(0, found[0].more)
        assertEquals(12, found[2].more)
        val notices = AlertDecider(fixedCalls(found), box.store) { box.now }.plan()
        assertEquals("No record yet. Open to see it graded.", notices[0].text)
        assertTrue(notices.last().text.endsWith("Plus 12 more new calls."))
    }

    @Test fun aPostAReadMissedIsStillNewNextTime() = runBlocking {
        val box = OwnAlertBox()
        val src = box.source(pick)
        src.newCalls()
        val armedAt = box.now
        box.now = armedAt.plusSeconds(900)
        assertTrue(src.newCalls().isEmpty())
        assertEquals(armedAt.epochSecond, box.store.watermark(pick.id))
        // Posted before that empty read, but Telegram only shows it now.
        box.posts.items += box.post(pick.id, ALERT_MINTS[0], armedAt.plusSeconds(300), 1)
        box.now = armedAt.plusSeconds(1800)
        assertEquals(ALERT_MINTS[0], src.newCalls().single().mint)
        assertEquals(armedAt.plusSeconds(300).epochSecond, box.store.watermark(pick.id))
    }

    @Test fun oneGroupFailingDoesNotStopTheOther() = runBlocking {
        val box = OwnAlertBox()
        val alpha = AlertPick(1, "Alpha")
        val beta = AlertPick(2, "Beta")
        val src = box.source(alpha, beta)
        assertTrue(src.newCalls().isEmpty())
        val marked = box.now.epochSecond
        box.posts.fail = alpha.id
        box.now = box.now.plusSeconds(60)
        box.posts.items += box.post(beta.id, ALERT_MINTS[0], box.now, 1)
        val found = src.newCalls()
        assertEquals(beta.id, found.single().groupId)
        assertEquals(marked, box.store.watermark(alpha.id))
        assertEquals(box.now.epochSecond, box.store.watermark(beta.id))
        assertEquals(null, src.retry)
    }

    @Test fun anOfflineGroupIsSkippedAndAsksForARetry() = runBlocking {
        val box = OwnAlertBox()
        val alpha = AlertPick(1, "Alpha")
        val beta = AlertPick(2, "Beta")
        val src = box.source(alpha, beta)
        src.newCalls()
        val marked = box.now.epochSecond
        box.failAddress = ALERT_MINTS[0]
        box.now = box.now.plusSeconds(40)
        box.posts.items += box.post(alpha.id, ALERT_MINTS[0], box.now, 1)
        box.posts.items += box.post(beta.id, ALERT_MINTS[1], box.now, 1)
        val found = src.newCalls()
        assertEquals(beta.id, found.single().groupId)
        assertTrue(src.retry is ApiError.Offline)
        assertEquals(marked, box.store.watermark(alpha.id))
        assertEquals(box.now.epochSecond, box.store.watermark(beta.id))
    }

    @Test fun addressesResolveInBatchesOfThirty() = runBlocking {
        val box = OwnAlertBox()
        box.source(pick).newCalls()
        val addresses = (1..31).map(::numberedMint)
        assertTrue(addresses.all(Base58::isSolanaAddress))
        box.now = box.now.plusSeconds(10)
        box.posts.items += box.listPost(pick.id, addresses, box.now, 1)
        assertTrue(box.source(pick).newCalls().isEmpty())
        assertEquals(listOf(1, 30), box.batches.sorted())
    }
}

private fun fixedCalls(calls: List<LiveCall>) = object : AlertSource {
    override suspend fun newCalls(): List<LiveCall> = calls
}

private fun numberedMint(n: Int): String {
    val bytes = ByteArray(32)
    bytes[0] = 1
    var left = n
    for (index in 31 downTo 1) {
        bytes[index] = (left and 0xFF).toByte()
        left = left ushr 8
    }
    return base58(bytes)
}

private fun base58(bytes: ByteArray): String {
    val alphabet = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
    var value = BigInteger(1, bytes)
    val out = StringBuilder()
    val base = BigInteger.valueOf(58)
    while (value > BigInteger.ZERO) {
        val parts = value.divideAndRemainder(base)
        out.append(alphabet[parts[1].toInt()])
        value = parts[0]
    }
    return out.reverse().toString()
}
