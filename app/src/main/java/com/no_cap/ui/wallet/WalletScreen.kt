package com.no_cap.ui.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.no_cap.WalletUiState
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapTheme
import com.solanamobile.seekerconnect.compose.SeekerConnectButton

/** The template's connect and "Sign message" demo, used before there is a session. */
@Composable
fun WalletScreen(
    state: WalletUiState,
    onConnect: () -> Unit,
    onSignMessage: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(WalletStyle.gap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("No Cap + Seeker Connect", style = WalletStyle.titleStyle(), textAlign = TextAlign.Center, color = NoCapColors.ink)
        WalletActions(state, onConnect, onSignMessage, onDisconnect)
        state.message?.let { Text(it, style = WalletStyle.smallStyle(), textAlign = TextAlign.Center) }
    }
}

@Composable
private fun WalletActions(
    state: WalletUiState,
    onConnect: () -> Unit,
    onSignMessage: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val address = state.address
    if (address == null) {
        SeekerConnectButton(onClick = onConnect, enabled = !state.isLoading)
        return
    }
    Text("Connected: ${address.take(4)}…${address.takeLast(4)}", style = WalletStyle.largeStyle())
    InkButton("Sign message", onClick = onSignMessage, enabled = !state.isLoading)
    InkButton("Disconnect", onClick = onDisconnect, filled = false, enabled = !state.isLoading)
}

@Preview(showBackground = true)
@Composable
private fun WalletScreenDisconnectedPreview() {
    NoCapTheme {
        WalletScreen(state = WalletUiState(), onConnect = {}, onSignMessage = {}, onDisconnect = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun WalletScreenConnectedPreview() {
    NoCapTheme {
        WalletScreen(
            state = WalletUiState(address = "Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU"),
            onConnect = {},
            onSignMessage = {},
            onDisconnect = {},
        )
    }
}
