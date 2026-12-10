package com.no_cap.data.store

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ReceiptStoreTest {
    private val at = Instant.parse("2026-12-10T12:00:00Z")

    @Test fun savesReadsAndReplacesByKindAndGroup() = runBlocking {
        val store = NoCapStore.memory()
        val first = receipt("group", 7, "sig-a", 1380, 1266)
        val picks = receipt("picks", 0, "sig-p", 20, 17)
        assertTrue(store.saveReceipt(first) { true })
        assertTrue(store.saveReceipt(picks) { true })
        assertEquals(first, store.receipt("group", 7))
        assertEquals(picks, store.receipt("picks", 0))
        assertNull(store.receipt("group", 8))

        val next = receipt("group", 7, "sig-b", 1400, 900)
        assertTrue(store.saveReceipt(next) { true })
        assertEquals("sig-b", store.receipt("group", 7)?.signature)
        assertEquals(1400L, store.receipt("group", 7)?.inUsd)
        assertEquals(picks, store.receipt("picks", 0))
    }

    @Test fun aRejectedSaveLeavesThePreviousReceipt() = runBlocking {
        val store = NoCapStore.memory()
        val first = receipt("group", 7, "sig-a", 1380, 1266)
        assertTrue(store.saveReceipt(first) { true })
        assertFalse(store.saveReceipt(receipt("group", 7, "sig-b", 1, 1)) { false })
        assertEquals("sig-a", store.receipt("group", 7)?.signature)
    }

    @Test fun clearRemovesEveryReceipt() = runBlocking {
        val store = NoCapStore.memory()
        store.saveReceipt(receipt("group", 7, "sig-a", 1380, 1266)) { true }
        store.saveReceipt(receipt("picks", 0, "sig-p", 20, 17)) { true }
        store.clearReceipts()
        assertNull(store.receipt("group", 7))
        assertNull(store.receipt("picks", 0))
    }

    @Test fun aRejectedSaveCannotUndoAClear() = runBlocking {
        val store = NoCapStore.memory()
        var keep = true
        store.saveReceipt(receipt("group", 7, "sig-a", 1380, 1266)) { keep }
        keep = false
        store.clearReceipts()
        assertFalse(store.saveReceipt(receipt("group", 7, "sig-b", 1, 1)) { keep })
        assertNull(store.receipt("group", 7))
    }

    @Test fun sameNumbersComparesTheThreeFigures() {
        val saved = receipt("group", 7, "sig-a", 1380, 1266)
        assertTrue(saved.sameNumbers(12, 1380, 1266))
        assertFalse(saved.sameNumbers(12, 1380, 1267))
    }

    private fun receipt(kind: String, groupId: Long, signature: String, inUsd: Long, outUsd: Long) = StoredReceipt(
        kind = kind,
        groupId = groupId,
        signature = signature,
        cluster = "devnet",
        explorerUrl = "https://explorer.example/$signature",
        memo = "memo",
        stampedAt = at,
        calls = 12,
        inUsd = inUsd,
        outUsd = outUsd,
    )
}
