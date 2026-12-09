package com.no_cap.telegramtest

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.no_cap.BuildConfig
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.SourceState
import com.no_cap.telegram.tdlib.TdlibConfig
import com.no_cap.telegram.tdlib.TdlibSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi

data class TelegramTestUi(
    val tdlibVersion: String? = null,
    val serverReached: Boolean? = null,
    val state: SourceState = SourceState.Starting,
    val groups: List<GroupInfo> = emptyList(),
    val error: String? = null,
)

/**
 * Milestone 1 check for Telegram: TDLib loads, reaches Telegram's *test* servers, logs in a throwaway test
 * account and lists its groups. Debug builds only; never pointed at a real account.
 */
class TelegramTestViewModel(application: Application) : AndroidViewModel(application) {
    private val _ui = MutableStateFlow(TelegramTestUi())
    val ui: StateFlow<TelegramTestUi> = _ui.asStateFlow()
    private var source: TdlibSource? = null

    fun start() {
        if (source != null) return
        _ui.update { it.copy(tdlibVersion = readVersion()) }
        val config = try {
            TdlibConfig.create(
                getApplication(), BuildConfig.TG_TEST_API_ID, BuildConfig.TG_TEST_API_HASH,
                useTestDc = true, appVersion = BuildConfig.VERSION_NAME,
            )
        } catch (e: IllegalArgumentException) {
            _ui.update { it.copy(error = e.message) }
            return
        }
        val created = TdlibSource(config).also { source = it }
        viewModelScope.launch { created.state.collect { state -> _ui.update { it.copy(state = state) } } }
        viewModelScope.launch {
            created.ping()
                .onSuccess { _ui.update { it.copy(serverReached = true) } }
                .onFailure { e -> _ui.update { it.copy(serverReached = false, error = e.message) } }
        }
    }

    fun submitPhone(phone: String) = act { it.submitPhone(phone.trim()) }
    fun submitCode(code: String) = act { it.submitCode(code.trim()) }
    fun submitPassword(password: String) = act { it.submitPassword(password) }
    fun registerTestAccount() = act { it.registerTestAccount("No Cap test") }

    fun loadGroups() = viewModelScope.launch {
        val current = source ?: return@launch
        runCatching { current.groups() }
            .onSuccess { groups -> _ui.update { it.copy(groups = groups, error = null) } }
            .onFailure { e -> _ui.update { it.copy(error = e.message) } }
    }

    private fun act(step: suspend (TdlibSource) -> Result<Unit>) = viewModelScope.launch {
        val current = source ?: return@launch
        step(current).onFailure { e -> _ui.update { it.copy(error = e.message) } }
            .onSuccess { _ui.update { it.copy(error = null) } }
    }

    private fun readVersion(): String = try {
        (Client.execute(TdApi.GetOption("version")) as? TdApi.OptionValueString)?.value ?: "unknown"
    } catch (e: Client.ExecutionException) {
        "unavailable: ${e.error.message}"
    }
}
