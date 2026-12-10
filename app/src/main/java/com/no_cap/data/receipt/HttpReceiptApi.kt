package com.no_cap.data.receipt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val CONNECT_TIMEOUT_MS = 10_000
private const val READ_TIMEOUT_MS = 30_000

/** HTTP client for receipt prepare, submit, and status. An empty [baseUrl] means receipts are not configured. */
class HttpReceiptApi(private val baseUrl: String) : ReceiptApi {
    override suspend fun prepare(token: String, request: ReceiptRequest): PreparedReceipt {
        val body = ReceiptJson.encodeToString(ReceiptRequest.serializer(), request)
        return decode<PrepareResponse>(post("/v1/receipts/prepare", body, token)).toPrepared()
    }

    override suspend fun submit(token: String, transaction: ByteArray, ticket: String): SubmittedReceipt {
        val body = ReceiptJson.encodeToString(SubmitBody.serializer(), SubmitBody(encodeWire(transaction), ticket))
        return decode<SubmitResponse>(post("/v1/receipts/submit", body, token)).toSubmitted()
    }

    override suspend fun status(signature: String): ReceiptChainStatus =
        decode<StatusResponse>(get(statusPath(signature))).toStatus()

    private fun statusPath(signature: String): String {
        val safe = signature.length in 1..128 && signature.all { it.isLetterOrDigit() }
        if (!safe) throw ReceiptCallError.Coded("bad_response")
        return "/v1/receipts/status/$signature"
    }

    private inline fun <reified T> decode(body: String): T = try {
        ReceiptJson.decodeFromString<T>(body)
    } catch (e: SerializationException) {
        throw ReceiptCallError.Coded("bad_response")
    } catch (e: IllegalArgumentException) {
        throw ReceiptCallError.Coded("bad_response")
    }

    private suspend fun post(path: String, body: String, token: String): String = exchange("POST", path, body, token)

    private suspend fun get(path: String): String = exchange("GET", path, null, null)

    private suspend fun exchange(method: String, path: String, body: String?, token: String?): String {
        if (baseUrl.isBlank()) throw ReceiptCallError.Coded("not_configured")
        return withContext(Dispatchers.IO) {
            val conn = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
            try {
                send(conn, method, body, token)
            } catch (e: ReceiptCallError) {
                throw e
            } catch (e: IOException) {
                throw ReceiptCallError.Offline(e)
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
        if (status !in 200..299) throw receiptFailure(status, body)
        return body
    }

    private fun streamText(conn: HttpURLConnection, status: Int): String {
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        if (stream == null) return ""
        return stream.bufferedReader().use { it.readText() }
    }
}
