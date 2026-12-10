package com.no_cap.ui.share

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import kotlin.math.roundToInt

/** Torn zigzag top and bottom, ink border, hard shadow. */
fun Modifier.receiptPlate(shadowShiftX: Float = 0f, shadowShiftY: Float = 0f): Modifier {
    val drop = NoCapDimens.shadow
    val toothH = NoCapDimens.toothH
    return padding(
        top = toothH,
        end = drop,
        bottom = toothH + drop,
    ).drawBehind {
        val dropPx = drop.toPx()
        val tooth = toothH.toPx()
        val peak = tooth * (8.5f / 11f)
        val radius = NoCapDimens.cardRadius.toPx()
        val toothW = NoCapDimens.toothW.toPx()
        val width = size.width - dropPx
        val bodyHeight = (size.height - dropPx - tooth * 2f).coerceAtLeast(radius * 2f)
        val path = receiptZigzagPath(width, bodyHeight, radius, toothW, peak, tooth)
        val shadow = Path().apply { addPath(path, Offset(dropPx + shadowShiftX, dropPx + shadowShiftY)) }
        drawPath(shadow, NoCapColors.ink)
        drawPath(path, NoCapColors.surface)
        drawPath(path, NoCapColors.ink, style = Stroke(NoCapDimens.border.toPx(), join = StrokeJoin.Miter))
    }
}

private fun receiptZigzagPath(
    width: Float,
    bodyHeight: Float,
    radius: Float,
    toothW: Float,
    peak: Float,
    tooth: Float,
): Path {
    val topY = tooth
    val bottomY = topY + bodyHeight
    val r = radius.coerceAtMost(width / 2f).coerceAtMost(bodyHeight / 2f)
    val teeth = (width / toothW).roundToInt().coerceAtLeast(1)
    val step = width / teeth
    val path = Path()
    var x = 0f
    path.moveTo(0f, topY)
    repeat(teeth) {
        val mid = x + step / 2f
        val next = x + step
        path.lineTo(mid, topY - peak)
        path.lineTo(next, topY)
        x = next
    }
    path.lineTo(width - r, topY)
    path.quadraticTo(width, topY, width, topY + r)
    path.lineTo(width, bottomY - r)
    path.quadraticTo(width, bottomY, width - r, bottomY)
    x = width
    repeat(teeth) {
        val next = x - step
        path.lineTo(x - step / 2f, bottomY + peak)
        path.lineTo(next, bottomY)
        x = next
    }
    path.lineTo(r, bottomY)
    path.quadraticTo(0f, bottomY, 0f, bottomY - r)
    path.lineTo(0f, topY + r)
    path.quadraticTo(0f, topY, r, topY)
    path.close()
    return path
}