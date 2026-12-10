package com.no_cap.ui.telegram

import android.content.Context
import com.no_cap.BuildConfig
import com.no_cap.data.api.HttpNoCapApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The one TDLib client for this process. TDLib allows one client per database folder,
 * and the worker runs in the same process as the screen.
 * [start] opens the session at most once until [disconnect]. A failed open can be tried again.
 */
object TelegramHub {
    private val shared = SharedClient<TelegramClient>()

    fun client(context: Context): TelegramClient =
        shared.get { newClient(context.applicationContext) }

    suspend fun start(context: Context): Result<Unit> =
        shared.start({ newClient(context.applicationContext) }) { it.start() }

    suspend fun disconnect(context: Context): Result<Unit> {
        val result = client(context).disconnect()
        shared.allowStart()
        return result
    }

    private fun newClient(context: Context) = TelegramClient(
        context = context,
        fetchConfig = { HttpNoCapApi(BuildConfig.API_BASE).telegramConfig() },
        useTestDc = telegramUseTestDc(BuildConfig.DEBUG),
        appVersion = BuildConfig.VERSION_NAME,
    )
}

/**
 * One instance, and one in-flight [start]. The work runs outside the lock so logout can proceed.
 * [generation] drops a start that finished after [allowStart], so logout is not undone.
 */
internal class SharedClient<T> {
    private val lock = Any()
    private val gate = Mutex()
    private var value: T? = null
    private var started = false
    private var generation = 0
    private var flight: CompletableDeferred<Result<Unit>>? = null

    fun get(open: () -> T): T = synchronized(lock) {
        value ?: open().also { value = it }
    }

    suspend fun start(open: () -> T, run: suspend (T) -> Result<Unit>): Result<Unit> {
        val current = get(open)
        val mine = CompletableDeferred<Result<Unit>>()
        val chosen = gate.withLock { claim(mine) } ?: return Result.success(Unit)
        if (!chosen.owner) return chosen.flight.await()
        return runFlight(current, mine, chosen.generation, run)
    }

    suspend fun allowStart() {
        gate.withLock {
            started = false
            generation += 1
            flight = null
        }
    }

    private fun claim(mine: CompletableDeferred<Result<Unit>>): FlightClaim? {
        if (started) return null
        val existing = flight
        if (existing != null) return FlightClaim(existing, owner = false, generation = generation)
        flight = mine
        return FlightClaim(mine, owner = true, generation = generation)
    }

    private class FlightClaim(
        val flight: CompletableDeferred<Result<Unit>>,
        val owner: Boolean,
        val generation: Int,
    )

    private suspend fun runFlight(
        current: T,
        mine: CompletableDeferred<Result<Unit>>,
        generationAtStart: Int,
        run: suspend (T) -> Result<Unit>,
    ): Result<Unit> {
        val result = try {
            run(current)
        } catch (e: CancellationException) {
            failFlight(mine, e)
            throw e
        }
        finishFlight(mine, generationAtStart, result)
        return result
    }

    private suspend fun finishFlight(
        mine: CompletableDeferred<Result<Unit>>,
        generationAtStart: Int,
        result: Result<Unit>,
    ) {
        gate.withLock {
            if (result.isSuccess && generation == generationAtStart) started = true
            if (flight === mine) flight = null
        }
        mine.complete(result)
    }

    private suspend fun failFlight(mine: CompletableDeferred<Result<Unit>>, error: CancellationException) {
        gate.withLock { if (flight === mine) flight = null }
        mine.completeExceptionally(error)
    }
}
