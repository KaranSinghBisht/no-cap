package com.no_cap.ui.wallet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.common.LoudScreen
import com.no_cap.ui.common.shortMint
import com.no_cap.ui.receipt.LoudStamp
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType
import com.solanamobile.seekerconnect.compose.SeekerConnectButton

private const val SIGN_IN_COPY =
    "Grade your own buys. Sign in with your wallet: it proves the wallet is yours, costs nothing and moves no funds."

@Composable
fun WalletTab(
    you: YouGradedUi,
    onSignIn: () -> Unit,
    onDisconnect: () -> Unit,
    onGrade: () -> Unit,
    onSession: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val signedIn = sessionAddress(you.phase) != null
    val showing = you.sample as? SampleUi.Showing
    val sampleModel: WalletViewModel? = if (LocalInspectionMode.current) null else viewModel()
    val onSample: () -> Unit = { if (sampleModel != null) sampleModel.showSample() }
    val onBack: () -> Unit = { if (sampleModel != null) sampleModel.backToMyWallet() }
    LaunchedEffect(signedIn) {
        if (signedIn) onSession()
    }
    LoudScreen(modifier) {
        WalletTitle(if (signedIn) onDisconnect else null, sample = showing != null)
        when {
            showing != null -> SampleGraded(showing, onBack, Modifier.weight(1f).fillMaxWidth())
            signedIn -> {
                SeekerMarks(you)
                YouGradedScreen(you, onGrade, onSignIn, Modifier.weight(1f).fillMaxWidth(), onSample)
            }
            else -> SignInCard(you, onSignIn, onSample, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun WalletTitle(onDisconnect: (() -> Unit)?, sample: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = NoCapDimens.screenPad, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("YOU, GRADED", style = NoCapType.heading.copy(color = NoCapColors.onGround))
            if (sample) LoudStamp(SAMPLE_WALLET_STICKER, fill = NoCapColors.highlight, compact = true)
        }
        if (onDisconnect != null) InkButton("Disconnect", onClick = onDisconnect, filled = true)
    }
}

@Composable
private fun SeekerMarks(you: YouGradedUi) {
    if (!you.seekerHolder && you.seekerSkr <= 0L) return
    Column(
        Modifier.fillMaxWidth().padding(horizontal = NoCapDimens.screenPad),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (you.seekerHolder) GenesisRow(sessionAddress(you.phase))
        if (you.seekerSkr > 0L) Text(formatSkr(you.seekerSkr), style = NoCapType.eyebrow.copy(color = NoCapColors.onGround))
    }
}

@Composable
private fun GenesisRow(address: String?) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (address != null) Text(shortMint(address), style = NoCapType.eyebrow.copy(color = NoCapColors.onGround))
        LoudStamp("SEEKER GENESIS HOLDER", compact = true)
    }
}

@Composable
private fun SignInCard(you: YouGradedUi, onSignIn: () -> Unit, onSample: () -> Unit, modifier: Modifier) {
    val signing = you.phase is YouPhase.SigningIn
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(NoCapDimens.screenPad),
        verticalArrangement = Arrangement.spacedBy(WalletStyle.gap),
    ) {
        LoudCard {
            Text(SIGN_IN_COPY, style = WalletStyle.largeStyle(), textAlign = TextAlign.Center, color = NoCapColors.ink)
            if (signing) SigningIn() else SeekerConnect(onSignIn)
            you.notice?.let { Text(it, color = NoCapColors.redInk, style = WalletStyle.smallStyle(), textAlign = TextAlign.Center) }
        }
        SampleStatus(you.sample, onSample)
    }
}

/** The Seeker button is black and paints its label with the theme type colour, which is ink. */
@Composable
private fun SeekerConnect(onClick: () -> Unit) {
    val white = Color.White
    val scheme = MaterialTheme.colorScheme.copy(
        onSurface = white,
        onSurfaceVariant = white,
        onPrimary = white,
        onSecondary = white,
    )
    MaterialTheme(colorScheme = scheme, typography = whiteLabels(MaterialTheme.typography), shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(LocalContentColor provides white) {
            SeekerConnectButton(onClick = onClick)
        }
    }
}

private fun whiteLabels(type: Typography) = type.copy(
    labelLarge = type.labelLarge.copy(color = Color.White),
    labelMedium = type.labelMedium.copy(color = Color.White),
    labelSmall = type.labelSmall.copy(color = Color.White),
    bodyLarge = type.bodyLarge.copy(color = Color.White),
    bodyMedium = type.bodyMedium.copy(color = Color.White),
    bodySmall = type.bodySmall.copy(color = Color.White),
    titleMedium = type.titleMedium.copy(color = Color.White),
    titleSmall = type.titleSmall.copy(color = Color.White),
)

@Composable
private fun SigningIn() {
    Text("Signing in…", style = WalletStyle.bodyStyle(), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    CircularProgressIndicator(color = NoCapColors.ink)
}
