package com.no_cap.ui.share

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.theme.NoCapColors
import kotlinx.coroutines.launch

internal const val SHARE_BUTTON = "SHARE THE RECEIPT"

/**
 * The share button under a graded result. [load] is asked each time it is tapped, so a stamp made a moment
 * ago is on the card. The card opens over the whole screen.
 */
@Composable
fun ShareAction(load: suspend () -> ShareCardData, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var card by remember { mutableStateOf<ShareCardData?>(null) }
    InkButton(
        SHARE_BUTTON,
        onClick = { scope.launch { card = load() } },
        filled = false,
        modifier = modifier.fillMaxWidth(),
    )
    val shown = card ?: return
    Dialog(
        onDismissRequest = { card = null },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(NoCapColors.ground).systemBarsPadding()) {
            ShareCardScreen(shown, onClose = { card = null })
        }
    }
}
