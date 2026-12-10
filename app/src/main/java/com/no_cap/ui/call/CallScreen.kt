package com.no_cap.ui.call

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.Verdict
import com.no_cap.grading.CallReport
import com.no_cap.ui.common.BackBar
import com.no_cap.ui.common.CapAvatar
import com.no_cap.ui.common.ChangeChip
import com.no_cap.ui.common.HeroMoney
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.common.LoudScreen
import com.no_cap.ui.common.ZigzagCard
import com.no_cap.ui.common.coinSubtitle
import com.no_cap.ui.common.loudPlate
import com.no_cap.ui.common.coinTitle
import com.no_cap.ui.common.motion.initials
import com.no_cap.ui.common.motion.motionProgress
import com.no_cap.ui.groups.AttributionFooter
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private const val STAKE = 10.0
private val drawEase = CubicBezierEasing(0.3f, 0.9f, 0.3f, 1f)

@Composable
fun CallScreen(
    call: CallReport,
    groupTitle: String,
    rule: String?,
    canOpenPost: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenPost: () -> Unit = {},
    verdict: Verdict? = null,
) {
    val postMinute = call.postedAt.epochSecond / 60
    val factory = remember(call.mint, postMinute) { CallViewModel.factory(call.mint, postMinute) }
    val chart: CallViewModel = viewModel(key = "${call.mint}:$postMinute", factory = factory)
    val phase by chart.phase.collectAsStateWithLifecycle()
    val postSec = ChartMath.minuteStart(call.postedAt.epochSecond)
    val minutes = (phase as? ChartPhase.Ready)?.candles?.minute
    val layout = (phase as? ChartPhase.Ready)?.let { ready ->
        ChartMath.buildChart(ready.candles, postSec, call.entryPrice, ChartMath.gradedHorizons(call.h1, call.d1, call.d7))
    }
    val title = coinTitle(call.symbol, call.name, call.mint)
    val entry = CallCopy.entryText(call.entryPrice, minutes, postSec)
    LoudScreen(modifier) {
        BackBar(title = "Call", onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = NoCapDimens.screenPad),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CallIdentity(call, groupTitle, title, verdict)
            ResultCard(call, entry, phase, layout, chart::load)
            HorizonTiles(call)
            Peak(call, layout?.peakSecondsAfterEntry)
            Source(rule, canOpenPost, onOpenPost)
            AttributionFooter()
        }
    }
}

@Composable
private fun CallIdentity(call: CallReport, groupTitle: String, title: String, verdict: Verdict?) {
    val key = "call:${call.mint}:${call.postedAt.toEpochMilli()}"
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = NoCapType.symbol, maxLines = 2)
        coinSubtitle(call.symbol, call.name)?.let { Text(it, style = NoCapType.body.copy(color = NoCapColors.onGround)) }
        Row(
            Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (verdict != null) CapAvatar(initials(groupTitle), verdict, key, 0, disc = 36.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Called by $groupTitle", style = NoCapType.small.copy(color = NoCapColors.onGround))
                Text(CallStyle.postTime(call.postedAt), style = NoCapType.small.copy(color = NoCapColors.onGround))
            }
        }
    }
}

@Composable
private fun ResultCard(
    call: CallReport,
    entry: String,
    phase: ChartPhase,
    layout: ChartLayout?,
    onRetry: () -> Unit,
) {
    val key = "call:${call.mint}:${call.postedAt.toEpochMilli()}"
    ZigzagCard(enterKey = key, delayMs = 0) {
        val pair = heroPair(call)
        if (pair != null) HeroMoney(pair.first, pair.second, key, 0, whole = false)
        Text(entry, style = CallStyle.bodyStyle())
        ChartBody(phase, layout, call.mint, onRetry)
    }
}

@Composable
private fun ChartBody(phase: ChartPhase, layout: ChartLayout?, mint: String, onRetry: () -> Unit) {
    when (phase) {
        ChartPhase.Loading -> ChartStatus("Loading the chart", null, null, loading = true)
        ChartPhase.Offline -> ChartStatus("Offline", "Can't reach the server", onRetry)
        is ChartPhase.Failed -> ChartStatus(phase.message, null, onRetry)
        is ChartPhase.Ready -> ReadyChart(layout, mint, onRetry)
    }
}

@Composable
private fun ReadyChart(layout: ChartLayout?, mint: String, onRetry: () -> Unit) {
    if (layout != null && layout.points.isNotEmpty()) {
        val reveal = motionProgress("chart:$mint", 180, 700, drawEase)
        PriceChart(layout, reveal = reveal)
    } else {
        ChartStatus("No prices in this window", null, onRetry)
    }
}

@Composable
private fun ChartStatus(title: String, detail: String?, onRetry: (() -> Unit)?, loading: Boolean = false) {
    Column(
        Modifier.fillMaxWidth().height(CallStyle.sizes.height),
        verticalArrangement = Arrangement.spacedBy(CallStyle.gap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (loading) CircularProgressIndicator(color = CallStyle.progressColor())
        Text(title, style = CallStyle.bodyStyle(), textAlign = TextAlign.Center)
        if (detail != null) Text(detail, style = CallStyle.smallStyle(), textAlign = TextAlign.Center)
        if (onRetry != null) InkButton("Retry", onClick = onRetry)
    }
}

@Composable
private fun HorizonTiles(call: CallReport) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizonTile("1 hour", call.h1, Modifier.weight(1f))
        HorizonTile("1 day", call.d1, Modifier.weight(1f))
        HorizonTile("7 days", call.d7, Modifier.weight(1f))
    }
}

@Composable
private fun HorizonTile(title: String, grade: HorizonGrade, modifier: Modifier) {
    Column(
        modifier.loudTile().heightIn(min = NoCapDimens.touch).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title.uppercase(Locale.US), style = NoCapType.eyebrow)
        HorizonValue(grade)
    }
}

@Composable
private fun HorizonValue(grade: HorizonGrade) {
    val pending = CallCopy.horizonPending(grade)
    if (pending != null) {
        Text(pending, style = NoCapType.small.copy(color = NoCapColors.text3))
        return
    }
    val shown = CallCopy.horizonShown(grade) ?: return
    Text(CallCopy.horizonValue(shown), style = NoCapType.chip.copy(color = stakeColor(shown), fontSize = 12.sp))
    CallCopy.horizonChange(shown)?.let { ChangeChip(it) }
    CallCopy.horizonDeadNote(grade)?.let { Text(it, style = NoCapType.small) }
}

private fun stakeColor(shown: Double) = when {
    shown > STAKE -> NoCapColors.gain
    shown < STAKE -> NoCapColors.loss
    else -> NoCapColors.ink
}

private fun Modifier.loudTile(): Modifier = loudPlate(
    radius = NoCapDimens.rowRadius,
    shadow = NoCapDimens.shadowSmall,
)

@Composable
private fun Peak(call: CallReport, peakAfter: Long?) {
    if (call.failed) {
        LoudCard { Text("Prices unavailable", style = CallStyle.bodyStyle(), color = CallStyle.errorColor()) }
    }
    val peak = CallCopy.peakLine(call.peakValue, peakAfter) ?: return
    Text(peak, style = NoCapType.small.copy(color = NoCapColors.onGround))
}

@Composable
private fun Source(rule: String?, canOpenPost: Boolean, onOpenPost: () -> Unit) {
    val stated = rule?.takeIf { it.isNotBlank() }
    if (stated == null && !canOpenPost) return
    var open by rememberSaveable { mutableStateOf(false) }
    LoudCard {
        if (stated != null) {
            Column(Modifier.fillMaxWidth().heightIn(min = NoCapDimens.touch).clickable { open = !open }) {
                Text("Sample post, written by a rule", style = GroupsStyle.nameStyle())
                if (open) Text(CallCopy.sampleLine(stated), style = CallStyle.bodyStyle())
            }
        }
        if (canOpenPost) {
            InkButton("Open the post in Telegram", onClick = onOpenPost, filled = false, underlined = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun heroPair(call: CallReport): Pair<Double, Double>? {
    val grade = call.d1
    if (grade.state != GradeState.GRADED) return null
    val value = grade.value?.takeIf { it.isFinite() } ?: return null
    return STAKE to value
}
