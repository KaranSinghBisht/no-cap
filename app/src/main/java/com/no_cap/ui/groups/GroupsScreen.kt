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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

private const val BANNER = "Sample groups · posts follow a stated rule, prices are real"

@Composable
fun GroupsScreen(
    ui: GroupsUi,
    onOpen: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onReload: () -> Unit,
    onAlerts: (Boolean) -> Unit,
    onAlertsRefused: () -> Unit,
    onCheckNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        Text("Groups, ranked", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(GroupsStyle.padding))
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
            Text(BANNER, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(GroupsStyle.padding))
        }
        SampleAlertsRow(ui.alertsOn, ui.alertsRefused, onAlerts, onAlertsRefused, onCheckNow)
        when (val phase = ui.phase) {
            GroupsPhase.Loading -> Centered { CircularProgressIndicator() }
            GroupsPhase.NotConfigured -> Message("Server not configured", "This build has no server address.", null, onReload)
            is GroupsPhase.Failed -> Message(phase.message, null, "Retry", onReload)
            GroupsPhase.Ready -> if (ui.rows.isEmpty()) Message("No groups to show", null, "Reload", onReload) else GroupList(ui, onOpen, onRetry)
        }
    }
}

@Composable
private fun GroupList(ui: GroupsUi, onOpen: (Long) -> Unit, onRetry: (Long) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(GroupsStyle.padding),
        verticalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
    ) {
        if (ui.note.isNotBlank()) item { Text(ui.note, style = MaterialTheme.typography.bodySmall) }
        items(ui.rows.ranked(), key = { it.group.id }) { GroupCard(it, onOpen, onRetry) }
        item { AttributionFooter() }
    }
}

@Composable
private fun GroupCard(row: GroupRow, onOpen: (Long) -> Unit, onRetry: (Long) -> Unit) {
    val open = (row.status as? RowStatus.Done)?.let { { onOpen(row.group.id) } }
    Card(Modifier.fillMaxWidth().let { if (open != null) it.clickable(onClick = open) else it }) {
        Column(Modifier.padding(GroupsStyle.padding), verticalArrangement = Arrangement.spacedBy(GroupsStyle.gap)) {
            Text(row.group.title, style = MaterialTheme.typography.titleMedium)
            when (val s = row.status) {
                RowStatus.Waiting -> Text("Waiting to grade", style = MaterialTheme.typography.bodyMedium)
                is RowStatus.Grading -> Progress(s)
                is RowStatus.Done -> Report(s)
                is RowStatus.Failed -> {
                    Text(s.message, color = MaterialTheme.colorScheme.error)
                    Button(onClick = { onRetry(row.group.id) }) { Text("Retry") }
                }
            }
            row.rule?.let { Text("Rule: $it", style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun Progress(s: RowStatus.Grading) {
    if (s.total == 0) {
        Text("Reading posts", style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        Text("Grading ${s.done} of ${s.total} calls", style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(progress = { s.done.toFloat() / s.total }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Report(s: RowStatus.Done) {
    val r = s.report
    Text(GroupsStyle.verdictLabel(r.verdict), style = MaterialTheme.typography.titleLarge, color = GroupsStyle.verdictColor(r.verdict))
    Text(r.headline, style = MaterialTheme.typography.bodyMedium)
    Text(r.braggingCheck, style = MaterialTheme.typography.bodyMedium)
    if (r.failedCount > 0) Text("${r.failedCount} calls couldn't be priced", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    Text(GroupsStyle.updatedAgo(s.updatedAt), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { content() }
}

@Composable
private fun Message(title: String, detail: String?, action: String?, onAction: () -> Unit) = Centered {
    Text(title, style = MaterialTheme.typography.titleMedium)
    detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    action?.let { Button(onClick = onAction, modifier = Modifier.padding(GroupsStyle.padding)) { Text(it) } }
}
