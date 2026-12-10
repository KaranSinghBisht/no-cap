package com.no_cap.ui.share

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.no_cap.R
import com.no_cap.ui.common.CapMark
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import kotlin.math.PI

internal val SEAL_SIZE = 116.dp
private const val SEAL_WORDS = "GRADED · NO CAP · GRADED · NO CAP · "
private const val MEDALLION = 0.55f
private const val WORDS_AT = 0.69f

/** Foil colours. Bright enough to read as foil on white, and they end where they start so a ring has no seam. */
private val holo = listOf(
    Color(0xFF3FE0FF),
    Color(0xFF8B7BFF),
    Color(0xFFFF6AD5),
    Color(0xFFFFE14D),
    Color(0xFF58F5A8),
    Color(0xFF3FE0FF),
)

/** A foil stripe between two ink lines. Its colours slide and a bright streak crosses it as the phone tilts. */
@Composable
fun FoilStripe(tilt: Tilt, modifier: Modifier = Modifier) {
    val params = ShareTiltMath.foilParams(tilt)
    Canvas(modifier.height(14.dp).clipToBounds()) {
        val line = NoCapDimens.borderIn.toPx()
        val span = size.width * 0.55f
        val from = size.width * params.shiftX
        drawRect(
            Brush.linearGradient(holo, Offset(from - span, 0f), Offset(from, size.height * 2f), TileMode.Repeated),
        )
        drawStreak(center = size.width * (0.5f + params.streakPhase * 1.3f), width = size.width * 0.22f)
        drawRect(NoCapColors.ink, size = Size(size.width, line))
        drawRect(NoCapColors.ink, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
    }
}

/**
 * The seal: a foil ring with the words set around it and the cap mark on white in the middle.
 * The foil turns, the highlight moves and the words creep round as the phone tilts.
 */
@Composable
fun FoilSeal(tilt: Tilt, modifier: Modifier = Modifier) {
    val params = ShareTiltMath.foilParams(tilt)
    val context = LocalContext.current
    val mono = remember(context) { ResourcesCompat.getFont(context, R.font.chivo_mono) }
    Box(modifier.size(SEAL_SIZE), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            drawFoilRing(params)
            drawSealWords(mono, turn = params.streakPhase * 40f)
            drawMedallion()
        }
        CapMark(
            Modifier.size(50.dp, 31.dp),
            fill = NoCapColors.ink,
            strike = NoCapColors.highlight,
            halo = NoCapColors.surface,
        )
    }
}

private fun DrawScope.drawFoilRing(params: ShareTiltMath.FoilParams) {
    val border = NoCapDimens.border.toPx()
    val radius = size.minDimension / 2f
    // The colours go round twice, so a small tilt already moves every part of the ring.
    rotate(params.gradientAngleDeg * 2f, center) {
        drawCircle(Brush.sweepGradient(holo + holo.drop(1), center), radius - border / 2f, center)
    }
    val glint = center + Offset(params.streakPhase * radius * 1.6f, (params.shiftY - 0.5f) * radius * 1.4f - radius * 0.25f)
    drawCircle(
        Brush.radialGradient(
            0f to Color.White.copy(alpha = 0.95f),
            0.45f to Color.White.copy(alpha = 0.3f),
            1f to Color.Transparent,
            center = glint,
            radius = radius * 0.85f,
        ),
        radius - border,
        center,
    )
    drawCircle(NoCapColors.ink, radius - border / 2f, center, style = Stroke(border))
}

private fun DrawScope.drawMedallion() {
    val radius = size.minDimension / 2f * MEDALLION
    drawCircle(NoCapColors.surface, radius, center)
    drawCircle(NoCapColors.ink, radius, center, style = Stroke(NoCapDimens.borderIn.toPx()))
}

/** The words run once round the ring, sized so they meet their own start. */
private fun DrawScope.drawSealWords(mono: Typeface?, turn: Float) {
    val radius = size.minDimension / 2f * WORDS_AT
    val around = (2f * PI.toFloat() * radius)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = NoCapColors.ink.toArgb()
        typeface = Typeface.create(mono ?: Typeface.MONOSPACE, Typeface.BOLD)
        letterSpacing = 0.1f
        textSize = 100f
    }
    paint.textSize = 100f * around / paint.measureText(SEAL_WORDS)
    val circle = android.graphics.Path().apply {
        addCircle(center.x, center.y, radius, android.graphics.Path.Direction.CW)
    }
    rotate(-90f + turn, center) {
        drawIntoCanvas { it.nativeCanvas.drawTextOnPath(SEAL_WORDS, circle, 0f, 0f, paint) }
    }
}

private fun DrawScope.drawStreak(center: Float, width: Float) {
    drawRect(
        Brush.linearGradient(
            0f to Color.Transparent,
            0.5f to Color.White.copy(alpha = 0.9f),
            1f to Color.Transparent,
            start = Offset(center - width, 0f),
            end = Offset(center + width, size.height),
        ),
    )
}
