package com.no_cap.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import com.no_cap.core.grade.CandleSet

private const val BATCH = 30
private const val CONNECT_TIMEOUT_MS = 10_000
private const val READ_TIMEOUT_MS = 30_000

/** [HttpURLConnection] client for the No Cap server. [baseUrl] empty means not configured. */
class HttpNoCapApi(private val baseUrl: String) : NoCapApi {
    private val json = Json { ignoreUnknownKeys = true }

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

    private inline fun <reified T> decode(body: String): T =
        try { json.decodeFromString<T>(body) } catch (e: SerializationException) { throw ApiError.BadResponse(e) }
        catch (e: IllegalArgumentException) { throw ApiError.BadResponse(e) }

    private suspend fun get(path: String): String {
        if (baseUrl.isBlank()) throw ApiError.NotConfigured()
        return withContext(Dispatchers.IO) {
            val conn = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.setRequestProperty("Accept", "application/json")
                readBody(conn)
            } catch (e: IOException) {
                throw ApiError.Offline(e)
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun readBody(conn: HttpURLConnection): String {
        val status = conn.responseCode
        return when {
            status == 429 -> throw ApiError.RateLimited()
            status >= 500 -> throw ApiError.Server(status)
            status !in 200..299 -> throw ApiError.BadResponse()
            else -> conn.inputStream.bufferedReader().use { it.readText() }
        }
    }
}
