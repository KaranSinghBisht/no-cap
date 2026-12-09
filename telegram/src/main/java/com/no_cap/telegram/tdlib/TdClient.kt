package com.no_cap.telegram.tdlib

import kotlinx.coroutines.suspendCancellableCoroutine
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** A TDLib error, with Telegram's code (404 = nothing more, 429 = too many requests, 400 = bad input). */
class TdException(val code: Int, override val message: String) : Exception(message)

/**
 * Suspending wrapper around TDLib's callback client. One instance per session.
 * [onUpdate] runs on TDLib's own thread: it must return quickly and never block.
 */
internal class TdClient(
    onUpdate: (TdApi.Object) -> Unit,
    onHandlerError: (Throwable) -> Unit,
) {
    private val client: Client = Client.create(
        { update -> onUpdate(update) },
        { error -> onHandlerError(error) },
        { error -> onHandlerError(error) },
    )

    suspend fun <T : TdApi.Object> send(function: TdApi.Function<T>): T =
        suspendCancellableCoroutine { continuation ->
            client.send(
                function,
                { result ->
                    if (result is TdApi.Error) {
                        continuation.resumeWithException(TdException(result.code, result.message))
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        continuation.resume(result as T)
                    }
                },
                { error -> continuation.resumeWithException(error) },
            )
        }
}
