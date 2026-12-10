package com.no_cap.ui.call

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.grading.CallReport
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.PaperSheet
import com.no_cap.ui.common.coinSubtitle
import com.no_cap.ui.common.coinTitle
import com.no_cap.ui.groups.AttributionFooter
import com.no_cap.ui.theme.NoCapColors

@Composable
fun CallScreen(
    call: CallReport,
    groupTitle: String,
    rule: String?,
    canOpenPost: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenPost: () -> Unit = {},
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
    PaperSheet(modifier) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(CallStyle.sectionGap),
        ) {
            Header(call, groupTitle, CallCopy.entryText(call.entryPrice, minutes, postSec), onBack)
            ChartSlot(phase, layout, chart::load)
            Values(call, layout?.peakSecondsAfterEntry)
            Source(rule, canOpenPost, onOpenPost)
            AttributionFooter()
        }
    }
}

@Composable
private fun Header(call: CallReport, groupTitle: String, entry: String, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(CallStyle.gap)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(CallStyle.QUIZ, style = CallStyle.labelStyle(), color = CallStyle.mutedColor())
            InkButton("‹ Back", onClick = onBack, filled = false)
        }
        Text(coinTitle(call.symbol, call.name, call.mint), style = CallStyle.titleStyle(), color = CallStyle.textColor())
        coinSubtitle(call.symbol, call.name)?.let { Text(it, style = CallStyle.bodyStyle(), color = CallStyle.textColor()) }
        Text("Called by $groupTitle", style = CallStyle.italicStyle(), color = CallStyle.textColor())
        Text(entry, style = CallStyle.bodyStyle(), color = CallStyle.textColor())
        Text(CallStyle.postTime(call.postedAt), style = CallStyle.smallStyle(), color = CallStyle.mutedColor())
        Text(CallStyle.WORKING, style = CallStyle.italicStyle(), color = CallStyle.textColor())
    }
}

@Composable
private fun ChartSlot(phase: ChartPhase, layout: ChartLayout?, onRetry: () -> Unit) {
    when (phase) {
        ChartPhase.Loading -> ChartStatus("Loading the chart", null, null, loading = true)
        ChartPhase.Offline -> ChartStatus("Offline", "Can't reach the server", onRetry)
        is ChartPhase.Failed -> ChartStatus(phase.message, null, onRetry)
        is ChartPhase.Ready -> ReadyChart(layout, onRetry)
    }
}

@Composable
private fun ReadyChart(layout: ChartLayout?, onRetry: () -> Unit) {
    if (layout != null && layout.points.isNotEmpty()) PriceChart(layout)
    else ChartStatus("No hourly prices in this window", null, onRetry)
}

@Composable
private fun ChartStatus(title: String, detail: String?, onRetry: (() -> Unit)?, loading: Boolean = false) {
    Column(
        Modifier.fillMaxWidth().height(CallStyle.sizes.height).padding(horizontal = CallStyle.padding),
        verticalArrangement = Arrangement.spacedBy(CallStyle.gap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (loading) CircularProgressIndicator(color = CallStyle.progressColor())
        Text(title, style = CallStyle.bodyStyle(), color = CallStyle.textColor(), textAlign = TextAlign.Center)
        if (detail != null) Text(detail, style = CallStyle.smallStyle(), color = CallStyle.mutedColor(), textAlign = TextAlign.Center)
        if (onRetry != null) InkButton("Retry", onClick = onRetry)
    }
}

@Composable
private fun Values(call: CallReport, peakAfter: Long?) {
    Column {
        if (call.failed) Text("Prices unavailable", style = CallStyle.bodyStyle(), color = CallStyle.errorColor())
        HorizontalDivider(thickness = CallStyle.tableRule, color = NoCapColors.ink)
        HorizonRow("1 hour", call.h1)
        HorizonRow("1 day", call.d1)
        HorizonRow("7 days", call.d7)
        val peak = CallCopy.peakLine(call.peakValue, peakAfter, CallCopy.seeMe(call.d7))
        if (peak != null) {
            Text(peak, style = CallStyle.handStyle(), color = CallStyle.penColor(), modifier = Modifier.padding(top = CallStyle.gap))
        }
    }
}

@Composable
private fun HorizonRow(title: String, grade: HorizonGrade) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = CallStyle.rowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CallStyle.gap),
    ) {
        Text(CallCopy.horizonLine(title, grade), style = CallStyle.bodyStyle(), color = CallStyle.textColor(), modifier = Modifier.weight(1f))
        val mark = CallCopy.quizMark(grade)
        if (mark != null) QuizGlyph(mark)
    }
    HorizontalDivider(thickness = CallStyle.rowRule, color = NoCapColors.ink)
}

@Composable
private fun Source(rule: String?, canOpenPost: Boolean, onOpenPost: () -> Unit) {
    val stated = rule?.takeIf { it.isNotBlank() }
    if (stated == null && !canOpenPost) return
    Column(verticalArrangement = Arrangement.spacedBy(CallStyle.gap)) {
        if (stated != null) Text(CallCopy.sampleLine(stated), style = CallStyle.bodyStyle(), color = CallStyle.textColor())
        if (canOpenPost) InkButton("Open the post in Telegram", onClick = onOpenPost, filled = false, underlined = true, modifier = Modifier.fillMaxWidth())
    }
}
