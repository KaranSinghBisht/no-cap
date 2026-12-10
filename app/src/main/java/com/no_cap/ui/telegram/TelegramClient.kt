package com.no_cap.ui.telegram

import android.content.Context
import com.no_cap.data.api.TelegramCredentials
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.MessageSource
import com.no_cap.telegram.SourceState
import com.no_cap.telegram.tdlib.TdlibConfig
import com.no_cap.telegram.tdlib.TdlibSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One TDLib session for the user's own groups.
 * Phone numbers and codes are passed straight through to TDLib and are not kept on this object.
 */
class TelegramClient(
    private val context: Context,
    private val fetchConfig: suspend () -> TelegramCredentials,
    private val useTestDc: Boolean,
    private val appVersion: String,
) {
    private val gate = Mutex()
    private val _state = MutableStateFlow<SourceState>(SourceState.SignedOut)
    val state: StateFlow<SourceState> = _state.asStateFlow()
    private var source: TdlibSource? = null
    private var watch: Job? = null
    private var epoch = 0

    fun messages(): MessageSource? = source

    suspend fun start(scope: CoroutineScope): Result<Unit> = gate.withLock {
        if (source != null) return Result.success(Unit)
        _state.value = SourceState.Starting
        val credentials = try {
            fetchConfig()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val created = open(credentials).getOrElse { return Result.failure(it) }
        source = created
        watch(scope, created, epoch)
        return Result.success(Unit)
    }

    suspend fun submitPhone(phone: String): Result<Unit> = step { it.submitPhone(phone) }

    suspend fun submitCode(code: String): Result<Unit> = step { it.submitCode(code) }

    suspend fun submitPassword(password: String): Result<Unit> = step { it.submitPassword(password) }

    suspend fun groups(): List<GroupInfo> {
        val current = source ?: throw IllegalStateException("Telegram isn't connected")
        return current.groups()
    }

    /** A public channel or supergroup by name. Does not join it. */
    suspend fun findPublic(raw: String): Result<GroupInfo> {
        val current = source ?: return Result.failure(IllegalStateException("Telegram isn't connected"))
        return current.findPublic(raw)
    }

    suspend fun firstName(): Result<String> {
        val current = source ?: return Result.failure(IllegalStateException("Telegram isn't connected"))
        return current.firstName()
    }

    suspend fun disconnect(): Result<Unit> = gate.withLock {
        epoch++
        watch?.cancel()
        watch = null
        val current = source
        source = null
        _state.value = SourceState.SignedOut
        if (current == null) return Result.success(Unit)
        return try {
            current.disconnect()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun open(credentials: TelegramCredentials): Result<TdlibSource> = try {
        val config = TdlibConfig.create(context, credentials.apiId, credentials.apiHash, useTestDc, appVersion)
        Result.success(TdlibSource(config))
    } catch (e: IllegalArgumentException) {
        Result.failure(e)
    } catch (e: LinkageError) {
        Result.failure(IllegalStateException("Telegram couldn't load", e))
    }

    private fun watch(scope: CoroutineScope, created: TdlibSource, stamp: Int) {
        watch?.cancel()
        watch = scope.launch {
            created.state.collect { if (stamp == epoch) _state.value = it }
        }
    }

    private suspend fun step(block: suspend (TdlibSource) -> Result<Unit>): Result<Unit> {
        val current = source ?: return Result.failure(IllegalStateException("Telegram isn't connected"))
        return block(current)
    }
}
