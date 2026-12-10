package com.no_cap.ui.call

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import com.no_cap.ui.theme.NoCapColors

internal fun DrawScope.drawChartMarks(
    layout: ChartLayout,
    plot: Rect,
    colors: ChartColors,
    sizes: ChartSizes,
    measurer: TextMeasurer,
    tagStyle: TextStyle,
) {
    drawPostLine(layout, plot, colors)
    drawEntryGuide(layout, plot, colors, sizes)
    drawLatestDot(layout, plot, colors, sizes)
    drawHorizonTags(layout, plot, measurer, tagStyle)
}

private fun DrawScope.drawPostLine(layout: ChartLayout, plot: Rect, colors: ChartColors) {
    val post = layout.marks.firstOrNull { it.kind == MarkKind.POST } ?: return
    val x = plot.pxX(post.x)
    val dots = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()))
    drawLine(colors.post, Offset(x, plot.top), Offset(x, plot.bottom), 1.2.dp.toPx(), pathEffect = dots)
}

private fun DrawScope.drawEntryGuide(layout: ChartLayout, plot: Rect, colors: ChartColors, sizes: ChartSizes) {
    val entry = layout.marks.firstOrNull { it.kind == MarkKind.ENTRY && it.y != null } ?: return
    val y = entry.y ?: return
    val center = Offset(plot.pxX(entry.x), plot.pxY(y))
    val dash = PathEffect.dashPathEffect(floatArrayOf(sizes.dashOn.toPx(), sizes.dashOff.toPx()))
    drawLine(colors.post, Offset(plot.left, center.y), Offset(plot.right, center.y), 1.6.dp.toPx(), pathEffect = dash)
    val radius = sizes.entry.toPx()
    drawCircle(Color.White, radius + 1.5.dp.toPx(), center)
    drawCircle(colors.entry, radius, center)
}

private fun DrawScope.drawLatestDot(layout: ChartLayout, plot: Rect, colors: ChartColors, sizes: ChartSizes) {
    val last = layout.points.lastOrNull() ?: return
    val center = Offset(plot.pxX(last.x), plot.pxY(last.y))
    val radius = sizes.horizon.toPx()
    drawCircle(Color.White, radius + 1.5.dp.toPx(), center)
    drawCircle(colors.line, radius, center)
}

private fun DrawScope.drawHorizonTags(layout: ChartLayout, plot: Rect, measurer: TextMeasurer, style: TextStyle) {
    for (mark in layout.marks) {
        if (mark.kind != MarkKind.HORIZON) continue
        val y = mark.y ?: continue
        drawInkTag(mark.label, Offset(plot.pxX(mark.x), plot.pxY(y)), plot, measurer, style)
    }
}

private fun DrawScope.drawInkTag(text: String, anchor: Offset, plot: Rect, measurer: TextMeasurer, style: TextStyle) {
    val measured = measurer.measure(text, style, softWrap = false, maxLines = 1)
    val padX = 4.dp.toPx()
    val padY = 1.5.dp.toPx()
    val width = measured.size.width + padX * 2
    val height = measured.size.height + padY * 2
    val origin = tagOrigin(anchor, width, height, plot)
    drawLine(NoCapColors.ink, anchor, Offset(origin.x + width / 2f, origin.y + height / 2f), 1.4.dp.toPx())
    drawRoundRect(NoCapColors.ink, origin, Size(width, height), CornerRadius(height / 2f, height / 2f))
    drawText(measured, Color.White, origin + Offset(padX, padY))
}

private fun tagOrigin(anchor: Offset, width: Float, height: Float, plot: Rect): Offset {
    val gap = 8f
    var left = anchor.x + gap
    var top = anchor.y - height - gap
    if (left + width > plot.right) left = anchor.x - width - gap
    if (top < plot.top) top = anchor.y + gap
    val maxLeft = (plot.right - width).coerceAtLeast(plot.left)
    val maxTop = (plot.bottom - height).coerceAtLeast(plot.top)
    return Offset(left.coerceIn(plot.left, maxLeft), top.coerceIn(plot.top, maxTop))
}
