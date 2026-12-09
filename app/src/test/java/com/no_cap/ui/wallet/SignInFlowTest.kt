package com.no_cap.ui.wallet

import com.no_cap.data.api.ApiError
import com.no_cap.data.auth.AuthApi
import com.no_cap.data.auth.AuthSession
import com.no_cap.data.auth.AuthStart
import com.no_cap.data.auth.MemorySessionPrefs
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
    private val sessions = SessionStore(MemorySessionPrefs())
    private val api = FakeAuth()

    @Test fun successSavesTheSession() = runBlocking {
        val signed = "sign me".encodeToByteArray()
        val signature = byteArrayOf(9, 8, 7)
        val wallet = FakeWallet(connected = null, proof = SignedProof(ADDR, signed, signature))
        val outcome = SignInFlow(api, sessions, wallet).run()
        assertTrue(outcome is SignInOutcome.Ok)
        assertEquals("tok", sessions.current()!!.token)
        assertEquals(ADDR, sessions.current()!!.address)
        assertEquals(EXPIRES, sessions.current()!!.expiresAt.epochSecond)
        assertEquals(1, wallet.connects)
        assertEquals(1, wallet.signs)
        assertEquals(listOf("start", "verify"), api.calls)
        assertEquals(signed.toAuthBase64(), api.signedMessage)
        assertEquals(signature.toAuthBase64(), api.signature)
    }

    @Test fun alreadyConnectedDoesNotConnectAgain() = runBlocking {
        val wallet = FakeWallet(connected = ADDR, proof = SignedProof(ADDR, byteArrayOf(1), byteArrayOf(2)))
        SignInFlow(api, sessions, wallet).run()
        assertEquals(0, wallet.connects)
        assertEquals(1, wallet.signs)
    }

    @Test fun declinedStopsBeforeVerify() = runBlocking {
        val wallet = FakeWallet(connected = ADDR, signError = WalletFault.Declined())
        val outcome = SignInFlow(api, sessions, wallet).run()
        assertEquals("Declined in the wallet.", (outcome as SignInOutcome.Failed).message)
        assertNull(sessions.current())
        assertEquals(listOf("start"), api.calls)
        assertEquals(1, wallet.signs)
    }

    @Test fun sessionClosedIsNotRetried() = runBlocking {
        val wallet = FakeWallet(connected = ADDR, signError = WalletFault.SessionClosed())
        val outcome = SignInFlow(api, sessions, wallet).run()
        assertEquals("Try again.", (outcome as SignInOutcome.Failed).message)
        assertEquals(1, wallet.signs)
        assertEquals(0, wallet.connects)
        assertEquals(listOf("start"), api.calls)
        assertNull(sessions.current())
    }

    @Test fun verify401DoesNotSave() = runBlocking {
        api.verifyError = ApiError.Unauthorized("bad_signature")
        val wallet = FakeWallet(connected = ADDR, proof = SignedProof(ADDR, byteArrayOf(1), byteArrayOf(2)))
        val outcome = SignInFlow(api, sessions, wallet).run()
        assertEquals("Signature rejected.", (outcome as SignInOutcome.Failed).message)
        assertNull(sessions.current())
        assertEquals(listOf("start", "verify"), api.calls)
    }

    @Test fun expiredAndOfflineUsePlainMessages() = runBlocking {
        api.verifyError = ApiError.Unauthorized("expired")
        val wallet = FakeWallet(connected = ADDR, proof = SignedProof(ADDR, byteArrayOf(1), byteArrayOf(2)))
        assertEquals("Expired.", (SignInFlow(api, sessions, wallet).run() as SignInOutcome.Failed).message)

        api.verifyError = null
        api.startError = ApiError.Offline()
        val again = FakeWallet(connected = ADDR, proof = SignedProof(ADDR, byteArrayOf(1), byteArrayOf(2)))
        assertEquals("Server unreachable.", (SignInFlow(api, sessions, again).run() as SignInOutcome.Failed).message)
        assertEquals(0, again.signs)
    }

    @Test fun payloadCopiesEveryStartField() {
        val start = AuthStart(
            domain = "nocap.app", address = ADDR, statement = "Sign in", uri = "https://nocap.app",
            version = "1", chainId = "mainnet", nonce = "n", issuedAt = "t0", expirationTime = "t1",
            notBefore = "t", requestId = "r", resources = listOf("https://nocap.app"),
        )
        val payload = start.toSeekerPayload()
        assertEquals(start.domain, payload.domain)
        assertEquals(start.address, payload.address)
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
}

private class FakeWallet(
    private val connected: String?,
    private val proof: SignedProof? = null,
    private val signError: WalletFault? = null,
) : SignInWallet {
    var connects = 0
    var signs = 0

    override fun connectedAddress(): String? = connected

    override suspend fun connect(): String {
        connects++
        return connected ?: ADDR
    }

    override suspend fun sign(start: AuthStart): SignedProof {
        signs++
        signError?.let { throw it }
        return proof ?: error("no proof")
    }
}

private class FakeAuth : AuthApi {
    val calls = ArrayList<String>()
    var signedMessage: String? = null
    var signature: String? = null
    var verifyError: ApiError? = null
    var startError: ApiError? = null

    override suspend fun start(address: String): AuthStart {
        startError?.let { throw it }
        calls += "start"
        return AuthStart("nocap.app", address, "s", "https://nocap.app", "1", "mainnet", "n", "t0", "t1")
    }

    override suspend fun verify(address: String, signedMessageB64: String, signatureB64: String): AuthSession {
        calls += "verify"
        signedMessage = signedMessageB64
        signature = signatureB64
        verifyError?.let { throw it }
        return AuthSession("tok", EXPIRES)
    }

    override suspend fun trades(token: String, fromSec: Long, toSec: Long): WalletTrades = error("unused")
}
