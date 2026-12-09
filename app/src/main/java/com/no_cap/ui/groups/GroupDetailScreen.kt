package com.no_cap.ui.groups

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.no_cap.core.grade.GradeState
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport

@Composable
fun GroupDetailScreen(report: GroupReport, onBack: () -> Unit, onOpenCall: (CallReport) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(GroupsStyle.padding),
        verticalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
    ) {
        item { OutlinedButton(onClick = onBack) { Text("Back") } }
        item { Header(report) }
        if (report.calls.isEmpty()) item { Text("No calls found in the last 90 days.") }
        items(report.calls.sortedByDescending { it.postedAt }, key = { it.mint + it.postedAt }) { CallCard(it) { onOpenCall(it) } }
        item { AttributionFooter() }
    }
}

@Composable
private fun Header(r: GroupReport) {
    Column(verticalArrangement = Arrangement.spacedBy(GroupsStyle.gap)) {
        Text(r.group.title, style = MaterialTheme.typography.headlineSmall)
        Text(GroupsStyle.verdictLabel(r.verdict) + " (verdict by No Cap)", color = GroupsStyle.verdictColor(r.verdict), style = MaterialTheme.typography.titleMedium)
        Text(r.headline)
        Text(r.braggingCheck)
        r.rule?.let { Text("Rule: $it", style = MaterialTheme.typography.bodySmall) }
        if (r.capped) Text("Showing ${r.calls.size} of ${r.totalBeforeCap} calls, spread over time.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun CallCard(c: CallReport, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(GroupsStyle.padding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(c.symbol ?: c.mint.take(4) + "…" + c.mint.takeLast(4), style = MaterialTheme.typography.titleMedium)
            c.name?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            Text("Posted ${GroupsStyle.time(c.postedAt)}", style = MaterialTheme.typography.bodySmall)
            when {
                c.failed -> Text("Prices unavailable", color = MaterialTheme.colorScheme.error)
                c.state == GradeState.NO_TRADES -> Text("NO_TRADES: nothing traded in the hour after the post")
                c.state == GradeState.UNKNOWN -> Text("No price history")
                else -> Values(c)
            }
        }
    }
}

@Composable
private fun Values(c: CallReport) {
    Text("\$10 → 1 h ${GroupsStyle.horizonText(c.h1)} · 1 day ${GroupsStyle.horizonText(c.d1)} · 7 days ${GroupsStyle.horizonText(c.d7)}")
    c.peakValue?.let { Text("Peak ${GroupsStyle.dollars(it)}", style = MaterialTheme.typography.bodySmall) }
}
