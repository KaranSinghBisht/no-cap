package com.no_cap.ui.groups

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.no_cap.core.grade.GradeState
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport
import com.no_cap.ui.telegram.ownGroupNote
import com.no_cap.ui.common.GradeStamp
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.PaperSheet
import com.no_cap.ui.common.coinSubtitle
import com.no_cap.ui.common.coinTitle
import com.no_cap.ui.common.RedPenLine
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens

@Composable
fun GroupDetailScreen(
    report: GroupReport,
    onBack: () -> Unit,
    onOpenCall: (CallReport) -> Unit,
    modifier: Modifier = Modifier,
    yours: Boolean = false,
) {
    val note = if (yours) ownGroupNote(report) else null
    PaperSheet(modifier) {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(GroupsStyle.gap)) {
            item { InkButton("‹ Back", onClick = onBack, filled = false) }
            item { Header(report, yours, note) }
            if (note == null && report.calls.isEmpty()) item { Text("No calls found in the last 90 days.", style = GroupsStyle.bodyStyle()) }
            items(report.calls.sortedByDescending { it.postedAt }, key = { it.mint + it.postedAt }) { CallRow(it) { onOpenCall(it) } }
            item { AttributionFooter() }
        }
    }
}

@Composable
private fun Header(r: GroupReport, yours: Boolean, note: String?) {
    if (note != null) {
        Column(verticalArrangement = Arrangement.spacedBy(GroupsStyle.tight)) {
            Text("your group", style = GroupsStyle.labelStyle())
            Text(r.group.title, style = GroupsStyle.nameStyle())
            Text(note, style = GroupsStyle.bodyStyle())
        }
        return
    }
    val mark = GroupsStyle.gradeMark(r.verdict)
    Column(verticalArrangement = Arrangement.spacedBy(GroupsStyle.tight)) {
        Text(if (yours) "your group" else GroupsStyle.STUDENT, style = GroupsStyle.labelStyle())
        Row(horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(GroupsStyle.tight)) {
                Text(r.group.title, style = GroupsStyle.nameStyle())
                Text(
                    GroupsStyle.verdictLabel(r.verdict) + " (verdict by No Cap)",
                    color = GroupsStyle.verdictColor(r.verdict),
                    style = GroupsStyle.bodyStyle(),
                )
            }
            GradeStamp(mark.letter, mark.word, mark.description, GroupsStyle.verdictColor(r.verdict))
        }
        Text(r.headline, style = GroupsStyle.bodyStyle())
        RedPenLine(GroupsStyle.BRAGGING, r.braggingCheck)
        r.rule?.let { Text("Rule: $it", style = GroupsStyle.smallStyle()) }
        if (r.capped) Text("Showing ${r.calls.size} of ${r.totalBeforeCap} calls, spread over time.", style = GroupsStyle.smallStyle())
    }
}

@Composable
private fun CallRow(c: CallReport, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = GroupsStyle.tight)) {
        Text(coinTitle(c.symbol, c.name, c.mint), style = GroupsStyle.nameStyle())
        coinSubtitle(c.symbol, c.name)?.let { Text(it, style = GroupsStyle.smallStyle()) }
        Text("Posted ${GroupsStyle.time(c.postedAt)}", style = GroupsStyle.smallStyle())
        when {
            c.failed -> Text("Prices unavailable", color = NoCapColors.redInk, style = GroupsStyle.bodyStyle())
            c.state == GradeState.NO_TRADES -> Text("no trade in the first hour", style = GroupsStyle.bodyStyle())
            c.state == GradeState.UNKNOWN -> Text("No price history", style = GroupsStyle.bodyStyle())
            else -> Values(c)
        }
        HorizontalDivider(thickness = NoCapDimens.rowRule, color = NoCapColors.ink, modifier = Modifier.padding(top = GroupsStyle.tight))
    }
}

@Composable
private fun Values(c: CallReport) {
    Text(
        "\$10 → 1 h ${GroupsStyle.horizonText(c.h1)} · 1 day ${GroupsStyle.horizonText(c.d1)} · 7 days ${GroupsStyle.horizonText(c.d7)}",
        style = GroupsStyle.bodyStyle(),
    )
    c.peakValue?.let { Text("Your \$10 peaked at ${GroupsStyle.dollars(it)}", style = GroupsStyle.smallStyle()) }
}
