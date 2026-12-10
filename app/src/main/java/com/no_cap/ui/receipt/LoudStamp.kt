package com.no_cap.ui.receipt

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType

/** A static stamp in the Loud look: ink border, offset shadow, tilted condensed caps. */
@Composable
fun LoudStamp(
    text: String,
    modifier: Modifier = Modifier,
    fill: Color = NoCapColors.highlight,
    compact: Boolean = false,
) {
    val style = if (compact) NoCapType.stamp.copy(fontSize = 12.sp, lineHeight = 14.sp) else NoCapType.stamp
    val padH = if (compact) 6.dp else 11.dp
    val padV = if (compact) 4.dp else 7.dp
    Text(
        text,
        style = style,
        color = NoCapColors.ink,
        textAlign = TextAlign.Center,
        modifier = modifier
            .graphicsLayer { rotationZ = -6f }
            .drawBehind {
                val drop = 3.dp.toPx()
                val radius = NoCapDimens.stampRadius.toPx()
                drawRoundRect(
                    NoCapColors.ink,
                    Offset(drop, drop),
                    Size(size.width - drop, size.height - drop),
                    CornerRadius(radius, radius),
                )
            }
            .padding(end = 3.dp, bottom = 3.dp)
            .border(NoCapDimens.border, NoCapColors.ink, RoundedCornerShape(NoCapDimens.stampRadius))
            .background(fill, RoundedCornerShape(NoCapDimens.stampRadius))
            .padding(horizontal = padH, vertical = padV),
    )
}
