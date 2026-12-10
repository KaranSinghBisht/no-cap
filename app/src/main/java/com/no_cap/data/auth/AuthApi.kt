package com.no_cap.data.auth

import com.no_cap.core.wallet.WalletTrade

/** What `POST /v1/auth/start` returns. The wallet chooses the address when it signs. */
data class AuthStart(
    val domain: String,
    val statement: String,
    val uri: String,
    val version: String,
    val chainId: String,
    val nonce: String,
    val issuedAt: String,
    val expirationTime: String,
    val notBefore: String? = null,
    val requestId: String? = null,
    val resources: List<String>? = null,
)

/** Token from `POST /v1/auth/verify`. [expiresAt] is Unix seconds. The token is omitted from [toString]. */
data class AuthSession(val token: String, val expiresAt: Long) {
    override fun toString(): String = "AuthSession(expiresAt=$expiresAt)"
}

/** `GET /v1/wallet/trades`. [trades] are oldest first, as the server sends them. */
data class WalletTrades(
    val address: String,
    val from: Long,
    val to: Long,
    val truncated: Boolean,
    val skipped: Int,
    val trades: List<WalletTrade>,
)

/**
 * `GET /v1/sample/wallet`. A real wallet picked by [rule] at [pickedAt] (Unix seconds).
 * [trades] is the same 90-day list the signed-in route returns.
 */
data class SampleWallet(
    val rule: String,
    val address: String,
    val pickedAt: Long,
    val trades: WalletTrades,
)

/** Sign-in and the signed-in wallet's trades. Throws [com.no_cap.data.api.ApiError]. */
interface AuthApi {
    /** Nonce for Sign-In With Solana, not bound to an address. Call this before opening the wallet. */
    suspend fun start(): AuthStart

    suspend fun verify(address: String, signedMessageB64: String, signatureB64: String): AuthSession

    suspend fun trades(token: String, fromSec: Long, toSec: Long): WalletTrades

    /** The labelled sample wallet. No session. */
    suspend fun sampleWallet(): SampleWallet
}
