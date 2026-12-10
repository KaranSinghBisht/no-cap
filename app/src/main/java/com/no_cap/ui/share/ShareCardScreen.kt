package com.no_cap.ui.share

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapTheme
import com.no_cap.ui.theme.NoCapType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ShareCardScreen(data: ShareCardData, onClose: () -> Unit) {
    val tilt by rememberTilt()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var capture by remember { mutableStateOf(false) }

    BackHandler(onBack = onClose)

    Box(Modifier.fillMaxSize().background(NoCapColors.ground)) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(NoCapDimens.screenPad),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ShareReceiptCard(data = data, tilt = tilt, frozen = false)
                Text("TILT YOUR PHONE", style = NoCapType.eyebrow.copy(color = NoCapColors.onGround))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InkButton("Share", onClick = {
                    error = null
                    scope.launch {
                        delay(1_300)
                        capture = true
                    }
                }, modifier = Modifier.weight(1f))
                InkButton("Close", onClick = onClose, filled = false, modifier = Modifier.weight(1f))
            }
            error?.let {
                Text(it, style = NoCapType.small, color = NoCapColors.loss, modifier = Modifier.fillMaxWidth())
            }
        }
        if (capture) {
            ShareReceiptCapture(
                data = data,
                active = capture,
                onResult = { bitmap ->
                    capture = false
                    if (bitmap == null) {
                        error = "Could not save the picture"
                        return@ShareReceiptCapture
                    }
                    val written = writeSharePng(context, bitmap)
                    written.fold(
                        onSuccess = { file ->
                            val msg = launchShare(context, file, shareCaption(data))
                            if (msg != null) error = msg
                        },
                        onFailure = { error = "Could not save the picture" },
                    )
                },
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF2B45FF, widthDp = 390, heightDp = 760)
@Composable
private fun PreviewCapShare() {
    NoCapTheme {
        ShareReceiptCard(SharePreviewData.cap, Tilt.Pleasant, frozen = true)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF2B45FF, widthDp = 390, heightDp = 800)
@Composable
private fun PreviewNoCapReceiptShare() {
    NoCapTheme {
        ShareReceiptCard(SharePreviewData.noCapReceipt, Tilt.Pleasant, frozen = true)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF2B45FF, widthDp = 390, heightDp = 760)
@Composable
private fun PreviewSampleShare() {
    NoCapTheme {
        ShareReceiptCard(SharePreviewData.sample, Tilt.Pleasant, frozen = true)
    }
}