package com.no_cap.ui.call

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal fun DrawScope.drawInkMarks(
    layout: ChartLayout,
    plot: Rect,
    colors: ChartColors,
    sizes: ChartSizes,
    measurer: TextMeasurer,
    hand: TextStyle,
) {
    val line = layout.points.map { Offset(plot.pxX(it.x), plot.pxY(it.y)) }
    val taken = ArrayList<Rect>()
    val post = postCenter(layout, plot)
    val peak = peakCenter(layout, plot)
    if (post != null) {
        drawRing(post, colors.post, sizes)
        taken += ringBox(post, sizes.ring.toPx())
    }
    if (peak != null) {
        drawRing(peak, colors.peak, sizes)
        taken += ringBox(peak, sizes.ring.toPx())
    }
    val price = layout.marks.firstOrNull { it.kind == MarkKind.PEAK }?.price
    if (peak != null && price != null && price > 0.0 && price.isFinite()) {
        drawNote(CallCopy.peakNote(price), peak, line, taken, colors.peak, measurer, hand, sizes, plot)
    }
    if (post != null) {
        val spot = drawNote(CallStyle.POST_NOTE, post, line, taken, colors.post, measurer, hand, sizes, plot)
        drawArrow(spot, post, colors.post, sizes.ringStroke.toPx(), sizes.ring.toPx())
    }
}

private fun postCenter(layout: ChartLayout, plot: Rect): Offset? {
    val entry = layout.marks.firstOrNull { it.kind == MarkKind.ENTRY && it.y != null }
    if (entry?.y != null) return Offset(plot.pxX(entry.x), plot.pxY(entry.y))
    val post = layout.marks.firstOrNull { it.kind == MarkKind.POST } ?: return null
    val y = layout.points.minByOrNull { kotlin.math.abs(it.x - post.x) }?.y ?: return null
    return Offset(plot.pxX(post.x), plot.pxY(y))
}

private fun peakCenter(layout: ChartLayout, plot: Rect): Offset? {
    val peak = layout.marks.firstOrNull { it.kind == MarkKind.PEAK && it.y != null } ?: return null
    val y = peak.y ?: return null
    return Offset(plot.pxX(peak.x), plot.pxY(y))
}

private fun DrawScope.drawRing(center: Offset, color: Color, sizes: ChartSizes) {
    drawCircle(color, sizes.ring.toPx(), center, style = Stroke(sizes.ringStroke.toPx(), cap = StrokeCap.Round))
}

private fun ringBox(center: Offset, radius: Float): Rect =
    Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)

private fun DrawScope.drawNote(
    text: String,
    anchor: Offset,
    line: List<Offset>,
    taken: MutableList<Rect>,
    color: Color,
    measurer: TextMeasurer,
    style: TextStyle,
    sizes: ChartSizes,
    plot: Rect,
): Rect {
    val measured = measureNote(measurer, text, style, plot.width * 0.92f)
    val spot = pickNoteSpot(
        anchor,
        measured.size.width.toFloat(),
        measured.size.height.toFloat(),
        sizes.ring.toPx() + sizes.labelGap.toPx(),
        sizes.labelGap.toPx(),
        plot,
        Size(size.width, size.height),
        line,
        taken,
    )
    drawText(measured, color, spot.topLeft)
    taken += spot
    return spot
}

private fun measureNote(measurer: TextMeasurer, text: String, style: TextStyle, maxWidth: Float): TextLayoutResult {
    val width = maxWidth.toInt().coerceAtLeast(1)
    return measurer.measure(text, style, constraints = Constraints(maxWidth = width), maxLines = 1)
}

private fun labelEdge(label: Rect, target: Offset): Offset {
    val x = target.x.coerceIn(label.left, label.right)
    val y = target.y.coerceIn(label.top, label.bottom)
    val outside = target.x < label.left || target.x > label.right || target.y < label.top || target.y > label.bottom
    return if (outside) Offset(x, y) else Offset(label.center.x, label.top)
}

private fun DrawScope.drawArrow(label: Rect, target: Offset, color: Color, stroke: Float, ring: Float) {
    val from = labelEdge(label, target)
    val dx = target.x - from.x
    val dy = target.y - from.y
    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
    val to = Offset(target.x - dx / dist * (ring + 2f), target.y - dy / dist * (ring + 2f))
    if (hypot((to.x - from.x).toDouble(), (to.y - from.y).toDouble()) < 12.0) return
    val bend = Offset((from.x + to.x) / 2f - 8.dp.toPx(), (from.y + to.y) / 2f)
    val path = Path().apply {
        moveTo(from.x, from.y)
        quadraticTo(bend.x, bend.y, to.x, to.y)
    }
    drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
    val angle = atan2((to.y - bend.y).toDouble(), (to.x - bend.x).toDouble())
    arrowHead(to, angle, color, stroke)
}

private fun DrawScope.arrowHead(tip: Offset, angle: Double, color: Color, stroke: Float) {
    val len = 8.dp.toPx()
    val left = angle + 2.6
    val right = angle - 2.6
    drawLine(color, tip, Offset(tip.x - len * cos(left).toFloat(), tip.y - len * sin(left).toFloat()), stroke, StrokeCap.Round)
    drawLine(color, tip, Offset(tip.x - len * cos(right).toFloat(), tip.y - len * sin(right).toFloat()), stroke, StrokeCap.Round)
}
