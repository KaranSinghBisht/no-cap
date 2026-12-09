package com.no_cap.ui.call

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.hypot
import kotlin.math.min

private const val CLEAR_CAP = 28f
private const val NEAR_WEIGHT = 0.015f

/** Candidate rectangles for a note of [width] x [height], clamped inside the canvas and clear of the y-axis. */
internal fun noteCandidates(
    anchor: Offset,
    width: Float,
    height: Float,
    gap: Float,
    plot: Rect,
    canvas: Size,
): List<Rect> {
    val raw = listOf(
        Offset(anchor.x + gap, anchor.y - height - gap),
        Offset(anchor.x + gap, anchor.y - height / 2f),
        Offset(anchor.x + gap, anchor.y + gap),
        Offset(anchor.x - width * 0.15f, anchor.y - height - gap),
        Offset(anchor.x - width * 0.15f, anchor.y + gap),
        Offset(anchor.x - width - gap, anchor.y - height / 2f),
        Offset(plot.left + plot.width * 0.34f, plot.top),
        Offset(plot.right - width, plot.top),
    )
    return raw.map { clampNote(it, width, height, plot, canvas) }.distinctBy { it.left to it.top }
}

internal fun clampNote(topLeft: Offset, width: Float, height: Float, plot: Rect, canvas: Size): Rect {
    val maxLeft = (canvas.width - width).coerceAtLeast(0f)
    val minLeft = plot.left.coerceAtMost(maxLeft)
    val maxTop = (canvas.height - height).coerceAtLeast(0f)
    val left = topLeft.x.coerceIn(minLeft, maxLeft)
    val top = topLeft.y.coerceIn(0f, maxTop)
    return Rect(Offset(left, top), Size(width, height))
}

/** The clearest spot. Overlapping the price line or a note already placed scores below the clear ones. */
internal fun pickNoteSpot(
    anchor: Offset,
    width: Float,
    height: Float,
    gap: Float,
    pad: Float,
    plot: Rect,
    canvas: Size,
    line: List<Offset>,
    taken: List<Rect>,
): Rect {
    val spots = noteCandidates(anchor, width, height, gap, plot, canvas)
    var best = spots.first()
    var bestScore = Float.NEGATIVE_INFINITY
    for (spot in spots) {
        val score = noteScore(spot, anchor, line, taken, pad)
        if (score > bestScore) {
            best = spot
            bestScore = score
        }
    }
    return best
}

internal fun noteScore(spot: Rect, anchor: Offset, line: List<Offset>, taken: List<Rect>, pad: Float): Float {
    val padded = spot.inflate(pad)
    val lineGap = clearanceToPolyline(padded, line).coerceAtMost(CLEAR_CAP)
    val takenGap = taken.minOfOrNull { rectGap(padded, it) }?.coerceAtMost(CLEAR_CAP) ?: CLEAR_CAP
    val blocked = if (lineGap < 0f || takenGap < 0f) -200f else 0f
    val dx = spot.center.x - anchor.x
    val dy = spot.center.y - anchor.y
    return blocked + lineGap + takenGap - hypot(dx.toDouble(), dy.toDouble()).toFloat() * NEAR_WEIGHT
}

/** Positive when [rect] misses the polyline. Negative by how far a point sits inside it. */
internal fun clearanceToPolyline(rect: Rect, line: List<Offset>): Float {
    if (line.isEmpty()) return CLEAR_CAP
    var best = CLEAR_CAP
    for (index in line.indices) {
        best = min(best, pointGap(line[index], rect))
        if (index > 0) best = min(best, segmentGap(line[index - 1], line[index], rect))
    }
    return best
}

internal fun rectGap(a: Rect, b: Rect): Float {
    val dx = horizontalGap(a.left, a.right, b.left, b.right)
    val dy = horizontalGap(a.top, a.bottom, b.top, b.bottom)
    if (dx == 0f && dy == 0f) {
        val overlapX = min(a.right, b.right) - maxOf(a.left, b.left)
        val overlapY = min(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return -min(overlapX, overlapY)
    }
    return hypot(dx.toDouble(), dy.toDouble()).toFloat()
}

private fun horizontalGap(a0: Float, a1: Float, b0: Float, b1: Float): Float = when {
    a1 < b0 -> b0 - a1
    b1 < a0 -> a0 - b1
    else -> 0f
}

private fun pointGap(point: Offset, rect: Rect): Float {
    val dx = horizontalGap(point.x, point.x, rect.left, rect.right)
    val dy = horizontalGap(point.y, point.y, rect.top, rect.bottom)
    if (dx == 0f && dy == 0f) {
        val depth = minOf(point.x - rect.left, rect.right - point.x, point.y - rect.top, rect.bottom - point.y)
        return -depth
    }
    return hypot(dx.toDouble(), dy.toDouble()).toFloat()
}

private fun segmentGap(start: Offset, end: Offset, rect: Rect): Float {
    if (!segmentHits(start, end, rect)) return min(pointGap(start, rect), pointGap(end, rect))
    val mid = Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f)
    val depth = if (mid.x in rect.left..rect.right && mid.y in rect.top..rect.bottom) pointGap(mid, rect) else -1f
    return depth.coerceAtMost(-1f)
}

private fun segmentHits(start: Offset, end: Offset, rect: Rect): Boolean {
    if (pointInside(start, rect) || pointInside(end, rect)) return true
    val edges = listOf(
        Offset(rect.left, rect.top) to Offset(rect.right, rect.top),
        Offset(rect.right, rect.top) to Offset(rect.right, rect.bottom),
        Offset(rect.right, rect.bottom) to Offset(rect.left, rect.bottom),
        Offset(rect.left, rect.bottom) to Offset(rect.left, rect.top),
    )
    return edges.any { (a, b) -> segmentsCross(start, end, a, b) }
}

private fun pointInside(point: Offset, rect: Rect): Boolean =
    point.x in rect.left..rect.right && point.y in rect.top..rect.bottom

private fun segmentsCross(a: Offset, b: Offset, c: Offset, d: Offset): Boolean {
    val d1 = side(c, d, a)
    val d2 = side(c, d, b)
    val d3 = side(a, b, c)
    val d4 = side(a, b, d)
    val opposite = { p: Float, q: Float -> (p > 0f && q < 0f) || (p < 0f && q > 0f) }
    return opposite(d1, d2) && opposite(d3, d4)
}

private fun side(p: Offset, q: Offset, r: Offset): Float =
    (q.x - p.x) * (r.y - p.y) - (q.y - p.y) * (r.x - p.x)
