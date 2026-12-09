package com.no_cap.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens

/** Desk, then the ruled sheet with its double ink frame. */
@Composable
fun PaperSheet(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .background(NoCapColors.desk)
            .padding(NoCapDimens.sheetOuter),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .reportFrame()
                .ruledPaper()
                .padding(horizontal = NoCapDimens.sheetPad, vertical = NoCapDimens.sheetOuter),
            content = content,
        )
    }
}

private fun Modifier.reportFrame(): Modifier = this
    .drawBehind {
        val drop = 6.dp.toPx()
        drawRect(Color.Black.copy(alpha = 0.12f), Offset(0f, drop), Size(size.width, size.height))
    }
    .border(NoCapDimens.frameOuter, NoCapColors.ink)
    .padding(NoCapDimens.frameGap)
    .border(NoCapDimens.frameInner, NoCapColors.ink)
    .background(NoCapColors.paper)

private fun Modifier.ruledPaper(): Modifier = drawBehind {
    val gap = NoCapDimens.ruleGap.toPx()
    val stroke = NoCapDimens.ruleStroke.toPx()
    if (gap <= 0f) return@drawBehind
    var y = gap
    while (y < size.height) {
        drawLine(NoCapColors.ruleFaint, Offset(0f, y), Offset(size.width, y), stroke)
        y += gap
    }
}
