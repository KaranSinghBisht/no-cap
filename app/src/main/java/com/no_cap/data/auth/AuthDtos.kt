package com.no_cap.data.auth

import com.no_cap.core.wallet.Side
import com.no_cap.core.wallet.WalletTrade
import com.no_cap.data.api.ApiError
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.Base64

internal val AuthJson = Json { ignoreUnknownKeys = true }

@Serializable
internal data class VerifyRequest(val address: String, val signedMessage: String, val signature: String)

@Serializable
internal data class StartResponse(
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
    val message: String? = null,
)

@Serializable
internal data class VerifyResponse(val token: String, val expiresAt: Long)

@Serializable
internal data class TradesResponse(
    val address: String,
    val from: Long,
    val to: Long,
    val truncated: Boolean = false,
    val skipped: Int = 0,
    val trades: List<TradeDto> = emptyList(),
)

@Serializable
internal data class TradeDto(
    val tx: String,
    val at: Long,
    val side: String,
    val mint: String,
    val tokenAmount: String,
    val usd: Double,
)

@Serializable
private data class ErrorEnvelope(val error: ErrorDetail = ErrorDetail())

@Serializable
private data class ErrorDetail(val code: String = "", val message: String = "")

/** Standard Base64, with padding, of the bytes the wallet returned. */
fun ByteArray.toAuthBase64(): String = Base64.getEncoder().encodeToString(this)

internal fun verifyJson(address: String, signedMessage: ByteArray, signature: ByteArray): String =
    AuthJson.encodeToString(VerifyRequest(address, signedMessage.toAuthBase64(), signature.toAuthBase64()))

internal fun StartResponse.toAuthStart() = AuthStart(
    domain = domain,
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

internal fun VerifyResponse.toSession(): AuthSession {
    if (token.isBlank()) throw ApiError.BadResponse()
    return AuthSession(token, expiresAt)
}

internal fun TradesResponse.toTrades(): WalletTrades =
    WalletTrades(address, from, to, truncated, skipped, trades.map { it.toTrade() })

@Serializable
internal data class SampleWalletResponse(
    val sample: Boolean,
    val rule: String,
    val pickedAt: Long,
    val address: String,
    val from: Long,
    val to: Long,
    val truncated: Boolean = false,
    val skipped: Int = 0,
    val trades: List<TradeDto> = emptyList(),
)

internal fun SampleWalletResponse.toSample(): SampleWallet {
    if (!sample || rule.isBlank() || address.isBlank()) throw ApiError.BadResponse()
    val page = TradesResponse(address, from, to, truncated, skipped, trades).toTrades()
    return SampleWallet(rule, address, pickedAt, page)
}

internal fun TradeDto.toTrade(): WalletTrade {
    val amount = tokenAmount.toDoubleOrNull() ?: throw ApiError.BadResponse()
    val parsed = when (side) {
        "buy" -> Side.BUY
        "sell" -> Side.SELL
        else -> throw ApiError.BadResponse()
    }
    return WalletTrade(tx, Instant.ofEpochSecond(at), parsed, mint, amount, usd)
}

/** The server's `error.code` on a 401 body, or null when the body is not that JSON. */
internal fun unauthorizedCode(body: String): String? = try {
    AuthJson.decodeFromString<ErrorEnvelope>(body).error.code.takeIf { it.isNotBlank() }
} catch (e: SerializationException) {
    null
} catch (e: IllegalArgumentException) {
    null
}

/** Maps an HTTP status to an [ApiError]. Null means the call succeeded. */
internal fun errorFor(status: Int, body: String): ApiError? = when {
    status == 401 -> ApiError.Unauthorized(unauthorizedCode(body))
    status == 429 -> ApiError.RateLimited()
    status >= 500 -> ApiError.Server(status)
    status !in 200..299 -> ApiError.BadResponse()
    else -> null
}
