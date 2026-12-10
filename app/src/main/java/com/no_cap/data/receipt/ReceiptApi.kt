package com.no_cap.data.receipt

import kotlinx.serialization.Serializable

/** Body of `POST /v1/receipts/prepare`. Amounts are the whole dollars the card shows. */
@Serializable
data class ReceiptRequest(
    val kind: String,
    val label: String,
    val calls: Int,
    val inUsd: Long,
    val outUsd: Long,
    val horizon: String,
    val verdict: String,
    val hash: String,
)

/** A transaction the wallet still has to sign. [transaction] is the raw bytes, not base64. */
data class PreparedReceipt(
    val transaction: ByteArray,
    val memo: String,
    val cluster: String,
    val ticket: String,
)

/** What `POST /v1/receipts/submit` returns after the server has sent the transaction. */
data class SubmittedReceipt(
    val signature: String,
    val cluster: String,
    val explorerUrl: String,
)

enum class ReceiptChainStatus { CONFIRMED, PENDING, FAILED }

/** A receipt call failed. The message shown to the user is chosen later, from [code] when there is one. */
sealed class ReceiptCallError(cause: Throwable? = null) : Exception(cause) {
    class Offline(cause: Throwable? = null) : ReceiptCallError(cause)
    class Unauthorized : ReceiptCallError()
    class Coded(val code: String) : ReceiptCallError()
}

/** Prepare, submit, and status for a memo receipt. Throws [ReceiptCallError]. */
interface ReceiptApi {
    suspend fun prepare(token: String, request: ReceiptRequest): PreparedReceipt

    suspend fun submit(token: String, transaction: ByteArray, ticket: String): SubmittedReceipt

    suspend fun status(signature: String): ReceiptChainStatus
}
