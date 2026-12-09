package com.no_cap.ui.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.no_cap.WalletUiState
import com.solanamobile.seekerconnect.compose.SeekerConnectButton

@Composable
fun WalletTab(
    wallet: WalletUiState,
    you: YouGradedUi,
    onConnect: () -> Unit,
    onSignMessage: () -> Unit,
    onSignIn: () -> Unit,
    onDisconnect: () -> Unit,
    onGrade: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val connectOnly = wallet.address == null && you.phase is YouPhase.SignedOut && you.notice == null
    if (connectOnly) {
        WalletScreen(wallet, onConnect, onSignMessage, onDisconnect, modifier)
        return
    }
    val busy = wallet.isLoading || you.phase is YouPhase.SigningIn || you.phase is YouPhase.Grading
    Column(modifier.fillMaxSize()) {
        AccountHeader(wallet, you, busy, onConnect, onSignMessage, onDisconnect)
        YouGradedScreen(you, onGrade, onSignIn, Modifier.weight(1f).fillMaxWidth())
    }
}

@Composable
private fun AccountHeader(
    wallet: WalletUiState,
    you: YouGradedUi,
    busy: Boolean,
    onConnect: () -> Unit,
    onSignMessage: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(WalletStyle.padding),
        verticalArrangement = Arrangement.spacedBy(WalletStyle.gap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("No Cap + Seeker Connect", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        HeaderActions(wallet, sessionAddress(you.phase), busy, onConnect, onSignMessage, onDisconnect)
        wallet.message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun HeaderActions(
    wallet: WalletUiState,
    session: String?,
    busy: Boolean,
    onConnect: () -> Unit,
    onSignMessage: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val address = wallet.address
    when {
        address != null -> {
            Text("Connected: ${address.take(4)}…${address.takeLast(4)}", style = MaterialTheme.typography.bodyLarge)
            Button(onClick = onSignMessage, enabled = !busy) { Text("Sign message") }
            OutlinedButton(onClick = onDisconnect, enabled = !busy) { Text("Disconnect") }
        }
        session != null -> {
            Text("Signed in: ${session.take(4)}…${session.takeLast(4)}", style = MaterialTheme.typography.bodyLarge)
            OutlinedButton(onClick = onDisconnect, enabled = !busy) { Text("Disconnect") }
        }
        else -> SeekerConnectButton(onClick = onConnect, enabled = !busy)
    }
}
