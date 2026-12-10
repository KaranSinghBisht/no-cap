package com.no_cap.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.no_cap.core.verdict.Verdict
import com.no_cap.ui.common.motion.CapMotion
import com.no_cap.ui.common.motion.MotionMath
import com.no_cap.ui.common.motion.capMotion
import com.no_cap.ui.common.motion.capPose
import com.no_cap.ui.common.motion.capRest
import com.no_cap.ui.common.motion.motionProgress
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType

/** The cap from the E2 sheet. Paths are the SVG cubics, viewBox `-8 0 72 44`. */
@Composable
fun CapMark(
    modifier: Modifier = Modifier,
    fill: Color = Color.White,
    strike: Color = NoCapColors.highlight,
    halo: Color = NoCapColors.ground,
    dotted: Boolean = false,
    showStrike: Boolean = true,
) {
    Canvas(modifier) { drawCap(fill, strike, halo, dotted, showStrike) }
}

@Composable
fun CapAvatar(
    initials: String,
    verdict: Verdict?,
    motionKey: String,
    index: Int,
    disc: Dp = 46.dp,
    modifier: Modifier = Modifier,
) {
    val description = verdict?.let { GroupsStyle.gradeMark(it).description }
    Box(
        modifier
            .size(width = disc + 36.dp, height = disc + 16.dp)
            .then(if (description != null) Modifier.clearAndSetSemantics { contentDescription = description } else Modifier),
    ) {
        Disc(initials, disc, Modifier.align(Alignment.BottomCenter))
        if (verdict != null) CapOnDisc(verdict, motionKey, index, disc, Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun Disc(initials: String, disc: Dp, modifier: Modifier) {
    Box(
        modifier
            .size(disc)
            .border(NoCapDimens.border, NoCapColors.ink, CircleShape)
            .background(NoCapColors.highlight, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, style = NoCapType.heading.copy(fontSize = (disc.value * 0.32f).sp, color = NoCapColors.ink))
    }
}

@Composable
private fun CapOnDisc(verdict: Verdict, motionKey: String, index: Int, disc: Dp, modifier: Modifier) {
    val name = verdict.name
    val kind = capMotion(name)
    val duration = when (kind) {
        CapMotion.KNOCK -> MotionMath.CAP_KNOCK_MS
        CapMotion.DOT -> MotionMath.CAP_DOT_MS
        CapMotion.DROP -> MotionMath.CAP_DROP_MS
    }
    val t = motionProgress("$motionKey:cap", MotionMath.capStartMs(index), duration)
    val pose = capPose(kind, t, capRest(name))
    val whooshT = motionProgress("$motionKey:whoosh", MotionMath.whooshStartMs(index), MotionMath.WHOOSH_MS)
    val whoosh = if (kind == CapMotion.KNOCK) whooshT else 0f
    val scale = disc / 46.dp
    Box(modifier) {
        if (whoosh > 0f) Whoosh(whoosh, Modifier.align(Alignment.CenterStart).offset(x = 4.dp, y = 8.dp))
        CapMark(
            modifier = Modifier
                .offset(x = (pose.xDp * scale - 3f).dp, y = (pose.yDp * scale).dp)
                .graphicsLayer {
                    rotationZ = pose.rotation
                    alpha = pose.alpha
                    scaleX = pose.scale
                    scaleY = pose.scale
                    transformOrigin = TransformOrigin(0.6f, 0.85f)
                }
                .size(52.dp * scale, 32.dp * scale),
            fill = NoCapColors.verdictFill(verdict),
            dotted = kind == CapMotion.DOT,
            showStrike = false,
        )
    }
}

@Composable
private fun Whoosh(alpha: Float, modifier: Modifier) {
    Canvas(modifier.size(22.dp, 18.dp).graphicsLayer { this.alpha = alpha }) {
        val color = NoCapColors.noCapFill
        val stroke = 2.dp.toPx()
        drawLine(color, Offset(size.width, 2.dp.toPx()), Offset(0f, 0f), stroke, StrokeCap.Round)
        drawLine(color, Offset(size.width, size.height / 2f), Offset(2.dp.toPx(), size.height / 2f), stroke, StrokeCap.Round)
        drawLine(color, Offset(size.width, size.height - 2.dp.toPx()), Offset(0f, size.height), stroke, StrokeCap.Round)
    }
}

private fun DrawScope.drawCap(fill: Color, strike: Color, halo: Color, dotted: Boolean, showStrike: Boolean) {
    val map = CapMap(size.width, size.height)
    val crown = capCrown(map)
    val visor = capVisor(map)
    val rim = capRim(map)
    val width = 2.4f * size.width / 72f
    if (dotted) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(1.5f * size.width / 72f, 4.4f * size.width / 72f))
        val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash)
        drawPath(crown, NoCapColors.ink, style = stroke)
        drawPath(visor, NoCapColors.ink, style = stroke)
        drawPath(rim, NoCapColors.ink, style = stroke)
        return
    }
    drawPath(visor, fill)
    drawPath(crown, fill)
    drawPath(rim, fill)
    val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(visor, NoCapColors.ink, style = stroke)
    drawPath(crown, NoCapColors.ink, style = stroke)
    drawPath(rim, NoCapColors.ink, style = stroke)
    drawButton(map, fill, stroke)
    drawSeams(map)
    if (showStrike) {
        drawStrike(map, halo, width * 3.2f)
        drawStrike(map, strike, width * 1.6f)
    }
}

private fun DrawScope.drawButton(map: CapMap, fill: Color, stroke: Stroke) {
    val rx = 3.4f * size.width / 72f
    val ry = 3.4f * size.height / 44f
    val center = Offset(map.x(39f), map.y(6f))
    drawOval(fill, Offset(center.x - rx, center.y - ry), Size(rx * 2f, ry * 2f))
    drawOval(NoCapColors.ink, Offset(center.x - rx, center.y - ry), Size(rx * 2f, ry * 2f), style = stroke)
}

private fun DrawScope.drawSeams(map: CapMap) {
    val stroke = Stroke(1.4f * size.width / 72f, cap = StrokeCap.Round)
    drawPath(seam(map, 39f, 7f, 35f, 14f, 33f, 24f, 34f, 33f), NoCapColors.seam, style = stroke)
    drawPath(seam(map, 39f, 7f, 46f, 13f, 51f, 22f, 52f, 33f), NoCapColors.seam, style = stroke)
    drawPath(seam(map, 24f, 33f, 23f, 25f, 25f, 17f, 29f, 12f), NoCapColors.seam, style = stroke)
}

private fun DrawScope.drawStrike(map: CapMap, color: Color, stroke: Float) {
    drawLine(color, Offset(map.x(6f), map.y(42f)), Offset(map.x(60f), map.y(3f)), stroke, StrokeCap.Round)
}

private class CapMap(val width: Float, val height: Float) {
    fun x(v: Float) = (v + 8f) / 72f * width
    fun y(v: Float) = v / 44f * height
}

private fun capCrown(map: CapMap) = Path().apply {
    moveTo(map.x(15f), map.y(34f))
    cubic(map, 13f, 16f, 25f, 6f, 39f, 6f)
    cubic(map, 53f, 6f, 61f, 17f, 60f, 34f)
    close()
}

private fun capVisor(map: CapMap) = Path().apply {
    moveTo(map.x(18f), map.y(29.5f))
    cubic(map, 9f, 25.5f, -1f, 28.5f, -7f, 38.5f)
    cubic(map, 3f, 36.5f, 13f, 38f, 23f, 41f)
    close()
}

private fun capRim(map: CapMap) = Path().apply {
    moveTo(map.x(15f), map.y(33f))
    lineTo(map.x(60f), map.y(33f))
    lineTo(map.x(60f), map.y(37.5f))
    cubic(map, 46f, 40f, 30f, 40f, 15f, 37.5f)
    close()
}

private fun seam(map: CapMap, x0: Float, y0: Float, c1x: Float, c1y: Float, c2x: Float, c2y: Float, x1: Float, y1: Float) =
    Path().apply {
        moveTo(map.x(x0), map.y(y0))
        cubic(map, c1x, c1y, c2x, c2y, x1, y1)
    }

private fun Path.cubic(map: CapMap, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
    cubicTo(map.x(x1), map.y(y1), map.x(x2), map.y(y2), map.x(x3), map.y(y3))
}
