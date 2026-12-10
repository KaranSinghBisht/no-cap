package com.no_cap.ui.receipt

import com.no_cap.data.store.NoCapStore
import com.no_cap.data.store.StoredReceipt
import com.no_cap.ui.wallet.ReceiptSigner
import com.no_cap.ui.wallet.SignInOutcome
import com.no_cap.ui.wallet.WalletFault
import java.time.Instant

sealed interface ReceiptUi {
    data object Idle : ReceiptUi
    data class Working(val line: String) : ReceiptUi
    data class Done(val receipt: StoredReceipt, val stillConfirming: Boolean) : ReceiptUi
    data class Stale(val previous: StoredReceipt) : ReceiptUi
    data class Failed(val message: String) : ReceiptUi
}

/**
 * Loads a saved stamp, runs [ReceiptMachine], and writes a finished one.
 * A decline, including a declined sign-in, goes back to whatever [load] would show.
 */
class ReceiptFlow(
    private val store: NoCapStore,
    private val machine: ReceiptMachine,
    private val now: () -> Instant = { Instant.now() },
) {
    suspend fun load(draft: ReceiptDraft): ReceiptUi {
        val saved = store.receipt(draft.kind, draft.groupId) ?: return ReceiptUi.Idle
        return if (saved.sameNumbers(draft.calls, draft.inUsd, draft.outUsd)) {
            ReceiptUi.Done(saved, stillConfirming = false)
        } else {
            ReceiptUi.Stale(saved)
        }
    }

    suspend fun signAndStamp(
        draft: ReceiptDraft,
        token: () -> String?,
        signIn: suspend () -> SignInOutcome,
        signer: ReceiptSigner,
        acceptSave: () -> Boolean,
        onUi: (ReceiptUi) -> Unit,
    ) {
        val session = token() ?: signInFirst(draft, signIn, onUi) ?: return
        var saved = false
        val step = machine.run(
            token = session,
            request = draft.toRequest(),
            signer = signer,
            onStep = { next -> report(next, onUi) },
            onFinished = { finished ->
                if (finished is ReceiptStep.Done) {
                    save(draft, finished, acceptSave, onUi)
                    saved = true
                }
            },
        )
        if (!saved) persist(draft, step, acceptSave, onUi)
    }

    private suspend fun signInFirst(
        draft: ReceiptDraft,
        signIn: suspend () -> SignInOutcome,
        onUi: (ReceiptUi) -> Unit,
    ): String? {
        onUi(ReceiptUi.Working(ReceiptCopy.WAITING))
        return when (val outcome = signIn()) {
            is SignInOutcome.Ok -> outcome.session.token
            is SignInOutcome.Failed -> {
                if (outcome.message == WalletFault.Declined().message) onUi(load(draft))
                else onUi(ReceiptUi.Failed(outcome.message))
                null
            }
        }
    }

    private fun report(step: ReceiptStep, onUi: (ReceiptUi) -> Unit) {
        if (step is ReceiptStep.Idle) onUi(ReceiptUi.Idle)
        val line = ReceiptCopy.workingLine(step)
        if (line.isNotEmpty()) onUi(ReceiptUi.Working(line))
    }

    private suspend fun persist(
        draft: ReceiptDraft,
        step: ReceiptStep,
        acceptSave: () -> Boolean,
        onUi: (ReceiptUi) -> Unit,
    ) {
        when (step) {
            is ReceiptStep.Done -> save(draft, step, acceptSave, onUi)
            is ReceiptStep.Failed -> onUi(ReceiptUi.Failed(step.message))
            ReceiptStep.Idle -> onUi(load(draft))
            else -> onUi(ReceiptUi.Failed(ReceiptCopy.NOTHING_SENT))
        }
    }

    private suspend fun save(
        draft: ReceiptDraft,
        step: ReceiptStep.Done,
        acceptSave: () -> Boolean,
        onUi: (ReceiptUi) -> Unit,
    ) {
        val stored = StoredReceipt(
            kind = draft.kind,
            groupId = draft.groupId,
            signature = step.signature,
            cluster = step.cluster,
            explorerUrl = step.explorerUrl,
            memo = step.memo,
            stampedAt = now(),
            calls = draft.calls,
            inUsd = draft.inUsd,
            outUsd = draft.outUsd,
        )
        val wrote = store.saveReceipt(stored, acceptSave)
        if (!wrote && !acceptSave()) onUi(load(draft)) else onUi(ReceiptUi.Done(stored, step.stillConfirming))
    }
}
