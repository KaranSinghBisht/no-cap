package com.no_cap.ui.share

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.no_cap.ui.theme.NoCapColors

@Composable
fun ShareReceiptCapture(
    data: ShareCardData,
    active: Boolean,
    onResult: (ImageBitmap?) -> Unit,
) {
    val layer = rememberGraphicsLayer()
    var size by remember { mutableStateOf(IntSize.Zero) }

    Box(
        Modifier
            .alpha(0f)
            .fillMaxWidth()
            .onSizeChanged { size = it }
            // Recording comes before the ground and the margin, so the picture includes both, and the seal
            // and the shadow, which reach past the receipt, are not cut off.
            .drawWithContent {
                if (size.width > 0 && size.height > 0) {
                    layer.record(size = size) {
                        this@drawWithContent.drawContent()
                    }
                }
                drawLayer(layer)
            }
            .background(NoCapColors.ground)
            .padding(horizontal = 26.dp, vertical = 24.dp),
    ) {
        ShareReceiptCard(data, Tilt.Pleasant, frozen = true)
    }

    LaunchedEffect(active, size) {
        if (!active || size.width <= 0 || size.height <= 0) return@LaunchedEffect
        runCatching { layer.toImageBitmap() }
            .onSuccess { onResult(it) }
            .onFailure { onResult(null) }
    }
}