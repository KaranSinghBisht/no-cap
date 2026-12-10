package com.no_cap.tools.snapshot

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val BATCH = 30
private const val CONNECT_MS = 10_000
private const val READ_MS = 30_000
private const val MAX_RETRIES = 6

class HttpSnapshotApi(
    private val baseUrl: String,
    val limiter: RateLimiter = RateLimiter(80),
) : SnapshotApi {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> {
        val out = LinkedHashMap<String, ResolvedToken>()
        for (batch in addresses.distinct().chunked(BATCH)) {
            val body = get("/v1/resolve?a=" + batch.sorted().joinToString(","))
            json.decodeFromString<ResolveResponse>(body).items.forEach { out[it.address] = it.toToken() }
        }
        return out
    }

    override suspend fun candles(mint: String, postMinute: Long) =
        json.decodeFromString<CandlesResponse>(get("/v1/candles/$mint/$postMinute")).toCandles()

    private suspend fun get(path: String): String = withRetry {
        limiter.acquire()
        withContext(Dispatchers.IO) {
            val conn = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = CONNECT_MS
                conn.readTimeout = READ_MS
                conn.setRequestProperty("Accept", "application/json")
                readBody(conn)
            } catch (e: IOException) {
                throw SnapshotApiException("offline: ${e.message}", retryable = true)
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun readBody(conn: HttpURLConnection): String {
        val status = conn.responseCode
        return when {
            status == 429 -> throw SnapshotApiException("rate limited", retryable = true)
            status == 503 -> throw SnapshotApiException("server unavailable", retryable = true)
            status >= 500 -> throw SnapshotApiException("server $status", retryable = true)
            status !in 200..299 -> throw SnapshotApiException("bad status $status")
            else -> conn.inputStream.bufferedReader().use { it.readText() }
        }
    }

    private suspend fun <T> withRetry(block: suspend () -> T): T {
        var waitMs = 2_000L
        repeat(MAX_RETRIES) { attempt ->
            try {
                return block()
            } catch (e: SerializationException) {
                throw SnapshotApiException("bad json: ${e.message}")
            } catch (e: IllegalArgumentException) {
                throw SnapshotApiException("bad json: ${e.message}")
            } catch (e: SnapshotApiException) {
                if (!e.retryable || attempt == MAX_RETRIES - 1) throw e
                delay(waitMs)
                waitMs = (waitMs * 2).coerceAtMost(60_000)
            }
        }
        error("unreachable")
    }
}

/** At most [maxPerMinute] HTTP calls per rolling minute. */
class RateLimiter(private val maxPerMinute: Int) {
    private val times = ArrayDeque<Long>()
    private val lock = Any()
    var totalRequests: Int = 0
        private set

    suspend fun acquire() {
        while (true) {
            val wait = synchronized(lock) {
                val now = System.currentTimeMillis()
                while (times.isNotEmpty() && times.first() < now - 60_000) times.removeFirst()
                if (times.size < maxPerMinute) {
                    times.addLast(now)
                    totalRequests++
                    return@synchronized 0L
                }
                times.first() + 60_000 - now + 50
            }
            if (wait == 0L) return
            delay(wait)
        }
    }
}