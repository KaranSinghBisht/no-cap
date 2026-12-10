package com.no_cap.ui.wallet

import com.no_cap.data.api.ApiError
import com.no_cap.data.auth.AuthApi
import com.no_cap.data.auth.AuthSession
import com.no_cap.data.auth.AuthStart
import com.no_cap.data.auth.MemorySessionPrefs
import com.no_cap.data.auth.SampleWallet
import com.no_cap.data.auth.SessionStore
import com.no_cap.data.auth.WalletTrades
import com.no_cap.data.auth.toAuthBase64
import kotlinx.coroutines.runBlocking
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ADDR = "Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU"
private val EXPIRES = Instant.parse("2027-01-01T00:00:00Z").epochSecond

class SignInFlowTest {
    private val order = ArrayList<String>()
    private val sessions = SessionStore(MemorySessionPrefs())
    private val api = FakeAuth(order)

    @Test fun startRunsBeforeTheWalletAndSavesTheSession() = runBlocking {
        val signed = "sign me".encodeToByteArray()
        val signature = byteArrayOf(9, 8, 7)
        val wallet = wallet(SignedProof(ADDR, signed, signature))
        val outcome = SignInFlow(api, sessions, wallet).run()
        assertEquals(listOf("start", "wallet", "verify"), order)
        assertTrue(outcome is SignInOutcome.Ok)
        assertEquals("tok", sessions.current()!!.token)
        assertEquals(ADDR, sessions.current()!!.address)
        assertEquals(EXPIRES, sessions.current()!!.expiresAt.epochSecond)
        assertEquals(1, wallet.signs)
        assertEquals("n", wallet.seenNonce)
        assertEquals(ADDR, api.verifiedAddress)
        assertEquals(signed.toAuthBase64(), api.signedMessage)
        assertEquals(signature.toAuthBase64(), api.signature)
    }

    @Test fun declinedStopsBeforeVerify() = runBlocking {
        val wallet = wallet(signError = WalletFault.Declined())
        val outcome = SignInFlow(api, sessions, wallet).run()
        assertEquals("Declined in the wallet.", (outcome as SignInOutcome.Failed).message)
        assertNull(sessions.current())
        assertEquals(listOf("start", "wallet"), order)
        assertEquals(1, wallet.signs)
    }

    @Test fun sessionClosedIsNotRetried() = runBlocking {
        val wallet = wallet(signError = WalletFault.SessionClosed())
        val outcome = SignInFlow(api, sessions, wallet).run()
        assertEquals("Try again.", (outcome as SignInOutcome.Failed).message)
        assertEquals(1, wallet.signs)
        assertEquals(listOf("start", "wallet"), order)
        assertNull(sessions.current())
    }

    @Test fun verify401DoesNotSave() = runBlocking {
        api.verifyError = ApiError.Unauthorized("bad_signature")
        val wallet = wallet(SignedProof(ADDR, byteArrayOf(1), byteArrayOf(2)))
        val outcome = SignInFlow(api, sessions, wallet).run()
        assertEquals("Signature rejected.", (outcome as SignInOutcome.Failed).message)
        assertNull(sessions.current())
        assertEquals(listOf("start", "wallet", "verify"), order)
    }

    @Test fun expiredAndOfflineUsePlainMessages() = runBlocking {
        api.verifyError = ApiError.Unauthorized("expired")
        val wallet = wallet(SignedProof(ADDR, byteArrayOf(1), byteArrayOf(2)))
        assertEquals("Expired.", (SignInFlow(api, sessions, wallet).run() as SignInOutcome.Failed).message)

        api.verifyError = null
        api.startError = ApiError.Offline()
        val again = wallet(SignedProof(ADDR, byteArrayOf(1), byteArrayOf(2)))
        assertEquals("Server unreachable.", (SignInFlow(api, sessions, again).run() as SignInOutcome.Failed).message)
        assertEquals(0, again.signs)
    }

    @Test fun payloadLeavesTheAddressForTheWallet() {
        val start = AuthStart(
            domain = "nocap.app", statement = "Sign in", uri = "https://nocap.app",
            version = "1", chainId = "mainnet", nonce = "n", issuedAt = "t0", expirationTime = "t1",
            notBefore = "t", requestId = "r", resources = listOf("https://nocap.app"),
        )
        val payload = start.toSeekerPayload()
        assertNull(payload.address)
        assertEquals(start.domain, payload.domain)
        assertEquals(start.statement, payload.statement)
        assertEquals(start.uri, payload.uri)
        assertEquals(start.version, payload.version)
        assertEquals(start.chainId, payload.chainId)
        assertEquals(start.nonce, payload.nonce)
        assertEquals(start.issuedAt, payload.issuedAt)
        assertEquals(start.expirationTime, payload.expirationTime)
        assertEquals(start.notBefore, payload.notBefore)
        assertEquals(start.requestId, payload.requestId)
        assertEquals(start.resources, payload.resources)
    }

    private fun wallet(proof: SignedProof? = null, signError: WalletFault? = null) =
        FakeWallet(order, proof, signError)
}

private class FakeWallet(
    private val order: MutableList<String>,
    private val proof: SignedProof? = null,
    private val signError: WalletFault? = null,
) : SignInWallet {
    var signs = 0
    var seenNonce: String? = null

    override suspend fun sign(start: AuthStart): SignedProof {
        signs++
        order += "wallet"
        seenNonce = start.nonce
        signError?.let { throw it }
        return proof ?: error("no proof")
    }
}

private class FakeAuth(private val order: MutableList<String>) : AuthApi {
    var signedMessage: String? = null
    var signature: String? = null
    var verifiedAddress: String? = null
    var verifyError: ApiError? = null
    var startError: ApiError? = null

    override suspend fun start(): AuthStart {
        startError?.let { throw it }
        order += "start"
        return AuthStart("nocap.app", "s", "https://nocap.app", "1", "mainnet", "n", "t0", "t1")
    }

    override suspend fun verify(address: String, signedMessageB64: String, signatureB64: String): AuthSession {
        order += "verify"
        verifiedAddress = address
        signedMessage = signedMessageB64
        signature = signatureB64
        verifyError?.let { throw it }
        return AuthSession("tok", EXPIRES)
    }

    override suspend fun trades(token: String, fromSec: Long, toSec: Long): WalletTrades = error("unused")

    override suspend fun sampleWallet(): SampleWallet = error("unused")
}
