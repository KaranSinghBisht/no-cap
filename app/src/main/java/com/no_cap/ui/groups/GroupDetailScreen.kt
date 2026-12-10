package com.no_cap.ui.groups

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.no_cap.core.grade.GradeState
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport
import com.no_cap.ui.common.BackBar
import com.no_cap.ui.common.CapAvatar
import com.no_cap.ui.common.FillBars
import com.no_cap.ui.common.HeroMoney
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.common.ZigzagCard
import com.no_cap.ui.common.LoudScreen
import com.no_cap.ui.common.VerdictStamp
import com.no_cap.ui.common.coinSubtitle
import com.no_cap.ui.common.coinTitle
import com.no_cap.ui.common.motion.bragBars
import com.no_cap.ui.common.motion.callsLine
import com.no_cap.ui.common.motion.initials
import com.no_cap.ui.common.motion.splitSample
import com.no_cap.ui.telegram.ownGroupNote
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType

@Composable
fun GroupDetailScreen(
    report: GroupReport,
    onBack: () -> Unit,
    onOpenCall: (CallReport) -> Unit,
    modifier: Modifier = Modifier,
    yours: Boolean = false,
) {
    val note = if (yours) ownGroupNote(report) else null
    val (name, _) = splitSample(report.group.title)
    LoudScreen(modifier) {
        BackBar(title = name, onBack = onBack)
        LazyColumn(
            Modifier.fillMaxSize().weight(1f),
            contentPadding = PaddingValues(horizontal = NoCapDimens.screenPad, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Header(report, yours, note) }
            if (note == null && report.calls.isEmpty()) {
                item { LoudCard { Text("No calls found in the last 90 days.", style = GroupsStyle.bodyStyle()) } }
            }
            items(report.calls.sortedByDescending { it.postedAt }, key = { it.mint + it.postedAt }) { call ->
                CallRow(call) { onOpenCall(call) }
            }
            item { AttributionFooter() }
        }
    }
}

@Composable
private fun Header(report: GroupReport, yours: Boolean, note: String?) {
    val (name, sample) = splitSample(report.group.title)
    val key = "d:${report.group.id}:${report.verdict}"
    ZigzagCard {
        if (yours) Text("your group", style = GroupsStyle.labelStyle())
        RowIdentity(name, sample, report, note, key)
        if (note != null) {
            Text(note, style = GroupsStyle.bodyStyle())
        } else {
            GradedHeader(report, key)
        }
    }
}

@Composable
private fun GradedHeader(report: GroupReport, key: String) {
    val summary = report.summary
    HeroMoney(summary.invested, summary.back, key, 0)
    Text(callsLine(summary.n, summary.horizon), style = GroupsStyle.smallStyle())
    Text(GroupsStyle.verdictLabel(report.verdict) + " (verdict by No Cap)", style = GroupsStyle.bodyStyle())
    FillBars(bragBars(summary.doubledCount, summary.upCount, summary.n, summary.horizon), key, 0)
    Text(report.headline, style = GroupsStyle.smallStyle())
    Text(report.braggingCheck, style = GroupsStyle.smallStyle())
    report.rule?.let { Text("Rule: $it", style = GroupsStyle.smallStyle()) }
    if (report.capped) {
        Text("Showing ${report.calls.size} of ${report.totalBeforeCap} calls, spread over time.", style = GroupsStyle.smallStyle())
    }
}

@Composable
private fun RowIdentity(name: String, sample: Boolean, report: GroupReport, note: String?, key: String) {
    androidx.compose.foundation.layout.Row(
        horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        CapAvatar(initials(report.group.title), if (note == null) report.verdict else null, key, 0)
        Column(Modifier.weight(1f)) {
            Text(name.uppercase(), style = NoCapType.heading, maxLines = 2)
            if (sample) Text("(sample)", style = GroupsStyle.smallStyle())
        }
        if (note == null) VerdictStamp(report.verdict, key, 0, large = true)
    }
}

@Composable
private fun CallRow(call: CallReport, onClick: () -> Unit) {
    LoudCard(modifier = Modifier.clickable(onClick = onClick)) {
        Column(Modifier.fillMaxWidth().heightIn(min = NoCapDimens.touch), verticalArrangement = Arrangement.spacedBy(GroupsStyle.tight)) {
            Text(coinTitle(call.symbol, call.name, call.mint), style = NoCapType.heading.copy(fontSize = NoCapType.name.fontSize))
            coinSubtitle(call.symbol, call.name)?.let { Text(it, style = GroupsStyle.smallStyle()) }
            Text("Posted ${GroupsStyle.time(call.postedAt)}", style = GroupsStyle.smallStyle())
            CallValues(call)
        }
    }
}

@Composable
private fun CallValues(call: CallReport) {
    when {
        call.failed -> Text("Prices unavailable", color = NoCapColors.redInk, style = GroupsStyle.bodyStyle())
        call.state == GradeState.NO_TRADES -> Text("no trade in the first hour", style = GroupsStyle.bodyStyle())
        call.state == GradeState.UNKNOWN -> Text("No price history", style = GroupsStyle.bodyStyle())
        else -> {
            Text(
                "\$10 → 1 h ${GroupsStyle.horizonText(call.h1)} · 1 day ${GroupsStyle.horizonText(call.d1)} · 7 days ${GroupsStyle.horizonText(call.d7)}",
                style = GroupsStyle.bodyStyle(),
            )
            call.peakValue?.let { Text("Your \$10 peaked at ${GroupsStyle.dollars(it)}", style = GroupsStyle.smallStyle()) }
        }
    }
}
