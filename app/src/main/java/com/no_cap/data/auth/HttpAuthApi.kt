package com.no_cap.data.auth

import com.no_cap.data.api.ApiError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val CONNECT_TIMEOUT_MS = 10_000
private const val READ_TIMEOUT_MS = 30_000

/** [HttpURLConnection] client for sign-in and wallet trades. [baseUrl] empty means not configured. */
class HttpAuthApi(private val baseUrl: String) : AuthApi, SeekerApi {
    override suspend fun start(): AuthStart =
        decode<StartResponse>(post("/v1/auth/start", "{}")).toAuthStart()

    override suspend fun verify(address: String, signedMessageB64: String, signatureB64: String): AuthSession {
        val body = AuthJson.encodeToString(VerifyRequest(address, signedMessageB64, signatureB64))
        return decode<VerifyResponse>(post("/v1/auth/verify", body)).toSession()
    }

    override suspend fun trades(token: String, fromSec: Long, toSec: Long): WalletTrades {
        val path = "/v1/wallet/trades?from=$fromSec&to=$toSec"
        return decode<TradesResponse>(get(path, token)).toTrades()
    }

    override suspend fun sampleWallet(): SampleWallet =
        decode<SampleWalletResponse>(exchange("GET", "/v1/sample/wallet", null, null)).toSample()

    override suspend fun seeker(token: String): SeekerStatus =
        decode<SeekerResponse>(get("/v1/wallet/seeker", token)).toStatus()

    private inline fun <reified T> decode(body: String): T = try {
        AuthJson.decodeFromString<T>(body)
    } catch (e: SerializationException) {
        throw ApiError.BadResponse(e)
    } catch (e: IllegalArgumentException) {
        throw ApiError.BadResponse(e)
    }

    private suspend fun post(path: String, body: String): String = exchange("POST", path, body, null)

    private suspend fun get(path: String, token: String): String = exchange("GET", path, null, token)

    private suspend fun exchange(method: String, path: String, body: String?, token: String?): String {
        if (baseUrl.isBlank()) throw ApiError.NotConfigured()
        return withContext(Dispatchers.IO) {
            val conn = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
            try {
                send(conn, method, body, token)
            } catch (e: ApiError) {
                throw e
            } catch (e: IOException) {
                throw ApiError.Offline(e)
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun send(conn: HttpURLConnection, method: String, body: String?, token: String?): String {
        conn.requestMethod = method
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.setRequestProperty("Accept", "application/json")
        if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
        if (body != null) writeJson(conn, body)
        return readBody(conn)
    }

    private fun writeJson(conn: HttpURLConnection, body: String) {
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
    }

    private fun readBody(conn: HttpURLConnection): String {
        val status = conn.responseCode
        val body = streamText(conn, status)
        errorFor(status, body)?.let { throw it }
        return body
    }

    private fun streamText(conn: HttpURLConnection, status: Int): String {
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        if (stream == null) return ""
        return stream.bufferedReader().use { it.readText() }
    }
}
