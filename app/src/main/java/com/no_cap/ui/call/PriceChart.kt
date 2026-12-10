package com.no_cap.ui.call

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapType

@Composable
fun PriceChart(layout: ChartLayout, modifier: Modifier = Modifier, reveal: Float = 1f) {
    val measurer = rememberTextMeasurer()
    val colors = CallStyle.chartColors()
    val sizes = CallStyle.sizes
    val labels = CallStyle.labelStyle()
    val tags = CallStyle.labelStyle().copy(color = Color.White)
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(sizes.height)) {
            val plot = plotArea(sizes)
            if (plot.width <= 1f || plot.height <= 1f) return@Canvas
            drawGrid(layout, plot, colors, sizes)
            drawPriceLabels(layout.priceTicks, plot, colors.label, labels, measurer, sizes.labelGap.toPx())
            val shown = reveal.coerceIn(0f, 1f)
            clipRect(right = plot.left + plot.width * shown) {
                drawArea(layout.points, plot, colors.area)
                drawSeries(layout.points, plot, colors.line, sizes.line.toPx())
            }
            drawChartMarks(layout, plot, colors, sizes, measurer, tags)
            drawTimeAxis(layout.timeTicks, plot, colors.label, labels, measurer, sizes.labelGap.toPx())
        }
        ChartLegend(layout)
    }
}

@Composable
private fun ChartLegend(layout: ChartLayout) {
    val price = layout.marks.firstOrNull { it.kind == MarkKind.ENTRY }?.price
    Text(
        ChartMath.legend(price),
        style = NoCapType.small.copy(color = NoCapColors.text2),
        modifier = Modifier.padding(top = 6.dp),
    )
}

private fun DrawScope.drawArea(points: List<FractionPoint>, plot: Rect, color: Color) {
    if (points.size < 2) return
    val path = Path()
    points.forEachIndexed { index, point ->
        val x = plot.pxX(point.x)
        val y = plot.pxY(point.y)
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.lineTo(plot.pxX(points.last().x), plot.bottom)
    path.lineTo(plot.pxX(points.first().x), plot.bottom)
    path.close()
    drawPath(path, color)
}

internal fun DrawScope.plotArea(sizes: ChartSizes): Rect {
    val inset = sizes.inset.toPx()
    return Rect(
        inset + sizes.yAxis.toPx(),
        inset + sizes.noteLane.toPx(),
        size.width - inset,
        size.height - inset - sizes.xAxis.toPx(),
    )
}

internal fun Rect.pxX(fraction: Double): Float = left + width * fraction.toFloat()

internal fun Rect.pxY(fraction: Double): Float = bottom - height * fraction.toFloat()

private fun DrawScope.drawGrid(layout: ChartLayout, plot: Rect, colors: ChartColors, sizes: ChartSizes) {
    val stroke = sizes.frame.toPx()
    for (tick in layout.priceTicks) {
        val y = plot.pxY(tick.at)
        drawLine(colors.grid, Offset(plot.left, y), Offset(plot.right, y), stroke)
    }
}

private fun DrawScope.drawPriceLabels(
    ticks: List<FractionTick>,
    plot: Rect,
    color: Color,
    style: TextStyle,
    measurer: TextMeasurer,
    gap: Float,
) {
    for (tick in ticks) {
        val y = plot.pxY(tick.at)
        val measured = measurer.measure(tick.label, style, softWrap = false, maxLines = 1)
        val width = measured.size.width.toFloat()
        val height = measured.size.height.toFloat()
        val left = (plot.left - gap - width).coerceAtLeast(0f)
        val top = (y - height / 2f).coerceIn(0f, (size.height - height).coerceAtLeast(0f))
        drawText(measured, color, Offset(left, top))
    }
}

private fun DrawScope.drawSeries(points: List<FractionPoint>, plot: Rect, color: Color, stroke: Float) {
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
    drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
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
