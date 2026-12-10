package com.no_cap.ui.groups

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.no_cap.ui.common.GradeStamp
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.PaperSheet
import com.no_cap.ui.common.RedPenLine
import com.no_cap.ui.common.SignOff
import com.no_cap.ui.common.StickyNote
import com.no_cap.ui.telegram.TelegramSlot
import com.no_cap.ui.telegram.ownGroupNote
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens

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
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onPickGroups: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PaperSheet(modifier) {
        Column(Modifier.fillMaxSize()) {
            Masthead()
            StickyNote(BANNER)
            SampleAlertsRow(ui.alertsOn, ui.alertsRefused, onAlerts, onAlertsRefused, onCheckNow)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                GroupsBody(ui, onOpen, onRetry, onReload, onConnect, onDisconnect, onPickGroups)
            }
        }
    }
}

@Composable
private fun Masthead() {
    Column(Modifier.fillMaxWidth().padding(bottom = GroupsStyle.gap), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(GroupsStyle.MASTHEAD, style = GroupsStyle.mastheadStyle(), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(
            "Groups, ranked · ${GroupsStyle.reportMonth()}",
            style = GroupsStyle.subtitleStyle(),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun GroupsBody(
    ui: GroupsUi,
    onOpen: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onReload: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onPickGroups: () -> Unit,
) {
    when (val phase = ui.phase) {
        GroupsPhase.Loading -> Centered { CircularProgressIndicator(color = NoCapColors.ink) }
        GroupsPhase.NotConfigured -> Message("Server not configured", "This build has no server address.", null, onReload)
        is GroupsPhase.Failed -> Message(phase.message, null, "Retry", onReload)
        GroupsPhase.Ready -> if (ui.rows.isEmpty()) Message("No groups to show", null, "Reload", onReload) else GroupList(
            ui, onOpen, onRetry, onConnect, onDisconnect, onPickGroups,
        )
    }
}

@Composable
private fun GroupList(
    ui: GroupsUi,
    onOpen: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onPickGroups: () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(GroupsStyle.tight)) {
        if (ui.note.isNotBlank()) item { AboutSampleGroups(ui.note) }
        items(ui.rows.ranked(), key = { it.group.id }) { GroupCard(it, onOpen, onRetry) }
        item { TelegramSlot(ui.telegram, onConnect, onDisconnect, onPickGroups) }
        item { AttributionFooter() }
        item { SignOff(GroupsStyle.SIGN_OFF, Modifier.padding(top = GroupsStyle.gap, bottom = GroupsStyle.padding)) }
    }
}

@Composable
private fun AboutSampleGroups(note: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = GroupsStyle.tight),
        verticalArrangement = Arrangement.spacedBy(GroupsStyle.tight),
    ) {
        Text("About the sample groups", style = GroupsStyle.bodyStyle())
        if (open) Text(note, style = GroupsStyle.smallStyle())
    }
}

@Composable
private fun GroupCard(row: GroupRow, onOpen: (Long) -> Unit, onRetry: (Long) -> Unit) {
    val done = row.status as? RowStatus.Done
    val note = if (row.yours && done != null) ownGroupNote(done.report) else null
    val open = if (done != null && note == null) ({ onOpen(row.group.id) }) else null
    Column(Modifier.fillMaxWidth().let { if (open != null) it.clickable(onClick = open) else it }) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = GroupsStyle.gap),
            horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(GroupsStyle.tight)) {
                Text(if (row.yours) "your group" else GroupsStyle.STUDENT, style = GroupsStyle.labelStyle())
                Text(row.group.title, style = GroupsStyle.nameStyle())
                if (note != null) Text(note, style = GroupsStyle.bodyStyle()) else Status(row, onRetry)
                row.rule?.let { Text("Rule: $it", style = GroupsStyle.smallStyle()) }
            }
            if (done != null && note == null) {
                val mark = GroupsStyle.gradeMark(done.report.verdict)
                GradeStamp(mark.letter, mark.word, mark.description, GroupsStyle.verdictColor(done.report.verdict))
            }
        }
        HorizontalDivider(thickness = NoCapDimens.rowRule, color = NoCapColors.ink)
    }
}

@Composable
private fun Status(row: GroupRow, onRetry: (Long) -> Unit) {
    when (val s = row.status) {
        RowStatus.Waiting -> Text("Waiting to grade", style = GroupsStyle.bodyStyle())
        is RowStatus.Grading -> Progress(s)
        is RowStatus.Done -> Report(s)
        is RowStatus.Failed -> {
            Text(s.message, color = NoCapColors.redInk, style = GroupsStyle.bodyStyle())
            InkButton("Retry", onClick = { onRetry(row.group.id) }, filled = false)
        }
    }
}

@Composable
private fun Progress(s: RowStatus.Grading) {
    if (s.total == 0) {
        Text("Reading posts", style = GroupsStyle.bodyStyle())
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = NoCapColors.ink, trackColor = NoCapColors.rule)
    } else {
        Text("Grading ${s.done} of ${s.total} calls", style = GroupsStyle.bodyStyle())
        LinearProgressIndicator(
            progress = { s.done.toFloat() / s.total },
            modifier = Modifier.fillMaxWidth(),
            color = NoCapColors.ink,
            trackColor = NoCapColors.rule,
        )
    }
}

@Composable
private fun Report(s: RowStatus.Done) {
    val r = s.report
    Text(r.headline, style = GroupsStyle.bodyStyle())
    RedPenLine(GroupsStyle.BRAGGING, r.braggingCheck)
    if (r.failedCount > 0) {
        Text("${r.failedCount} calls couldn't be priced", style = GroupsStyle.smallStyle(), color = NoCapColors.redInk)
    }
    Text(GroupsStyle.updatedAgo(s.updatedAt), style = GroupsStyle.smallStyle())
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { content() }
}

@Composable
private fun Message(title: String, detail: String?, action: String?, onAction: () -> Unit) = Centered {
    Text(title, style = GroupsStyle.nameStyle(), textAlign = TextAlign.Center)
    detail?.let { Text(it, style = GroupsStyle.bodyStyle(), textAlign = TextAlign.Center) }
    action?.let { InkButton(it, onClick = onAction, modifier = Modifier.padding(top = GroupsStyle.padding)) }
}
