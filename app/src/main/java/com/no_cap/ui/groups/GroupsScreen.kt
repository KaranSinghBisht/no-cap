package com.no_cap.ui.groups

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.LiveStrip
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.common.LoudScreen
import com.no_cap.ui.common.SampleBanner
import com.no_cap.ui.common.Wordmark
import com.no_cap.ui.common.motion.MotionMath
import com.no_cap.ui.telegram.TelegramSlot
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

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
    onRefreshLive: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) {
        while (isActive) {
            onRefreshLive()
            delay(MotionMath.LIVE_REFRESH_MS.toLong())
        }
    }
    LoudScreen(modifier) {
        Wordmark("Groups, ranked · ${GroupsStyle.reportMonth()}")
        LiveStrip(ui.live)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            GroupsBody(ui, onOpen, onRetry, onReload, onAlerts, onAlertsRefused, onCheckNow, onConnect, onDisconnect, onPickGroups)
        }
    }
}

@Composable
private fun GroupsBody(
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
) {
    when (val phase = ui.phase) {
        GroupsPhase.Loading -> Centered { CircularProgressIndicator(color = NoCapColors.onGround) }
        GroupsPhase.NotConfigured -> Message("Server not configured", "This build has no server address.", null, onReload)
        is GroupsPhase.Failed -> Message(phase.message, null, "Retry", onReload)
        GroupsPhase.Ready -> if (ui.rows.isEmpty()) {
            Message("No groups to show", null, "Reload", onReload)
        } else {
            GroupList(ui, onOpen, onRetry, onAlerts, onAlertsRefused, onCheckNow, onConnect, onDisconnect, onPickGroups)
        }
    }
}

@Composable
private fun GroupList(
    ui: GroupsUi,
    onOpen: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onAlerts: (Boolean) -> Unit,
    onAlertsRefused: () -> Unit,
    onCheckNow: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onPickGroups: () -> Unit,
) {
    val rows = ui.rows.ranked()
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = NoCapDimens.screenPad),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
    ) {
        if (ui.dropped.isNotBlank()) item { DroppedLine(ui.dropped) }
        item { SampleBanner(BANNER) }
        item {
            LoudCard(enterKey = "alerts", delayMs = 70) {
                SampleAlertsRow(ui.alertsOn, ui.alertsRefused, onAlerts, onAlertsRefused, onCheckNow)
            }
        }
        itemsIndexed(rows, key = { _, row -> row.group.id }) { index, row ->
            GroupCard(row, index, onOpen, onRetry)
        }
        item { TelegramSlot(ui.telegram, onConnect, onDisconnect, onPickGroups) }
        if (ui.note.isNotBlank()) item { AboutSampleGroups(ui.note) }
        item { AttributionFooter() }
    }
}

@Composable
private fun DroppedLine(text: String) {
    LoudCard { Text(text, color = NoCapColors.redInk, style = GroupsStyle.bodyStyle()) }
}

@Composable
private fun AboutSampleGroups(note: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    LoudCard {
        Column(
            Modifier.fillMaxWidth().heightIn(min = NoCapDimens.touch).clickable { open = !open },
            verticalArrangement = Arrangement.Center,
        ) {
            Text("About the sample groups", style = GroupsStyle.nameStyle())
            if (open) Text(note, style = GroupsStyle.smallStyle())
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        content()
    }
}

@Composable
private fun Message(title: String, detail: String?, action: String?, onAction: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(NoCapDimens.screenPad), contentAlignment = Alignment.Center) {
        LoudCard {
            Text(title, style = GroupsStyle.nameStyle(), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            detail?.let { Text(it, style = GroupsStyle.bodyStyle(), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            action?.let { InkButton(it, onClick = onAction, modifier = Modifier.fillMaxWidth()) }
        }
    }
}
