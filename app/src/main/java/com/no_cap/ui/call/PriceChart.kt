package com.no_cap.ui.call

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp

@Composable
fun PriceChart(layout: ChartLayout, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val colors = CallStyle.chartColors()
    val sizes = CallStyle.sizes
    val labels = CallStyle.labelStyle()
    Canvas(modifier.fillMaxWidth().height(sizes.height)) {
        val plot = plotArea(sizes)
        if (plot.width <= 1f || plot.height <= 1f) return@Canvas
        drawPriceAxis(layout.priceTicks, plot, colors, labels, measurer, sizes)
        val taken = listOfNotNull(drawPostLine(layout, plot, colors, sizes, measurer, labels)).toMutableList()
        drawSeries(layout.points, plot, colors.line, sizes.line.toPx())
        drawDots(layout.marks, plot, colors, sizes, measurer, labels, taken)
        drawTimeAxis(layout.timeTicks, plot, colors.label, labels, measurer, sizes.labelGap.toPx())
    }
}

private fun DrawScope.plotArea(sizes: ChartSizes): Rect {
    val inset = sizes.inset.toPx()
    return Rect(inset + sizes.yAxis.toPx(), inset, size.width - inset, size.height - inset - sizes.xAxis.toPx())
}

private fun Rect.pxX(fraction: Double): Float = left + width * fraction.toFloat()

private fun Rect.pxY(fraction: Double): Float = bottom - height * fraction.toFloat()

private fun DrawScope.drawPriceAxis(
    ticks: List<FractionTick>,
    plot: Rect,
    colors: ChartColors,
    style: TextStyle,
    measurer: TextMeasurer,
    sizes: ChartSizes,
) {
    val gap = sizes.labelGap.toPx()
    for (tick in ticks) {
        val y = plot.pxY(tick.at)
        drawLine(colors.grid, Offset(plot.left, y), Offset(plot.right, y), strokeWidth = sizes.frame.toPx())
        val measured = measurer.measure(tick.label, style, softWrap = false, maxLines = 1)
        val width = measured.size.width.toFloat()
        val height = measured.size.height.toFloat()
        val left = (plot.left - gap - width).coerceAtLeast(0f)
        val top = (y - height / 2f).coerceIn(0f, (size.height - height).coerceAtLeast(0f))
        drawText(measured, colors.label, Offset(left, top))
    }
}

private fun DrawScope.drawPostLine(
    layout: ChartLayout,
    plot: Rect,
    colors: ChartColors,
    sizes: ChartSizes,
    measurer: TextMeasurer,
    style: TextStyle,
): Rect? {
    val mark = layout.marks.firstOrNull { it.kind == MarkKind.POST } ?: return null
    val x = plot.pxX(mark.x)
    drawLine(
        colors.post,
        Offset(x, plot.top),
        Offset(x, plot.bottom),
        strokeWidth = sizes.line.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(sizes.dashOn.toPx(), sizes.dashOff.toPx())),
    )
    val measured = measurer.measure(mark.label, style, softWrap = false, maxLines = 1)
    val topLeft = Offset(x + sizes.labelGap.toPx(), plot.top)
    drawText(measured, colors.post, topLeft)
    return Rect(topLeft, Size(measured.size.width.toFloat(), measured.size.height.toFloat()))
}

private fun DrawScope.drawSeries(
    points: List<FractionPoint>,
    plot: Rect,
    color: Color,
    stroke: Float,
) {
    if (points.size < 2) {
        val only = points.firstOrNull() ?: return
        drawCircle(color, stroke * 2f, Offset(plot.pxX(only.x), plot.pxY(only.y)))
        return
    }
    val path = Path()
    points.forEachIndexed { index, point ->
        val x = plot.pxX(point.x)
        val y = plot.pxY(point.y)
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color, style = Stroke(width = stroke))
}

private fun DrawScope.drawDots(
    marks: List<FractionMark>,
    plot: Rect,
    colors: ChartColors,
    sizes: ChartSizes,
    measurer: TextMeasurer,
    style: TextStyle,
    taken: MutableList<Rect>,
) {
    for (mark in marks) {
        if (mark.kind == MarkKind.POST) continue
        val y = mark.y ?: continue
        val center = Offset(plot.pxX(mark.x), plot.pxY(y))
        drawCircle(colorFor(mark.kind, colors), radiusFor(mark.kind, sizes).toPx(), center)
        if (mark.label.isEmpty()) continue
        drawMarkLabel(measurer, mark.label, center, style, colorFor(mark.kind, colors), sizes.labelGap.toPx(), taken)
    }
}

private fun DrawScope.drawMarkLabel(
    measurer: TextMeasurer,
    text: String,
    anchor: Offset,
    style: TextStyle,
    color: Color,
    gap: Float,
    taken: MutableList<Rect>,
) {
    val measured = measurer.measure(text, style, softWrap = false, maxLines = 1)
    val labelSize = Size(measured.size.width.toFloat(), measured.size.height.toFloat())
    val left = (anchor.x - labelSize.width / 2f).coerceIn(0f, (size.width - labelSize.width).coerceAtLeast(0f))
    val maxTop = (size.height - labelSize.height).coerceAtLeast(0f)
    // Above the dot if it fits, else below it; a label that would overlap one already drawn is left out.
    val spot = listOf(anchor.y - gap - labelSize.height, anchor.y + gap)
        .filter { it >= 0f }
        .map { Rect(Offset(left, it.coerceAtMost(maxTop)), labelSize) }
        .firstOrNull { candidate -> taken.none { it.overlaps(candidate) } } ?: return
    taken += spot
    drawText(measured, color, spot.topLeft)
}

private fun DrawScope.drawTimeAxis(
    ticks: List<FractionTick>,
    plot: Rect,
    color: Color,
    style: TextStyle,
    measurer: TextMeasurer,
    gap: Float,
) {
    val placed = ticks.map { tick ->
        val width = measurer.measure(tick.label, style, softWrap = false, maxLines = 1).size.width.toFloat()
        val left = (plot.pxX(tick.at) - width / 2f).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
        PlacedLabel(tick.label, left, width)
    }
    val top = plot.bottom + gap
    for (label in placeLabels(placed, gap)) {
        val measured = measurer.measure(label.text, style, softWrap = false, maxLines = 1)
        drawText(measured, color, Offset(label.left, top))
    }
}

private data class PlacedLabel(val text: String, val left: Float, val width: Float)

/** Keeps the first tick, the last tick, and any in between that do not collide. */
private fun placeLabels(labels: List<PlacedLabel>, gap: Float): List<PlacedLabel> {
    if (labels.size <= 1) return labels
    val chosen = ArrayList<PlacedLabel>()
    chosen += labels.first()
    val last = labels.last()
    for (label in labels.subList(1, labels.lastIndex)) {
        if (fits(chosen.last(), label, gap) && fits(label, last, gap)) chosen += label
    }
    if (fits(chosen.last(), last, gap)) chosen += last
    return chosen
}

private fun fits(before: PlacedLabel, after: PlacedLabel, gap: Float): Boolean =
    after.left >= before.left + before.width + gap

private fun colorFor(kind: MarkKind, colors: ChartColors): Color = when (kind) {
    MarkKind.ENTRY -> colors.entry
    MarkKind.PEAK -> colors.peak
    MarkKind.POST -> colors.post
    MarkKind.HORIZON -> colors.horizon
}

private fun radiusFor(kind: MarkKind, sizes: ChartSizes): Dp = when (kind) {
    MarkKind.PEAK -> sizes.peak
    MarkKind.ENTRY -> sizes.entry
    else -> sizes.horizon
}
