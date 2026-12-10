package com.no_cap.ui.receipt

import com.no_cap.data.store.NoCapStore
import com.no_cap.ui.wallet.ReceiptSigner
import com.no_cap.ui.wallet.SignInOutcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ReceiptFlowTest {
    private val at = Instant.parse("2026-12-10T12:00:00Z")
    private val draft = ReceiptDraft("group", 7, "Alpha", 12, 1380, 1266, "1d", "cap", "ab".repeat(32))

    @Test fun aConfirmedStampIsSavedAndShownAgain() = runBlocking {
        val store = NoCapStore.memory()
        val flow = flow(store)
        var ui: ReceiptUi = ReceiptUi.Idle
        flow.signAndStamp(draft, { "token" }, { error("signed in") }, ReceiptSigner { it }, { true }) { ui = it }
        val done = ui as ReceiptUi.Done
        assertEquals("sig", done.receipt.signature)
        assertEquals("memo", done.receipt.memo)
        assertEquals(at, done.receipt.stampedAt)
        assertEquals(done.receipt, store.receipt("group", 7))
        assertTrue(flow.load(draft) is ReceiptUi.Done)
    }

    @Test fun changedNumbersAreStale() = runBlocking {
        val store = NoCapStore.memory()
        val flow = flow(store)
        flow.signAndStamp(draft, { "token" }, { error("signed in") }, ReceiptSigner { it }, { true }) {}
        val changed = draft.copy(outUsd = 900)
        val stale = flow.load(changed) as ReceiptUi.Stale
        assertEquals(1266, stale.previous.outUsd)
        assertEquals(1380, stale.previous.inUsd)
    }

    @Test fun aDeclinedSignInRestoresTheSavedStamp() = runBlocking {
        val store = NoCapStore.memory()
        val flow = flow(store)
        flow.signAndStamp(draft, { "token" }, { error("signed in") }, ReceiptSigner { it }, { true }) {}
        var ui: ReceiptUi = ReceiptUi.Idle
        flow.signAndStamp(
            draft.copy(outUsd = 900),
            { null },
            { SignInOutcome.Failed("Declined in the wallet.") },
            ReceiptSigner { it },
            { true },
        ) { ui = it }
        assertTrue(ui is ReceiptUi.Stale)
        assertEquals("sig", store.receipt("group", 7)?.signature)
    }

    @Test fun aRejectedSaveDoesNotReplaceTheOldReceipt() = runBlocking {
        val store = NoCapStore.memory()
        val flow = flow(store)
        flow.signAndStamp(draft, { "token" }, { error("signed in") }, ReceiptSigner { it }, { true }) {}
        var ui: ReceiptUi = ReceiptUi.Idle
        flow.signAndStamp(draft.copy(outUsd = 1, calls = 1, inUsd = 1), { "token" }, { error("signed in") }, ReceiptSigner { it }, { false }) {
            ui = it
        }
        assertTrue(ui is ReceiptUi.Stale)
        assertEquals("sig", store.receipt("group", 7)?.signature)
        assertNull(store.receipt("group", 8))
    }

    private fun flow(store: NoCapStore) = ReceiptFlow(store, ReceiptMachine(FakeReceiptApi()) { }, now = { at })
}
