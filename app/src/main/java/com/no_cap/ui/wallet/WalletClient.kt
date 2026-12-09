package com.no_cap.ui.wallet

import androidx.activity.ComponentActivity
import com.no_cap.data.auth.AuthStart
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.SeekerSignInPayload
import com.solanamobile.seekerconnect.SeekerSignInResult

/** The Seeker Connect calls sign-in needs. [connect] returns the address the wallet just authorized. */
interface WalletClient {
    fun address(): String?
    suspend fun connect(host: ComponentActivity): String?
    suspend fun signIn(host: ComponentActivity, payload: SeekerSignInPayload): SeekerSignInResult
}

internal fun AuthStart.toSeekerPayload() = SeekerSignInPayload(
    domain = domain,
    address = address,
    statement = statement,
    uri = uri,
    version = version,
    chainId = chainId,
    nonce = nonce,
    issuedAt = issuedAt,
    expirationTime = expirationTime,
    notBefore = notBefore,
    requestId = requestId,
    resources = resources,
)

/** Adapts [client] to [SignInWallet] for one activity. A closed session is not followed by another sign-in. */
internal fun WalletClient.signing(host: ComponentActivity): SignInWallet = object : SignInWallet {
    override fun connectedAddress(): String? = address()

    override suspend fun connect(): String = callWallet {
        connect(host) ?: throw WalletFault.Declined()
    }

    override suspend fun sign(start: AuthStart): SignedProof = callWallet {
        val result = signIn(host, start.toSeekerPayload())
        SignedProof(result.address, result.signedMessage, result.signature)
    }
}

private suspend fun <T> callWallet(block: suspend () -> T): T = try {
    block()
} catch (e: SeekerConnectException) {
    throw e.toFault()
}

private fun SeekerConnectException.toFault(): WalletFault = when (code) {
    SeekerConnectException.Code.SESSION_CLOSED -> WalletFault.SessionClosed()
    SeekerConnectException.Code.AUTHORIZATION_DECLINED,
    SeekerConnectException.Code.REQUEST_DECLINED,
    SeekerConnectException.Code.CANCELLED,
    -> WalletFault.Declined()
    else -> WalletFault.Other("Couldn't reach the wallet.")
}
