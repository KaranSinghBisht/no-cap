package com.no_cap.ui.wallet

import androidx.activity.ComponentActivity
import androidx.lifecycle.withResumed
import com.no_cap.data.auth.AuthStart
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.SeekerSignInPayload
import com.solanamobile.seekerconnect.SeekerSignInResult

/**
 * The Seeker Connect calls the app can make.
 * Sign-in uses [signIn] only: that one prompt connects and signs. [connect] is not part of sign-in.
 */
interface WalletClient {
    fun address(): String?
    suspend fun connect(host: ComponentActivity): String?
    suspend fun signIn(host: ComponentActivity, payload: SeekerSignInPayload): SeekerSignInResult

    /** Signs [transaction] and returns the signed bytes. Does not send them. */
    suspend fun signTransaction(host: ComponentActivity, transaction: ByteArray): ByteArray
}

/** The bytes a receipt needs signed. The server adds the fee and sends. */
fun interface ReceiptSigner {
    suspend fun sign(transaction: ByteArray): ByteArray
}

internal fun AuthStart.toSeekerPayload() = SeekerSignInPayload(
    domain = domain,
    address = null,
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

/** Adapts [client] to [SignInWallet]. One [WalletClient.signIn] call, and a closed session is not followed by another. */
internal fun WalletClient.signing(host: ComponentActivity): SignInWallet = object : SignInWallet {
    override suspend fun sign(start: AuthStart): SignedProof = callWallet {
        val result = signIn(host, start.toSeekerPayload())
        // Android 15 blocks network access while another app (the wallet) is in front, so the verify call that
        // follows must wait until No Cap is resumed again.
        host.lifecycle.withResumed { }
        SignedProof(result.address, result.signedMessage, result.signature)
    }
}

/** Signs one receipt transaction, then waits until this app is in front again before any network call. */
internal fun WalletClient.stamping(host: ComponentActivity): ReceiptSigner = ReceiptSigner { transaction ->
    callWallet {
        val signed = signTransaction(host, transaction)
        host.lifecycle.withResumed { }
        signed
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
