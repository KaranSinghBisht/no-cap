package com.no_cap.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.no_cap.ui.common.motion.motionSpring
import com.no_cap.ui.common.motion.popIn
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens

@Composable
fun LoudCard(
    modifier: Modifier = Modifier,
    enterKey: String? = null,
    delayMs: Int = 0,
    content: @Composable ColumnScope.() -> Unit,
) {
    val progress = if (enterKey == null) 1f else motionSpring(enterKey, delayMs)
    Column(
        modifier.fillMaxWidth().popIn(progress).loudPlate().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(NoCapDimens.gap),
        content = content,
    )
}

@Composable
fun ZigzagCard(
    modifier: Modifier = Modifier,
    enterKey: String? = null,
    delayMs: Int = 0,
    content: @Composable ColumnScope.() -> Unit,
) {
    val progress = if (enterKey == null) 1f else motionSpring(enterKey, delayMs)
    Column(
        modifier.fillMaxWidth().popIn(progress).zigzagPlate().padding(start = 14.dp, top = 14.dp, end = 14.dp + NoCapDimens.shadow, bottom = 14.dp + NoCapDimens.toothH + NoCapDimens.shadow),
        verticalArrangement = Arrangement.spacedBy(NoCapDimens.gap),
        content = content,
    )
}

private fun Modifier.zigzagPlate(): Modifier = drawBehind {
    val drop = NoCapDimens.shadow.toPx()
    val tooth = NoCapDimens.toothH.toPx()
    val peak = tooth * (8.5f / 11f)
    val radius = NoCapDimens.cardRadius.toPx()
    val width = size.width - drop
    val body = (size.height - drop - tooth).coerceAtLeast(radius)
    val path = zigzagPath(width, body, radius, NoCapDimens.toothW.toPx(), peak)
    val shadow = Path().apply { addPath(path, Offset(drop, drop)) }
    drawPath(shadow, NoCapColors.ink)
    drawPath(path, NoCapColors.surface)
    drawPath(path, NoCapColors.ink, style = Stroke(NoCapDimens.border.toPx(), join = StrokeJoin.Miter))
}
