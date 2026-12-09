package com.no_cap.ui.wallet

import com.no_cap.data.api.ApiError
import com.no_cap.data.auth.AuthApi
import com.no_cap.data.auth.AuthSession
import com.no_cap.data.auth.AuthStart
import com.no_cap.data.auth.Session
import com.no_cap.data.auth.SessionStore
import com.no_cap.data.auth.toAuthBase64
import java.time.Instant

/** The bytes the wallet signed, and the address it signed for. */
class SignedProof(val address: String, val signedMessage: ByteArray, val signature: ByteArray)

/** What the sign-in flow needs from a wallet. One attempt: no reconnect after [WalletFault.SessionClosed]. */
interface SignInWallet {
    fun connectedAddress(): String?
    suspend fun connect(): String
    suspend fun sign(start: AuthStart): SignedProof
}

/** A wallet failure with the sentence we show. [SessionClosed] is not retried. */
sealed class WalletFault(message: String) : Exception(message) {
    class Declined : WalletFault("Declined in the wallet.")
    class SessionClosed : WalletFault("Try again.")
    class Other(message: String) : WalletFault(message)
}

sealed interface SignInOutcome {
    data class Ok(val session: Session) : SignInOutcome
    data class Failed(val message: String) : SignInOutcome
}

/**
 * Connect if needed, start, sign once, verify, save.
 * A closed wallet session ([WalletFault.SessionClosed]) stops here. The user taps Try again.
 */
class SignInFlow(
    private val api: AuthApi,
    private val sessions: SessionStore,
    private val wallet: SignInWallet,
) {
    suspend fun run(): SignInOutcome = try {
        val proof = wallet.sign(api.start(address()))
        save(proof, api.verify(proof.address, proof.signedMessage.toAuthBase64(), proof.signature.toAuthBase64()))
    } catch (e: WalletFault) {
        SignInOutcome.Failed(e.message ?: "Couldn't sign in.")
    } catch (e: ApiError) {
        SignInOutcome.Failed(signInMessage(e))
    }

    private suspend fun address(): String = wallet.connectedAddress() ?: wallet.connect()

    private fun save(proof: SignedProof, verified: AuthSession): SignInOutcome {
        if (verified.token.isBlank() || proof.address.isBlank()) return SignInOutcome.Failed("Couldn't sign in.")
        val session = Session(verified.token, Instant.ofEpochSecond(verified.expiresAt), proof.address)
        sessions.save(session)
        return SignInOutcome.Ok(session)
    }
}

internal fun signInMessage(e: ApiError): String = when (e) {
    is ApiError.Unauthorized -> e.message ?: "Signature rejected."
    is ApiError.Offline -> "Server unreachable."
    is ApiError.NotConfigured -> "Server not configured."
    is ApiError.RateLimited -> "The server is busy, try again in a minute."
    is ApiError.Server, is ApiError.BadResponse -> "Couldn't sign in."
}
