package com.no_cap.ui.receipt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.no_cap.data.store.StoredReceipt
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapType

@Composable
internal fun ReceiptPanel(
    ui: ReceiptUi,
    signedIn: Boolean,
    browserNote: String?,
    onStamp: () -> Unit,
    onView: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (ui) {
        ReceiptUi.Idle -> IdlePanel(signedIn, onStamp, modifier)
        is ReceiptUi.Working -> WorkingPanel(ui.line, modifier)
        is ReceiptUi.Done -> DonePanel(ui, browserNote, onView, modifier)
        is ReceiptUi.Stale -> StalePanel(ui.previous, signedIn, onStamp, modifier)
        is ReceiptUi.Failed -> FailedPanel(ui.message, signedIn, onStamp, modifier)
    }
}

@Composable
private fun IdlePanel(signedIn: Boolean, onStamp: () -> Unit, modifier: Modifier) {
    LoudCard(modifier) {
        StampButton(signedIn, onStamp)
        FinePrint()
    }
}

@Composable
private fun StalePanel(previous: StoredReceipt, signedIn: Boolean, onStamp: () -> Unit, modifier: Modifier) {
    LoudCard(modifier) {
        Text(ReceiptCopy.stampedLine(previous.stampedAt, previous.inUsd, previous.outUsd), style = NoCapType.small)
        StampButton(signedIn, onStamp)
        FinePrint()
    }
}

@Composable
private fun FailedPanel(message: String, signedIn: Boolean, onStamp: () -> Unit, modifier: Modifier) {
    LoudCard(modifier) {
        Text(message, color = NoCapColors.redInk, style = NoCapType.body)
        StampButton(signedIn, onStamp)
    }
}

@Composable
private fun WorkingPanel(line: String, modifier: Modifier) {
    LoudCard(modifier) {
        Text(line, style = NoCapType.body)
    }
}

@Composable
private fun DonePanel(ui: ReceiptUi.Done, browserNote: String?, onView: (String) -> Unit, modifier: Modifier) {
    val receipt = ui.receipt
    LoudCard(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LoudStamp(ReceiptCopy.ON_SOLANA)
            Column {
                Text(ReceiptCopy.shortSignature(receipt.signature), style = NoCapType.eyebrow.copy(color = NoCapColors.ink))
                if (receipt.cluster == "devnet") Text("devnet", style = NoCapType.small)
            }
        }
        if (ui.stillConfirming) Text(ReceiptCopy.STILL_CONFIRMING, style = NoCapType.small)
        Text(receipt.memo, style = NoCapType.eyebrow.copy(color = NoCapColors.ink))
        InkButton("VIEW", onClick = { onView(receipt.explorerUrl) })
        browserNote?.let { Text(it, color = NoCapColors.redInk, style = NoCapType.small) }
    }
}

@Composable
private fun StampButton(signedIn: Boolean, onStamp: () -> Unit) {
    val label = if (signedIn) ReceiptCopy.STAMP else ReceiptCopy.CONNECT
    InkButton(label, onClick = onStamp, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun FinePrint() {
    Text(ReceiptCopy.FINE_PRINT, style = NoCapType.small)
}
