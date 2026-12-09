package com.no_cap.ui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType
import kotlin.math.min

/** [label] in the teacher's red pen, with a wavy underline, then [rest] on the same line. */
@Composable
fun RedPenLine(label: String, rest: String, modifier: Modifier = Modifier) {
    val shown = if (rest.isBlank()) label else "$label $rest"
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        shown,
        style = NoCapType.hand,
        color = NoCapColors.redInk,
        modifier = modifier.rotate(NoCapDimens.handTilt).drawBehind {
            val result = layout ?: return@drawBehind
            val end = (label.length - 1).coerceAtLeast(0)
            if (end >= result.layoutInput.text.length) return@drawBehind
            val startBox = result.getBoundingBox(0)
            val endBox = result.getBoundingBox(end)
            if (startBox.top != endBox.top && kotlin.math.abs(startBox.top - endBox.top) > 1f) return@drawBehind
            wave(min(startBox.left, endBox.left), maxOf(startBox.right, endBox.right), endBox.bottom + 1.dp.toPx(), NoCapColors.redInk)
        },
        onTextLayout = { layout = it },
    )
}

@Composable
fun SignOff(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = NoCapType.handLarge,
        color = NoCapColors.redInk,
        textAlign = TextAlign.End,
        modifier = modifier.fillMaxWidth().rotate(NoCapDimens.handTilt),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.wave(left: Float, right: Float, y: Float, color: Color) {
    if (right - left < 2f) return
    val path = Path()
    val step = 5.dp.toPx()
    val amp = 1.6.dp.toPx()
    var x = left
    var up = true
    path.moveTo(x, y)
    while (x < right) {
        val next = min(x + step, right)
        val crest = y + if (up) -amp else amp
        path.quadraticTo((x + next) / 2f, crest, next, y)
        x = next
        up = !up
    }
    drawPath(path, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
}
