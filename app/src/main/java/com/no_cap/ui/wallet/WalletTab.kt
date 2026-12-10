package com.no_cap.ui.wallet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import com.no_cap.ui.common.PaperSheet
import com.no_cap.ui.theme.NoCapColors
import com.solanamobile.seekerconnect.compose.SeekerConnectButton

private const val SIGN_IN_COPY =
    "Grade your own buys. Sign in with your wallet: it proves the wallet is yours, costs nothing and moves no funds."

@Composable
fun WalletTab(
    you: YouGradedUi,
    onSignIn: () -> Unit,
    onDisconnect: () -> Unit,
    onGrade: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PaperSheet(modifier) {
        if (sessionAddress(you.phase) == null) {
            SignInCard(you, onSignIn, Modifier.fillMaxSize())
        } else {
            Column(Modifier.fillMaxSize()) {
                SignedInBar(onDisconnect)
                YouGradedScreen(you, onGrade, onSignIn, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SignInCard(you: YouGradedUi, onSignIn: () -> Unit, modifier: Modifier) {
    val signing = you.phase is YouPhase.SigningIn
    Column(
        modifier.padding(horizontal = WalletStyle.padding),
        verticalArrangement = Arrangement.spacedBy(WalletStyle.gap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(SIGN_IN_COPY, style = WalletStyle.largeStyle(), textAlign = TextAlign.Center, color = NoCapColors.ink)
        if (signing) SigningIn() else SeekerConnectButton(onClick = onSignIn)
        you.notice?.let { Text(it, color = NoCapColors.redInk, style = WalletStyle.smallStyle(), textAlign = TextAlign.Center) }
    }
}

@Composable
private fun SigningIn() {
    Text("Signing in…", style = WalletStyle.bodyStyle(), textAlign = TextAlign.Center)
    CircularProgressIndicator(color = NoCapColors.ink)
}

@Composable
private fun SignedInBar(onDisconnect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = WalletStyle.gap),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("You, graded", style = WalletStyle.titleStyle(), color = NoCapColors.ink)
        Text(
            "Disconnect",
            style = WalletStyle.smallStyle().copy(textDecoration = TextDecoration.Underline),
            modifier = Modifier.clickable(onClick = onDisconnect).padding(WalletStyle.gap),
        )
    }
}
