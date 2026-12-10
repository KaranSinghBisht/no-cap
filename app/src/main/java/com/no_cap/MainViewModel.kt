package com.no_cap

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.no_cap.data.auth.SessionStore
import com.no_cap.ui.wallet.WalletClient
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.SeekerSignInPayload
import com.solanamobile.seekerconnect.SeekerSignInResult
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WalletUiState(
    val address: String? = null,
    val isLoading: Boolean = false,
    val message: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val dialogs = SeekerConnectDialogState()

    private val seekerConnect = SeekerConnect(
        SeekerConnectConfig(
            identity = DappIdentity("No Cap", BuildConfig.IDENTITY_URI, "favicon.ico"),
            chain = "solana:mainnet",
        ),
        MwaSeekerLink(application),
        SharedPreferencesAuthorizationCache(application),
        dialogs,
    )

    private val sessions = SessionStore(application)

    private val _uiState = MutableStateFlow(WalletUiState())
    val uiState: StateFlow<WalletUiState> = _uiState.asStateFlow()

    val wallet: WalletClient = object : WalletClient {
        override fun address(): String? = _uiState.value.address

        override suspend fun connect(host: ComponentActivity): String? =
            seekerConnect.connect(host).accounts.firstOrNull()?.address

        override suspend fun signIn(host: ComponentActivity, payload: SeekerSignInPayload): SeekerSignInResult =
            seekerConnect.signIn(host, payload)

        /** The wallet signs. The server adds the fee payer's signature and sends. */
        override suspend fun signTransaction(host: ComponentActivity, transaction: ByteArray): ByteArray =
            seekerConnect.signTransactions(host, listOf(transaction)).first()
    }

    init {
        seekerConnect.authorization
            .onEach { authorization -> _uiState.update { it.copy(address = authorization?.accounts?.first()?.address) } }
            .launchIn(viewModelScope)
        viewModelScope.launch { seekerConnect.restore() }
    }

    fun disconnect() = viewModelScope.launch {
        sessions.clear()
        perform { seekerConnect.disconnect(); null }
    }

    private suspend fun perform(action: suspend () -> String?) {
        _uiState.update { it.copy(isLoading = true, message = null) }
        try {
            val message = action()
            _uiState.update { it.copy(message = message) }
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(message = "Failed: ${e.code}") }
        } finally {
            _uiState.update { it.copy(isLoading = false) }
        }
    }
}
