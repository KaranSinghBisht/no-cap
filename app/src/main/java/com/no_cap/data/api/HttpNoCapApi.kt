package com.no_cap.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import com.no_cap.core.grade.CandleSet

private const val BATCH = 30
private const val CONNECT_TIMEOUT_MS = 10_000
private const val READ_TIMEOUT_MS = 30_000

/**
 * [HttpURLConnection] client for the No Cap server. [baseUrl] empty means not configured.
 * A 429, or a 503 whose code is `rate_limited`, waits and tries again before the call fails.
 */
class HttpNoCapApi(
    private val baseUrl: String,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) : NoCapApi, RateSignals {
    private val json = Json { ignoreUnknownKeys = true }
    private val waits = AtomicInteger(0)
    private val _rateWaiting = MutableStateFlow(false)
    override val rateWaiting: StateFlow<Boolean> = _rateWaiting.asStateFlow()
    private val retry = RateRetry(sleep, onWait = ::noteWait)

    override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> {
        val out = LinkedHashMap<String, ResolvedToken>()
        for (batch in addresses.distinct().chunked(BATCH)) {
            val body = get("/v1/resolve?a=" + batch.sorted().joinToString(","))
            decode<ResolveResponse>(body).items.forEach { out[it.address] = it.toDomain() }
        }
        return out
    }

    override suspend fun candles(mint: String, postMinute: Long): CandleSet =
        decode<CandlesResponse>(get("/v1/candles/$mint/$postMinute")).toDomain()

    override suspend fun prices(mints: List<String>): Map<String, MintPrice> {
        val out = LinkedHashMap<String, MintPrice>()
        for (batch in mints.distinct().chunked(BATCH)) {
            val body = get("/v1/prices?mints=" + batch.sorted().joinToString(","))
            decode<PricesResponse>(body).items.forEach { out[it.mint] = it.toDomain() }
        }
        return out
    }

    override suspend fun sampleLive(): SampleLive =
        decode<SampleLiveResponse>(get("/v1/sample/live")).toDomain()

    override suspend fun telegramConfig(): TelegramCredentials =
        decode<TelegramConfigDto>(get("/v1/telegram")).toDomain()

    private suspend fun noteWait(start: Boolean) {
        val count = if (start) waits.incrementAndGet() else waits.updateAndGet { (it - 1).coerceAtLeast(0) }
        _rateWaiting.value = count > 0
    }

    private inline fun <reified T> decode(body: String): T =
        try { json.decodeFromString<T>(body) } catch (e: SerializationException) { throw ApiError.BadResponse(e) }
        catch (e: IllegalArgumentException) { throw ApiError.BadResponse(e) }

    private suspend fun get(path: String): String {
        if (baseUrl.isBlank()) throw ApiError.NotConfigured()
        return retry.run { request(path) }
    }

    private suspend fun request(path: String): RateAttempt<String> = withContext(Dispatchers.IO) {
        val conn = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("Accept", "application/json")
            val status = conn.responseCode
            val retryAfter = retryAfterSeconds(conn.getHeaderField("Retry-After"))
            val body = streamText(conn, status)
            rateAttempt(status, body, retryAfter, json)
        } catch (e: IOException) {
            throw ApiError.Offline(e)
        } finally {
            conn.disconnect()
        }
    }

    private fun streamText(conn: HttpURLConnection, status: Int): String {
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        if (stream == null) return ""
        return stream.bufferedReader().use { it.readText() }
    }
}
