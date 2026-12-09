package com.no_cap.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType

/** Hand-circled marker grade. [description] is the only thing read aloud, for example "Grade F, cap". */
@Composable
fun GradeStamp(
    letter: String,
    word: String,
    description: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val letterStyle = if (letter.length <= 2) NoCapType.grade else NoCapType.gradeSmall
    Box(
        modifier
            .size(NoCapDimens.grade)
            .rotate(NoCapDimens.gradeTilt)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        HandCircle(color, Modifier.matchParentSize())
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(letter, style = letterStyle, color = color, textAlign = TextAlign.Center, maxLines = 1)
            Text(word, style = NoCapType.gradeWord, color = color, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

@Composable
private fun HandCircle(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val stroke = Stroke(NoCapDimens.gradeStroke.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(wobblyCircle(size.width, size.height), color, style = stroke)
    }
}

private fun wobblyCircle(w: Float, h: Float): Path = Path().apply {
    moveTo(w * 0.50f, h * 0.08f)
    cubicTo(w * 0.78f, h * 0.02f, w * 0.98f, h * 0.28f, w * 0.94f, h * 0.55f)
    cubicTo(w * 0.90f, h * 0.84f, w * 0.64f, h * 1.00f, w * 0.40f, h * 0.92f)
    cubicTo(w * 0.10f, h * 0.80f, w * 0.04f, h * 0.50f, w * 0.14f, h * 0.28f)
    cubicTo(w * 0.20f, h * 0.14f, w * 0.34f, h * 0.06f, w * 0.50f, h * 0.10f)
}
