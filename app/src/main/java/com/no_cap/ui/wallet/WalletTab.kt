package com.no_cap.ui.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.dp
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.common.LoudScreen
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType
import com.solanamobile.seekerconnect.compose.SeekerConnectButton
import java.util.Locale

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
    LoudScreen(modifier) {
        if (sessionAddress(you.phase) == null) {
            SignInCard(you, onSignIn, Modifier.fillMaxSize())
        } else {
            SignedInBar(onDisconnect)
            YouGradedScreen(you, onGrade, onSignIn, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun SignInCard(you: YouGradedUi, onSignIn: () -> Unit, modifier: Modifier) {
    val signing = you.phase is YouPhase.SigningIn
    Box(modifier.padding(NoCapDimens.screenPad), contentAlignment = Alignment.Center) {
        LoudCard {
            Text(SIGN_IN_COPY, style = WalletStyle.largeStyle(), textAlign = TextAlign.Center, color = NoCapColors.ink)
            if (signing) SigningIn() else SeekerConnectButton(onClick = onSignIn)
            you.notice?.let { Text(it, color = NoCapColors.redInk, style = WalletStyle.smallStyle(), textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun SigningIn() {
    Text("Signing in…", style = WalletStyle.bodyStyle(), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    CircularProgressIndicator(color = NoCapColors.ink)
}

@Composable
private fun SignedInBar(onDisconnect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = NoCapDimens.screenPad, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("You, graded".uppercase(Locale.US), style = NoCapType.heading.copy(color = NoCapColors.onGround))
        InkButton("Disconnect", onClick = onDisconnect, filled = true)
    }
}
