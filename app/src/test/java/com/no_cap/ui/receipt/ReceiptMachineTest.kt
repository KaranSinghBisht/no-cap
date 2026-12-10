package com.no_cap.ui.receipt

import com.no_cap.data.receipt.PreparedReceipt
import com.no_cap.data.receipt.ReceiptApi
import com.no_cap.data.receipt.ReceiptCallError
import com.no_cap.data.receipt.ReceiptChainStatus
import com.no_cap.data.receipt.ReceiptRequest
import com.no_cap.data.receipt.SubmittedReceipt
import com.no_cap.ui.wallet.ReceiptSigner
import com.no_cap.ui.wallet.WalletFault
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.coroutineContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptMachineTest {
    private val request = ReceiptRequest("group", "Alpha", 12, 1380, 1266, "1d", "cap", "ab".repeat(32))

    @Test fun happyPathConfirms() = runBlocking {
        val api = FakeReceiptApi()
        val steps = mutableListOf<ReceiptStep>()
        val result = machine(api).run("token", request, ReceiptSigner { it }) { steps += it }
        val done = result as ReceiptStep.Done
        assertEquals("sig", done.signature)
        assertEquals("devnet", done.cluster)
        assertEquals("https://explorer.example/sig", done.explorerUrl)
        assertEquals("memo", done.memo)
        assertEquals(false, done.stillConfirming)
        assertEquals(1, api.prepares)
        assertEquals(1, api.submits)
        assertEquals(1, api.statusCalls)
        assertEquals(
            listOf(
                ReceiptStep.Preparing,
                ReceiptStep.WaitingForWallet,
                ReceiptStep.Sending,
                ReceiptStep.Confirming,
            ),
            steps.dropLast(1),
        )
        assertTrue(steps.last() is ReceiptStep.Done)
    }

    @Test fun declinedReturnsToIdleAndSendsNothing() = runBlocking {
        val api = FakeReceiptApi()
        val result = machine(api).run("token", request, ReceiptSigner { throw WalletFault.Declined() }) {}
        assertEquals(ReceiptStep.Idle, result)
        assertEquals(0, api.submits)
        assertEquals(0, api.statusCalls)
    }

    @Test fun aClosedWalletSessionSendsNothing() = runBlocking {
        val api = FakeReceiptApi()
        val result = machine(api).run("token", request, ReceiptSigner { throw WalletFault.SessionClosed() }) {}
        assertEquals(ReceiptCopy.NOTHING_SENT, (result as ReceiptStep.Failed).message)
        assertEquals(0, api.submits)
    }

    @Test fun prepareErrors() {
        assertPrepare(ReceiptCallError.Coded("receipt_limit"), ReceiptCopy.LIMIT)
        assertPrepare(ReceiptCallError.Coded("receipts_paused"), ReceiptCopy.PAUSED)
        assertPrepare(ReceiptCallError.Coded("not_configured"), ReceiptCopy.PAUSED)
        assertPrepare(ReceiptCallError.Coded("bad_receipt"), ReceiptCopy.NOTHING_SENT)
        assertPrepare(ReceiptCallError.Coded("upstream"), ReceiptCopy.NOTHING_SENT)
        assertPrepare(ReceiptCallError.Offline(), ReceiptCopy.OFFLINE)
        assertPrepare(ReceiptCallError.Unauthorized(), ReceiptCopy.SIGN_IN_AGAIN)
    }

    @Test fun sessionExpiresBetweenPrepareAndSubmit() = runBlocking {
        val api = FakeReceiptApi().apply { submitError = ReceiptCallError.Unauthorized() }
        val result = machine(api).run("token", request, ReceiptSigner { it }) {}
        assertEquals(ReceiptCopy.SIGN_IN_AGAIN, (result as ReceiptStep.Failed).message)
        assertEquals(1, api.submits)
        assertEquals(0, api.statusCalls)
    }

    @Test fun submitUpstreamMayHaveBeenSent() = runBlocking {
        val api = FakeReceiptApi().apply { submitError = ReceiptCallError.Coded("upstream") }
        val result = machine(api).run("token", request, ReceiptSigner { it }) {}
        assertEquals(ReceiptCopy.MAYBE_SENT, (result as ReceiptStep.Failed).message)
    }

    @Test fun submitBadReceiptSentNothing() = runBlocking {
        val api = FakeReceiptApi().apply { submitError = ReceiptCallError.Coded("bad_receipt") }
        val result = machine(api).run("token", request, ReceiptSigner { it }) {}
        assertEquals(ReceiptCopy.NOTHING_SENT, (result as ReceiptStep.Failed).message)
    }

    @Test fun submitOfflineIsTheOfflineLine() = runBlocking {
        val api = FakeReceiptApi().apply { submitError = ReceiptCallError.Offline() }
        val result = machine(api).run("token", request, ReceiptSigner { it }) {}
        assertEquals(ReceiptCopy.OFFLINE, (result as ReceiptStep.Failed).message)
    }

    @Test fun aFailedChainStatusIsRejected() = runBlocking {
        val api = FakeReceiptApi().apply { chain = ReceiptChainStatus.FAILED }
        val result = machine(api).run("token", request, ReceiptSigner { it }) {}
        assertEquals(ReceiptCopy.REJECTED, (result as ReceiptStep.Failed).message)
        assertEquals(1, api.statusCalls)
    }

    @Test fun aStatusErrorAfterSubmitKeepsTheStamp() = runBlocking {
        val api = FakeReceiptApi().apply { statusError = ReceiptCallError.Offline() }
        val result = machine(api).run("token", request, ReceiptSigner { it }) {}
        val done = result as ReceiptStep.Done
        assertEquals("sig", done.signature)
        assertEquals(true, done.stillConfirming)
    }

    @Test fun leavingAfterTheWalletSignedStillFinishesAndReports() = runBlocking {
        val api = FakeReceiptApi()
        var finished: ReceiptStep? = null
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            machine(api).run(
                token = "token",
                request = request,
                signer = ReceiptSigner { signed ->
                    coroutineContext[Job]?.cancel()
                    signed
                },
                onFinished = { finished = it },
                onStep = {},
            )
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(1, api.submits)
        assertEquals("sig", (finished as ReceiptStep.Done).signature)
    }

    @Test fun pendingGivesUpAfterFortySeconds() = runBlocking {
        val api = FakeReceiptApi().apply { chain = ReceiptChainStatus.PENDING }
        var slept = 0
        val result = ReceiptMachine(api) { slept += 1 }.run("token", request, ReceiptSigner { it }) {}
        val done = result as ReceiptStep.Done
        assertEquals(true, done.stillConfirming)
        assertEquals("sig", done.signature)
        assertEquals((RECEIPT_CONFIRM_MS / RECEIPT_POLL_MS).toInt(), slept)
        assertEquals(slept + 1, api.statusCalls)
    }

    private fun assertPrepare(error: ReceiptCallError, message: String) = runBlocking {
        val api = FakeReceiptApi().apply { prepareError = error }
        val result = machine(api).run("token", request, ReceiptSigner { it }) {}
        assertEquals(message, (result as ReceiptStep.Failed).message)
        assertEquals(0, api.submits)
    }

    private fun machine(api: FakeReceiptApi) = ReceiptMachine(api) { }
}

internal class FakeReceiptApi : ReceiptApi {
    var prepareError: ReceiptCallError? = null
    var submitError: ReceiptCallError? = null
    var statusError: ReceiptCallError? = null
    var chain = ReceiptChainStatus.CONFIRMED
    var prepares = 0
    var submits = 0
    var statusCalls = 0

    override suspend fun prepare(token: String, request: ReceiptRequest): PreparedReceipt {
        prepares += 1
        prepareError?.let { throw it }
        return PreparedReceipt(byteArrayOf(1, 2, 3), "memo", "devnet", "ticket")
    }

    override suspend fun submit(token: String, transaction: ByteArray, ticket: String): SubmittedReceipt {
        submits += 1
        submitError?.let { throw it }
        return SubmittedReceipt("sig", "devnet", "https://explorer.example/sig")
    }

    override suspend fun status(signature: String): ReceiptChainStatus {
        statusCalls += 1
        statusError?.let { throw it }
        return chain
    }
}
