package com.no_cap.ui.call

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.no_cap.ui.theme.NoCapColors

@Composable
fun QuizGlyph(mark: QuizMark, modifier: Modifier = Modifier) {
    val tick = mark == QuizMark.TICK
    val color = if (tick) NoCapColors.green else NoCapColors.red
    val description = if (tick) "Above $10" else "Below $10"
    Canvas(modifier.size(26.dp).semantics { contentDescription = description }) {
        val stroke = Stroke(3.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (tick) drawTick(color, stroke) else drawCross(color, stroke)
    }
}

private fun DrawScope.drawTick(color: Color, stroke: Stroke) {
    val path = Path().apply {
        moveTo(size.width * 0.12f, size.height * 0.52f)
        lineTo(size.width * 0.38f, size.height * 0.78f)
        lineTo(size.width * 0.88f, size.height * 0.18f)
    }
    drawPath(path, color, style = stroke)
}

private fun DrawScope.drawCross(color: Color, stroke: Stroke) {
    drawLine(color, Offset(size.width * 0.18f, size.height * 0.18f), Offset(size.width * 0.82f, size.height * 0.82f), stroke.width, StrokeCap.Round)
    drawLine(color, Offset(size.width * 0.82f, size.height * 0.16f), Offset(size.width * 0.18f, size.height * 0.84f), stroke.width, StrokeCap.Round)
}
