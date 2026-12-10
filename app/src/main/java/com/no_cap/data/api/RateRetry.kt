package com.no_cap.data.api

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.random.Random

internal val RATE_BACKOFF_MS = longArrayOf(2_000, 5_000, 15_000, 30_000)
internal const val RATE_RETRIES = 4

/** One answer from a single HTTP try. [Limited] is worth waiting for; [Failed] is not. */
internal sealed interface RateAttempt<out T> {
    data class Ok<T>(val value: T) : RateAttempt<T>
    data class Limited(val error: ApiError, val retryAfterSeconds: Long?) : RateAttempt<Nothing>
    data class Failed(val error: ApiError) : RateAttempt<Nothing>
}

@Serializable
internal data class ErrorEnvelope(val error: ErrorCodeBody = ErrorCodeBody())

@Serializable
internal data class ErrorCodeBody(val code: String = "")

/** The server's `error.code`, or null when the body is not that JSON. */
internal fun apiErrorCode(json: Json, body: String): String? = try {
    json.decodeFromString<ErrorEnvelope>(body).error.code.takeIf { it.isNotBlank() }
} catch (e: SerializationException) {
    null
} catch (e: IllegalArgumentException) {
    null
}

/** `Retry-After` as whole seconds, or null when the header is missing or not a number. */
internal fun retryAfterSeconds(header: String?): Long? = header?.trim()?.toLongOrNull()?.takeIf { it >= 0 }

/** 429 is our own limit. 503 counts only when CoinGecko's code is `rate_limited`. */
internal fun isPriceRateLimit(status: Int, code: String?): Boolean =
    status == 429 || (status == 503 && code == "rate_limited")

internal fun rateAttempt(status: Int, body: String, retryAfter: Long?, json: Json): RateAttempt<String> {
    if (status in 200..299) return RateAttempt.Ok(body)
    val code = apiErrorCode(json, body)
    if (isPriceRateLimit(status, code)) return RateAttempt.Limited(ApiError.RateLimited(), retryAfter)
    val error: ApiError = if (status >= 500) ApiError.Server(status) else ApiError.BadResponse()
    return RateAttempt.Failed(error)
}

/**
 * Wait the backoff for this attempt, or longer when [retryAfterSeconds] says so.
 * [jitterMs] is added either way so the wait is never shorter than the server asked.
 */
internal fun rateWaitMs(attempt: Int, retryAfterSeconds: Long?, jitterMs: Long): Long {
    val scheduled = RATE_BACKOFF_MS[attempt]
    val header = retryAfterSeconds?.times(1_000)
    val base = if (header == null) scheduled else maxOf(scheduled, header)
    return base + jitterMs.coerceAtLeast(0)
}

/**
 * Runs [block] again after a price-server rate limit, up to [RATE_RETRIES] waits.
 * [onWait] is true for the whole wait and false once the tries are over.
 */
internal class RateRetry(
    private val sleep: suspend (Long) -> Unit,
    private val jitterMs: () -> Long = { Random.nextInt(0, 251).toLong() },
    private val onWait: suspend (Boolean) -> Unit = {},
) {
    suspend fun <T> run(block: suspend () -> RateAttempt<T>): T {
        var attempt = 0
        var waiting = false
        try {
            while (true) {
                when (val outcome = block()) {
                    is RateAttempt.Ok -> return outcome.value
                    is RateAttempt.Failed -> throw outcome.error
                    is RateAttempt.Limited -> {
                        if (attempt >= RATE_RETRIES) throw outcome.error
                        if (!waiting) {
                            waiting = true
                            onWait(true)
                        }
                        sleep(rateWaitMs(attempt, outcome.retryAfterSeconds, jitterMs()))
                        attempt++
                    }
                }
            }
        } finally {
            if (waiting) onWait(false)
        }
    }
}
