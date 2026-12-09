package com.no_cap.ui.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.no_cap.WalletUiState
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.PaperSheet
import com.no_cap.ui.theme.NoCapColors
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
    PaperSheet(modifier) {
        if (connectOnly) {
            WalletScreen(wallet, onConnect, onSignMessage, onDisconnect, Modifier.fillMaxSize())
            return@PaperSheet
        }
        val busy = wallet.isLoading || you.phase is YouPhase.SigningIn || you.phase is YouPhase.Grading
        Column(Modifier.fillMaxSize()) {
            AccountHeader(wallet, you, busy, onConnect, onSignMessage, onDisconnect)
            YouGradedScreen(you, onGrade, onSignIn, Modifier.weight(1f).fillMaxWidth())
        }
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
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WalletStyle.gap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("No Cap + Seeker Connect", style = WalletStyle.titleStyle(), textAlign = TextAlign.Center, color = NoCapColors.ink)
        HeaderActions(wallet, sessionAddress(you.phase), busy, onConnect, onSignMessage, onDisconnect)
        wallet.message?.let { Text(it, style = WalletStyle.smallStyle(), textAlign = TextAlign.Center) }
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
        address != null -> ConnectedActions(address, busy, onSignMessage, onDisconnect)
        session != null -> SignedInActions(session, busy, onDisconnect)
        else -> SeekerConnectButton(onClick = onConnect, enabled = !busy)
    }
}

@Composable
private fun ConnectedActions(address: String, busy: Boolean, onSignMessage: () -> Unit, onDisconnect: () -> Unit) {
    Text("Connected: ${address.take(4)}…${address.takeLast(4)}", style = WalletStyle.largeStyle())
    InkButton("Sign message", onClick = onSignMessage, enabled = !busy)
    InkButton("Disconnect", onClick = onDisconnect, filled = false, enabled = !busy)
}

@Composable
private fun SignedInActions(session: String, busy: Boolean, onDisconnect: () -> Unit) {
    Text("Signed in: ${session.take(4)}…${session.takeLast(4)}", style = WalletStyle.largeStyle())
    InkButton("Disconnect", onClick = onDisconnect, filled = false, enabled = !busy)
}
