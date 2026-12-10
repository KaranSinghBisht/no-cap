package com.no_cap.ui.receipt

import com.no_cap.data.receipt.PreparedReceipt
import com.no_cap.data.receipt.ReceiptApi
import com.no_cap.data.receipt.ReceiptChainStatus
import com.no_cap.data.receipt.ReceiptRequest
import com.no_cap.data.receipt.SubmittedReceipt
import com.no_cap.ui.wallet.ReceiptSigner
import com.no_cap.ui.wallet.WalletFault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal const val RECEIPT_POLL_MS = 2_000L
internal const val RECEIPT_CONFIRM_MS = 40_000L

sealed interface ReceiptStep {
    data object Idle : ReceiptStep
    data object Preparing : ReceiptStep
    data object WaitingForWallet : ReceiptStep
    data object Sending : ReceiptStep
    data object Confirming : ReceiptStep
    data class Done(
        val signature: String,
        val cluster: String,
        val explorerUrl: String,
        val memo: String,
        val stillConfirming: Boolean,
    ) : ReceiptStep
    data class Failed(val message: String) : ReceiptStep
}

/**
 * Prepare, ask the wallet to sign, submit, then poll until the chain confirms or 40 seconds pass.
 * Once the wallet has signed, the rest runs to the end and can't be cancelled, so a sent stamp is never lost.
 * A decline returns [ReceiptStep.Idle]. Anything else returns [ReceiptStep.Failed] or [ReceiptStep.Done].
 */
class ReceiptMachine(
    private val api: ReceiptApi,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    suspend fun run(
        token: String,
        request: ReceiptRequest,
        signer: ReceiptSigner,
        onFinished: suspend (ReceiptStep) -> Unit = {},
        onStep: (ReceiptStep) -> Unit,
    ): ReceiptStep {
        onStep(ReceiptStep.Preparing)
        val prepared = when (val attempt = catching(onStep, ReceiptStage.PREPARE) { api.prepare(token, request) }) {
            is Halt -> return attempt.step
            is Ready -> attempt.value
        }
        val signed = when (val attempt = sign(prepared, signer, onStep)) {
            is Halt -> return attempt.step
            is Ready -> attempt.value
        }
        // From here the memo may be on chain. Finish and hand it to [onFinished] even if the screen has gone.
        return withContext(NonCancellable) {
            val step = send(token, prepared, signed, onStep)
            onFinished(step)
            step
        }
    }

    private suspend fun sign(
        prepared: PreparedReceipt,
        signer: ReceiptSigner,
        onStep: (ReceiptStep) -> Unit,
    ): Attempt<ByteArray> {
        onStep(ReceiptStep.WaitingForWallet)
        return try {
            Ready(signer.sign(prepared.transaction))
        } catch (e: CancellationException) {
            throw e
        } catch (e: WalletFault.Declined) {
            onStep(ReceiptStep.Idle)
            Halt(ReceiptStep.Idle)
        } catch (e: Exception) {
            Halt(fail(onStep, ReceiptCopy.message(e, ReceiptStage.PREPARE)))
        }
    }

    private suspend fun send(
        token: String,
        prepared: PreparedReceipt,
        signed: ByteArray,
        onStep: (ReceiptStep) -> Unit,
    ): ReceiptStep {
        onStep(ReceiptStep.Sending)
        val submitted = when (val attempt = catching(onStep, ReceiptStage.SUBMIT) { api.submit(token, signed, prepared.ticket) }) {
            is Halt -> return attempt.step
            is Ready -> attempt.value
        }
        return confirm(submitted, prepared.memo, onStep)
    }

    private suspend fun confirm(submitted: SubmittedReceipt, memo: String, onStep: (ReceiptStep) -> Unit): ReceiptStep {
        onStep(ReceiptStep.Confirming)
        var waited = 0L
        while (true) {
            val status = try {
                api.status(submitted.signature)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // It was sent. A status check that fails is not a failed stamp: keep the signature and keep asking.
                ReceiptChainStatus.PENDING
            }
            when (status) {
                ReceiptChainStatus.CONFIRMED -> return done(onStep, submitted, memo, still = false)
                ReceiptChainStatus.FAILED -> return fail(onStep, ReceiptCopy.REJECTED)
                ReceiptChainStatus.PENDING -> {
                    if (waited >= RECEIPT_CONFIRM_MS) return done(onStep, submitted, memo, still = true)
                    sleep(RECEIPT_POLL_MS)
                    waited += RECEIPT_POLL_MS
                }
            }
        }
    }

    private suspend fun <T> catching(
        onStep: (ReceiptStep) -> Unit,
        stage: ReceiptStage,
        block: suspend () -> T,
    ): Attempt<T> = try {
        Ready(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Halt(fail(onStep, ReceiptCopy.message(e, stage)))
    }

    private fun fail(onStep: (ReceiptStep) -> Unit, message: String): ReceiptStep {
        val step = ReceiptStep.Failed(message)
        onStep(step)
        return step
    }

    private fun done(
        onStep: (ReceiptStep) -> Unit,
        submitted: SubmittedReceipt,
        memo: String,
        still: Boolean,
    ): ReceiptStep {
        val step = ReceiptStep.Done(submitted.signature, submitted.cluster, submitted.explorerUrl, memo, still)
        onStep(step)
        return step
    }
}

private sealed interface Attempt<out T>
private data class Ready<T>(val value: T) : Attempt<T>
private data class Halt(val step: ReceiptStep) : Attempt<Nothing>
