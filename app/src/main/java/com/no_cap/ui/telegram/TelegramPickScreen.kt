package com.no_cap.ui.telegram

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.no_cap.telegram.GroupInfo
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.PaperSheet
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors

@Composable
fun TelegramPickScreen(
    groups: List<GroupInfo>,
    query: String,
    picked: List<Long>,
    loading: Boolean,
    error: String?,
    atLimit: Boolean,
    onQuery: (String) -> Unit,
    onToggle: (Long) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = filterByTitle(groups, query)
    PaperSheet(modifier) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(GroupsStyle.gap)) {
            InkButton("‹ Back", onClick = onBack, filled = false)
            Text("Pick up to five groups", style = GroupsStyle.nameStyle())
            InkField(query, onQuery, "Search", "Search by name", onDone = {}, secret = false)
            if (atLimit || picked.size >= MAX_PICKED_GROUPS) Text(PICK_LIMIT, style = GroupsStyle.smallStyle())
            error?.let {
                Text(it, color = NoCapColors.redInk, style = GroupsStyle.bodyStyle())
                InkButton("Retry", onClick = onRetry, filled = false)
            }
            PickList(shown, picked, loading, onToggle, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun PickList(
    groups: List<GroupInfo>,
    picked: List<Long>,
    loading: Boolean,
    onToggle: (Long) -> Unit,
    modifier: Modifier,
) {
    if (loading && groups.isEmpty()) {
        CircularProgressIndicator(color = NoCapColors.ink, modifier = modifier)
        return
    }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(GroupsStyle.tight)) {
        items(groups, key = { it.id }) { group ->
            PickRow(group, group.id in picked, onToggle)
        }
    }
}

@Composable
private fun PickRow(group: GroupInfo, selected: Boolean, onToggle: (Long) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = GroupsStyle.tight),
        horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = selected,
            onCheckedChange = { onToggle(group.id) },
            colors = CheckboxDefaults.colors(
                checkedColor = NoCapColors.ink,
                uncheckedColor = NoCapColors.ink,
                checkmarkColor = NoCapColors.paper,
            ),
        )
        Column(Modifier.weight(1f).clickable { onToggle(group.id) }) {
            Text(group.title, style = GroupsStyle.nameStyle())
            Text(groupMeta(group), style = GroupsStyle.smallStyle())
        }
    }
}
