package com.no_cap.ui.telegram

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.no_cap.telegram.GroupInfo
import com.no_cap.ui.common.BackBar
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.common.LoudScreen
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens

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
    LoudScreen(modifier) {
        BackBar(title = "Pick up to five groups", onBack = onBack)
        Column(
            Modifier.weight(1f).padding(horizontal = NoCapDimens.screenPad),
            verticalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
        ) {
            LoudCard {
                SearchRow(query, loading, onQuery, onRetry)
                if (atLimit || picked.size >= MAX_PICKED_GROUPS) Text(PICK_LIMIT, style = GroupsStyle.smallStyle())
                error?.let {
                    Text(it, color = NoCapColors.redInk, style = GroupsStyle.bodyStyle())
                    InkButton("Retry", onClick = onRetry, filled = false)
                }
            }
            PickList(shown, picked, loading, onToggle, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun SearchRow(query: String, loading: Boolean, onQuery: (String) -> Unit, onRefresh: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
        verticalAlignment = Alignment.Bottom,
    ) {
        InkField(query, onQuery, "Search", "Search by name", onDone = {}, modifier = Modifier.weight(1f))
        if (loading) {
            CircularProgressIndicator(
                color = NoCapColors.ink,
                strokeWidth = 3.dp,
                modifier = Modifier.padding(bottom = 12.dp).size(32.dp),
            )
        } else {
            InkButton("Refresh", onClick = onRefresh, filled = false)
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
        CircularProgressIndicator(color = NoCapColors.onGround, modifier = modifier)
        return
    }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(groups, key = { it.id }) { group ->
            PickRow(group, group.id in picked, onToggle)
        }
    }
}

@Composable
private fun PickRow(group: GroupInfo, selected: Boolean, onToggle: (Long) -> Unit) {
    LoudCard(modifier = Modifier.clickable { onToggle(group.id) }) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = NoCapDimens.touch),
            horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggle(group.id) },
                colors = CheckboxDefaults.colors(
                    checkedColor = NoCapColors.ground,
                    uncheckedColor = NoCapColors.ink,
                    checkmarkColor = NoCapColors.surface,
                ),
            )
            Column(Modifier.weight(1f)) {
                Text(group.title, style = GroupsStyle.nameStyle())
                Text(groupMeta(group), style = GroupsStyle.smallStyle())
            }
        }
    }
}
