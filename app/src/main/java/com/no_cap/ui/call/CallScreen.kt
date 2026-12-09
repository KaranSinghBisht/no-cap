package com.no_cap.ui.call

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.no_cap.grading.CallReport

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
    val layout = (phase as? ChartPhase.Ready)?.let { ready ->
        ChartMath.buildChart(ready.candles, postSec, call.entryPrice, ChartMath.gradedHorizons(call.h1, call.d1, call.d7))
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(CallStyle.padding),
        verticalArrangement = Arrangement.spacedBy(CallStyle.sectionGap),
    ) {
        OutlinedButton(onClick = onBack, colors = CallStyle.backButtonColors()) {
            Text("Back", style = CallStyle.buttonStyle())
        }
        Header(call, groupTitle)
        ChartSlot(phase, layout, chart::load)
        Values(call, layout?.peakSecondsAfterEntry)
        Source(rule, canOpenPost, onOpenPost)
        Footer()
    }
}

@Composable
private fun Header(call: CallReport, groupTitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(CallStyle.gap)) {
        Text(CallCopy.symbolOrMint(call.symbol, call.mint), style = CallStyle.titleStyle(), color = CallStyle.textColor())
        val name = call.name?.trim()?.takeIf { it.isNotEmpty() && it != call.symbol }
        if (name != null) Text(name, style = CallStyle.bodyStyle(), color = CallStyle.textColor())
        Text(groupTitle, style = CallStyle.bodyStyle(), color = CallStyle.mutedColor())
        Text(CallStyle.postTime(call.postedAt), style = CallStyle.smallStyle(), color = CallStyle.mutedColor())
        Text(CallCopy.entryLine(call.entryPrice), style = CallStyle.bodyStyle(), color = CallStyle.textColor())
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
        if (onRetry != null) RetryButton(onRetry)
    }
}

@Composable
private fun RetryButton(onRetry: () -> Unit) {
    Button(onClick = onRetry, colors = CallStyle.filledButtonColors()) {
        Text("Retry", style = CallStyle.buttonStyle())
    }
}

@Composable
private fun Values(call: CallReport, peakAfter: Long?) {
    Column(verticalArrangement = Arrangement.spacedBy(CallStyle.gap)) {
        if (call.failed) Text("Prices unavailable", style = CallStyle.bodyStyle(), color = CallStyle.errorColor())
        Text(CallCopy.horizonLine("1 hour", call.h1), style = CallStyle.bodyStyle(), color = CallStyle.textColor())
        Text(CallCopy.horizonLine("1 day", call.d1), style = CallStyle.bodyStyle(), color = CallStyle.textColor())
        Text(CallCopy.horizonLine("7 days", call.d7), style = CallStyle.bodyStyle(), color = CallStyle.textColor())
        val peak = CallCopy.peakLine(call.peakValue, peakAfter)
        if (peak != null) Text(peak, style = CallStyle.bodyStyle(), color = CallStyle.textColor())
    }
}

@Composable
private fun Source(rule: String?, canOpenPost: Boolean, onOpenPost: () -> Unit) {
    val stated = rule?.takeIf { it.isNotBlank() }
    if (stated == null && !canOpenPost) return
    Column(verticalArrangement = Arrangement.spacedBy(CallStyle.gap)) {
        if (stated != null) Text(CallCopy.sampleLine(stated), style = CallStyle.bodyStyle(), color = CallStyle.textColor())
        if (canOpenPost) {
            Button(onClick = onOpenPost, colors = CallStyle.filledButtonColors()) {
                Text("Open the post in Telegram", style = CallStyle.buttonStyle())
            }
        }
    }
}

@Composable
private fun Footer() {
    Column(verticalArrangement = Arrangement.spacedBy(CallStyle.gap)) {
        Text("On-chain data provided by GeckoTerminal", style = CallStyle.smallStyle(), color = CallStyle.mutedColor())
        Text("Values and verdicts by No Cap", style = CallStyle.smallStyle(), color = CallStyle.mutedColor())
    }
}
