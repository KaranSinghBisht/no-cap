package com.no_cap.tools.coingecko

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

private const val BASE = "https://pro-api.coingecko.com/api/v3"
private const val MIN_GAP_MS = 230L // under 300 calls a minute
private val RATE_LIMIT_DELAYS_MS = listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L)
private const val TRANSIENT_RETRIES = 2

class BudgetExceeded : RuntimeException("The CoinGecko call budget is used up")

class CoinGeckoException(val status: Int, path: String) : RuntimeException("CoinGecko answered HTTP $status for $path")

/**
 * GET-only CoinGecko Pro client. Counts every HTTP request, spaces them out, retries 429 with backoff,
 * and stops with [BudgetExceeded] at [maxCalls]. The key is sent as a header and appears nowhere else.
 * With a [cacheDir], 200 answers are kept on disk by URL so a rerun costs nothing.
 */
class CoinGeckoClient(
    private val apiKey: String,
    private val maxCalls: Int,
    private val cacheDir: Path? = null,
) {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
    private val used = AtomicInteger()
    private var nextSlotAt = 0L

    val callsUsed: Int get() = used.get()

    /** The JSON body, or null on 404. */
    fun get(path: String, query: Map<String, String> = emptyMap()): JsonObject? {
        val qs = query.entries.sortedBy { it.key }.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
        val url = if (qs.isEmpty()) "$BASE$path" else "$BASE$path?$qs"
        readCache(url)?.let { return it }
        var rateLimited = 0
        var transient = 0
        while (true) {
            val outcome = attempt(url, path)
            when {
                outcome is Attempt.Body -> return outcome.json.also { writeCache(url, outcome.raw) }
                outcome is Attempt.Missing -> return null
                outcome is Attempt.RateLimited -> {
                    Thread.sleep(RATE_LIMIT_DELAYS_MS.getOrNull(rateLimited++) ?: throw CoinGeckoException(429, path))
                }
                transient++ >= TRANSIENT_RETRIES -> throw (outcome as Attempt.Failed).error
                else -> Thread.sleep(1_000L * transient)
            }
        }
    }

    private sealed interface Attempt {
        class Body(val json: JsonObject, val raw: String) : Attempt
        object Missing : Attempt
        object RateLimited : Attempt
        class Failed(val error: RuntimeException) : Attempt
    }

    private fun attempt(url: String, path: String): Attempt {
        reserveCall()
        waitForSlot()
        val request = HttpRequest.newBuilder(URI.create(url))
            .header("x-cg-pro-api-key", apiKey)
            .header("accept", "application/json")
            .timeout(Duration.ofSeconds(30))
            .GET().build()
        val response = try {
            http.send(request, HttpResponse.BodyHandlers.ofString())
        } catch (e: IOException) {
            return Attempt.Failed(RuntimeException("CoinGecko request failed for $path: ${e.javaClass.simpleName}"))
        }
        return when (val status = response.statusCode()) {
            200 -> Attempt.Body(Json.parseToJsonElement(response.body()).jsonObject, response.body())
            404 -> Attempt.Missing
            429 -> Attempt.RateLimited
            else -> Attempt.Failed(CoinGeckoException(status, path))
        }
    }

    private fun reserveCall() {
        if (used.incrementAndGet() > maxCalls) {
            used.decrementAndGet()
            throw BudgetExceeded()
        }
    }

    @Synchronized
    private fun waitForSlot() {
        val now = System.currentTimeMillis()
        val start = maxOf(now, nextSlotAt)
        nextSlotAt = start + MIN_GAP_MS
        if (start > now) Thread.sleep(start - now)
    }

    private fun cacheFile(url: String): Path? {
        val dir = cacheDir ?: return null
        val hash = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        return dir.resolve("$hash.json")
    }

    private fun readCache(url: String): JsonObject? {
        val file = cacheFile(url)?.takeIf { Files.exists(it) } ?: return null
        return Json.parseToJsonElement(Files.readString(file)).jsonObject
    }

    private fun writeCache(url: String, raw: String) {
        val file = cacheFile(url) ?: return
        Files.createDirectories(file.parent)
        Files.writeString(file, raw)
    }

    private fun enc(s: String) = URLEncoder.encode(s, StandardCharsets.UTF_8)

    companion object {
        /** Reads `COINGECKO_API_KEY` from the environment. */
        fun fromEnv(maxCalls: Int, cacheDir: Path?): CoinGeckoClient {
            val key = System.getenv("COINGECKO_API_KEY")
            require(!key.isNullOrBlank()) { "COINGECKO_API_KEY is not set in the environment" }
            return CoinGeckoClient(key, maxCalls, cacheDir)
        }
    }
}
