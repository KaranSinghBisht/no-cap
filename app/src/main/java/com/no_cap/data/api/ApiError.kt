package com.no_cap.data.api

/** Why a server call failed. Messages are ours and never carry response bodies. */
sealed class ApiError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class NotConfigured : ApiError("Server not configured")
    class Offline(cause: Throwable? = null) : ApiError("Can't reach the server", cause)
    class RateLimited : ApiError("The server is busy, try again in a minute")
    class Server(val status: Int) : ApiError("Server error ($status)")
    class BadResponse(cause: Throwable? = null) : ApiError("Unexpected answer from the server", cause)

    /** A 401. [code] is the server's `error.code` (`expired`, `bad_signature`, …) when the body had one. */
    class Unauthorized(val code: String? = null) : ApiError(
        when (code) {
            "expired" -> "Expired."
            "bad_signature" -> "Signature rejected."
            else -> "Sign in to continue."
        },
    )
}
