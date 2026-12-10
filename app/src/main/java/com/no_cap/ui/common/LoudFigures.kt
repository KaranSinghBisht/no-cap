package com.no_cap.ui.common

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.no_cap.core.verdict.Verdict
import com.no_cap.ui.common.motion.BarFigure
import com.no_cap.ui.common.motion.MotionMath
import com.no_cap.ui.common.motion.counted
import com.no_cap.ui.common.motion.filledFraction
import com.no_cap.ui.common.motion.moneyWhole
import com.no_cap.ui.common.motion.motionProgress
import com.no_cap.ui.common.motion.percentChange
import com.no_cap.ui.common.motion.percentText
import com.no_cap.ui.common.motion.ringPose
import com.no_cap.ui.common.motion.stampPose
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType

private val barEase = CubicBezierEasing(0.3f, 0.9f, 0.3f, 1f)

private fun heroMoney(amount: Double, whole: Boolean): String =
    if (whole) moneyWhole(amount) else GroupsStyle.dollars(amount)

@Composable
fun VerdictStamp(verdict: Verdict, motionKey: String, index: Int, large: Boolean = false) {
    val mark = GroupsStyle.gradeMark(verdict)
    val pose = stampPose(motionProgress("$motionKey:stamp", MotionMath.stampStartMs(index), MotionMath.STAMP_MS))
    val ring = ringPose(motionProgress("$motionKey:ring", MotionMath.ringStartMs(index), MotionMath.RING_MS))
    val fill = NoCapColors.verdictFill(verdict)
    Box(Modifier.clearAndSetSemantics { contentDescription = mark.description }, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    scaleX = ring.scaleX
                    scaleY = ring.scaleY
                    alpha = ring.alpha
                }
                .border(NoCapDimens.border, fill, RoundedCornerShape(NoCapDimens.stampRadius)),
        )
        Text(
            mark.word,
            style = if (large) NoCapType.stampLarge else NoCapType.stamp,
            color = NoCapColors.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pose.scale
                    scaleY = pose.scale
                    rotationZ = pose.rotation
                    alpha = pose.alpha
                }
                .drawBehind {
                    val drop = 3.dp.toPx()
                    val r = NoCapDimens.stampRadius.toPx()
                    drawRoundRect(NoCapColors.ink, Offset(drop, drop), Size(size.width - drop, size.height - drop), CornerRadius(r, r))
                }
                .padding(end = 3.dp, bottom = 3.dp)
                .border(NoCapDimens.border, NoCapColors.ink, RoundedCornerShape(NoCapDimens.stampRadius))
                .background(fill, RoundedCornerShape(NoCapDimens.stampRadius))
                .padding(horizontal = 11.dp, vertical = 7.dp),
        )
    }
}

@Composable
fun HeroMoney(from: Double, to: Double, motionKey: String, index: Int, whole: Boolean = true) {
    val t = motionProgress("$motionKey:count", MotionMath.countStartMs(index), MotionMath.COUNT_MS)
    val shownFrom = counted(from, t)
    val shownTo = counted(to, t)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(heroMoney(shownFrom, whole), style = NoCapType.heroFrom)
        Text("→", style = NoCapType.heroFrom, color = NoCapColors.ink)
        Text(heroMoney(shownTo, whole), style = NoCapType.hero)
        percentChange(from, to)?.let { ChangeChip(it) }
    }
}

@Composable
fun ChangeChip(percent: Int) {
    val (ink, bg) = when {
        percent < 0 -> NoCapColors.loss to NoCapColors.lossBg
        percent > 0 -> NoCapColors.gain to NoCapColors.gainBg
        else -> NoCapColors.text2 to NoCapColors.surface2
    }
    Text(
        percentText(percent),
        style = NoCapType.chip,
        color = ink,
        modifier = Modifier
            .background(bg, RoundedCornerShape(NoCapDimens.chipRadius))
            .border(NoCapDimens.borderIn, NoCapColors.ink, RoundedCornerShape(NoCapDimens.chipRadius))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

@Composable
fun FillBars(bars: List<BarFigure>, motionKey: String, index: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        bars.forEachIndexed { which, bar -> FillBar(bar, motionKey, index, which) }
    }
}

@Composable
private fun FillBar(bar: BarFigure, motionKey: String, index: Int, which: Int) {
    val t = motionProgress("$motionKey:bar:$which", MotionMath.barStartMs(index, which), MotionMath.BAR_MS, barEase)
    val fraction = filledFraction(bar.count, bar.total, t)
    val fill = if (which == 0) NoCapColors.ground else NoCapColors.ink
    Row(Modifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(bar.label, style = NoCapType.small, maxLines = 1, modifier = Modifier.weight(1.3f))
        Box(
            Modifier
                .weight(1f)
                .height(11.dp)
                .border(NoCapDimens.borderIn, NoCapColors.ink, RoundedCornerShape(5.dp))
                .background(NoCapColors.surface, RoundedCornerShape(5.dp)),
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(fill))
        }
        Text(bar.value, style = NoCapType.chip.copy(fontSize = 12.sp), color = NoCapColors.ink)
    }
}
