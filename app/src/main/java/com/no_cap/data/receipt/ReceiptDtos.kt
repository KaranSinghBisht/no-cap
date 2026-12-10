package com.no_cap.data.receipt

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.util.Base64

internal val ReceiptJson = Json { ignoreUnknownKeys = true }

@Serializable
internal data class PrepareResponse(
    val transaction: String,
    val memo: String,
    val cluster: String,
    val ticket: String,
    val expiresAt: String,
    val warning: String? = null,
)

@Serializable
internal data class SubmitBody(val transaction: String, val ticket: String)

@Serializable
internal data class SubmitResponse(
    val signature: String,
    val cluster: String,
    val explorerUrl: String,
)

@Serializable
internal data class StatusResponse(val status: String)

@Serializable
private data class ErrorEnvelope(val error: ErrorDetail = ErrorDetail())

@Serializable
private data class ErrorDetail(val code: String = "", val message: String = "")

internal fun PrepareResponse.toPrepared(): PreparedReceipt {
    if (transaction.isBlank() || memo.isBlank() || cluster.isBlank() || ticket.isBlank() || expiresAt.isBlank()) {
        throw ReceiptCallError.Coded("bad_response")
    }
    val bytes = decodeWire(transaction)
    if (bytes.isEmpty()) throw ReceiptCallError.Coded("bad_response")
    return PreparedReceipt(bytes, memo, cluster, ticket)
}

internal fun SubmitResponse.toSubmitted(): SubmittedReceipt {
    if (signature.isBlank() || cluster.isBlank() || explorerUrl.isBlank()) {
        throw ReceiptCallError.Coded("bad_response")
    }
    return SubmittedReceipt(signature, cluster, explorerUrl)
}

internal fun StatusResponse.toStatus(): ReceiptChainStatus = when (status) {
    "confirmed" -> ReceiptChainStatus.CONFIRMED
    "pending" -> ReceiptChainStatus.PENDING
    "failed" -> ReceiptChainStatus.FAILED
    else -> throw ReceiptCallError.Coded("bad_response")
}

internal fun decodeWire(text: String): ByteArray = try {
    Base64.getMimeDecoder().decode(text)
} catch (e: IllegalArgumentException) {
    throw ReceiptCallError.Coded("bad_response")
}

internal fun encodeWire(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

/** Maps an HTTP error to a [ReceiptCallError]. The server's message is never kept. */
internal fun receiptFailure(status: Int, body: String): ReceiptCallError = when (status) {
    401 -> ReceiptCallError.Unauthorized()
    429 -> ReceiptCallError.Coded(errorCode(body) ?: "receipt_limit")
    else -> ReceiptCallError.Coded(errorCode(body) ?: "http")
}

private fun errorCode(body: String): String? = try {
    ReceiptJson.decodeFromString<ErrorEnvelope>(body).error.code.takeIf { it.isNotBlank() }
} catch (e: SerializationException) {
    null
} catch (e: IllegalArgumentException) {
    null
}
