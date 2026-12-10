package com.no_cap.telegramtest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.no_cap.telegram.SourceState

/** Debug-only screen for the milestone 1 Telegram check on Telegram's test servers. */
@Composable
fun TelegramTestScreen(
    ui: TelegramTestUi,
    onPhone: (String) -> Unit,
    onCode: (String) -> Unit,
    onPassword: (String) -> Unit,
    onLoadGroups: () -> Unit,
    onRegister: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Telegram test servers", style = MaterialTheme.typography.titleMedium)
        val server = when (ui.serverReached) { true -> "test server reached"; false -> "test server unreachable"; null -> "contacting test server" }
        Text("TDLib ${ui.tdlibVersion ?: "not loaded"} · $server · ${describe(ui.state)}", style = MaterialTheme.typography.bodySmall)
        when (val state = ui.state) {
            SourceState.NeedsPhone -> Entry("Test phone number", "Send", onPhone)
            is SourceState.NeedsCode -> Entry("Code", "Check", onCode)
            is SourceState.NeedsPassword -> Entry("Password (hint: ${state.hint})", "Check", onPassword)
            SourceState.Ready -> Button(onClick = onLoadGroups) { Text("List groups") }
            is SourceState.FinishInTelegram -> if (state.step == "creating the account") {
                Button(onClick = onRegister) { Text("Create test account (test servers only)") }
            }
            else -> Unit
        }
        ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ui.groups, key = { it.id }) { group ->
                val kind = if (group.isChannel) "channel" else "group"
                Text("${group.title} · $kind · ${group.memberCount ?: "?"} members", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Entry(label: String, action: String, onSubmit: (String) -> Unit) {
    var value by remember(label) { mutableStateOf("") }
    OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text(label) }, modifier = Modifier.fillMaxWidth())
    Button(onClick = { onSubmit(value) }, enabled = value.isNotBlank()) { Text(action) }
}

private fun describe(state: SourceState): String = when (state) {
    SourceState.Starting -> "starting"
    SourceState.NeedsPhone -> "waiting for a phone number"
    is SourceState.NeedsCode -> "code sent to ${state.sentTo}" + if (state.how.isNotEmpty()) " (${state.how})" else ""
    is SourceState.NeedsPassword -> "two-step password needed"
    SourceState.Ready -> "logged in"
    is SourceState.FinishInTelegram -> "finish ${state.step} in Telegram first"
    SourceState.SignedOut -> "signed out"
    is SourceState.Failed -> "failed: ${state.reason}"
}
