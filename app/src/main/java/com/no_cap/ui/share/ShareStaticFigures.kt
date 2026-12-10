package com.no_cap.ui.share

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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.no_cap.core.verdict.Verdict
import com.no_cap.ui.common.ChangeChip
import com.no_cap.ui.common.motion.BarFigure
import com.no_cap.ui.common.motion.moneyWhole
import com.no_cap.ui.common.motion.percentChange
import com.no_cap.ui.common.motion.stampPose
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType

@Composable
fun StaticVerdictStamp(verdict: Verdict) {
    val mark = GroupsStyle.gradeMark(verdict)
    val pose = stampPose(1f)
    val fill = NoCapColors.verdictFill(verdict)
    Text(
        mark.word,
        style = NoCapType.stamp,
        color = NoCapColors.ink,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .graphicsLayer {
                scaleX = pose.scale
                scaleY = pose.scale
                rotationZ = pose.rotation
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

@Composable
fun StaticHeroMoney(from: Int, to: Int) {
    val fromD = from.toDouble()
    val toD = to.toDouble()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(moneyWhole(fromD), style = NoCapType.heroFrom)
        Text("→", style = NoCapType.heroFrom, color = NoCapColors.ink)
        Text(moneyWhole(toD), style = NoCapType.hero)
        percentChange(fromD, toD)?.let { ChangeChip(it) }
    }
}

@Composable
fun StaticFillBars(bars: List<BarFigure>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        bars.forEachIndexed { which, bar -> StaticBar(bar, which) }
    }
}

@Composable
private fun StaticBar(bar: BarFigure, which: Int) {
    val fraction = if (bar.total <= 0) 0f else (bar.count.toFloat() / bar.total).coerceIn(0f, 1f)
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
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(fill))
        }
        Text(bar.value, style = NoCapType.chip.copy(fontSize = 12.sp), color = NoCapColors.ink)
    }
}