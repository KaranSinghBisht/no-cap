package com.no_cap.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import kotlin.math.roundToInt

/** White plate, ink border, hard offset shadow. The shadow sits inside the layout. */
fun Modifier.loudPlate(
    radius: Dp = NoCapDimens.cardRadius,
    shadow: Dp = NoCapDimens.shadow,
    border: Dp = NoCapDimens.border,
    fill: Color = NoCapColors.surface,
): Modifier {
    val shaped = RoundedCornerShape(radius)
    val withShadow = if (shadow > 0.dp) {
        drawBehind {
            val drop = shadow.toPx()
            val corner = radius.toPx()
            drawRoundRect(
                color = NoCapColors.ink,
                topLeft = Offset(drop, drop),
                size = Size(size.width - drop, size.height - drop),
                cornerRadius = CornerRadius(corner, corner),
            )
        }
    } else {
        this
    }
    return withShadow
        .padding(end = shadow, bottom = shadow)
        .border(border, NoCapColors.ink, shaped)
        .background(fill, shaped)
}

/** Torn bottom edge. [bodyBottom] is the y where the teeth start. Peak is 8.5 of the 11-tall tooth. */
fun zigzagPath(width: Float, bodyBottom: Float, radius: Float, toothW: Float, peak: Float): Path {
    val path = Path()
    val r = radius.coerceAtMost(width / 2f).coerceAtMost((bodyBottom / 2f).coerceAtLeast(0f))
    val teeth = (width / toothW).roundToInt().coerceAtLeast(1)
    val step = width / teeth
    path.moveTo(r, 0f)
    path.lineTo(width - r, 0f)
    path.quadraticTo(width, 0f, width, r)
    path.lineTo(width, bodyBottom)
    var x = width
    repeat(teeth) {
        val next = x - step
        path.lineTo(x - step / 2f, bodyBottom + peak)
        path.lineTo(next, bodyBottom)
        x = next
    }
    path.lineTo(0f, r)
    path.quadraticTo(0f, 0f, r, 0f)
    path.close()
    return path
}
