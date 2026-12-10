package com.no_cap.ui.telegram

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.no_cap.telegram.GroupInfo
import com.no_cap.ui.common.BackBar
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.common.LoudScreen
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.groups.GroupsViewModel
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import java.time.Instant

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
    val model: GroupsViewModel = viewModel()
    val screen by model.ui.collectAsStateWithLifecycle()
    val now = Instant.now()
    val shown = pickerRows(groups, screen.rows.filter { it.yours }.map { it.group }, query, picked)
    LoudScreen(modifier) {
        BackBar(title = "Pick up to five groups", onBack = onBack)
        Column(
            Modifier.weight(1f).padding(horizontal = NoCapDimens.screenPad),
            verticalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
        ) {
            PublicChannelCard(screen.telegram, screen.dropped, picked, now, model::setPublicQuery, model::checkPublic, model::addPublic)
            SearchCard(query, loading, error, atLimit || picked.size >= MAX_PICKED_GROUPS, onQuery, onRetry)
            PickList(shown, picked, loading, now, onToggle, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun SearchCard(
    query: String,
    loading: Boolean,
    error: String?,
    atLimit: Boolean,
    onQuery: (String) -> Unit,
    onRetry: () -> Unit,
) {
    LoudCard {
        SearchRow(query, loading, onQuery, onRetry)
        if (atLimit) Text(PICK_LIMIT, style = GroupsStyle.smallStyle())
        error?.let {
            Text(it, color = NoCapColors.redInk, style = GroupsStyle.bodyStyle())
            InkButton("Retry", onClick = onRetry, filled = false)
        }
    }
}

@Composable
private fun PublicChannelCard(
    telegram: TelegramUi,
    dropped: String,
    picked: List<Long>,
    now: Instant,
    onQuery: (String) -> Unit,
    onCheck: () -> Unit,
    onAdd: () -> Unit,
) {
    LoudCard {
        CheckField(telegram.publicQuery, telegram.publicBusy, onQuery, onCheck)
        telegram.publicError?.let { Text(it, color = NoCapColors.redInk, style = GroupsStyle.bodyStyle()) }
        telegram.publicHit?.let { PublicHit(it, it.id in picked, now, onAdd) }
        if (dropped.isNotBlank()) Text(dropped, color = NoCapColors.redInk, style = GroupsStyle.smallStyle())
    }
}

@Composable
private fun CheckField(query: String, busy: Boolean, onQuery: (String) -> Unit, onCheck: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
        verticalAlignment = Alignment.Bottom,
    ) {
        InkField(query, onQuery, "Check a public channel: @name", "@name", onDone = onCheck, modifier = Modifier.weight(1f))
        if (busy) CheckSpinner() else InkButton("Check", onClick = onCheck, filled = false)
    }
}

@Composable
private fun CheckSpinner() {
    CircularProgressIndicator(
        color = NoCapColors.ink,
        strokeWidth = 3.dp,
        modifier = Modifier.padding(bottom = 12.dp).size(32.dp),
    )
}

@Composable
private fun PublicHit(group: GroupInfo, added: Boolean, now: Instant, onAdd: () -> Unit) {
    val stale = nothingInWindow(group.lastPostAt, now)
    Row(
        Modifier.fillMaxWidth().heightIn(min = NoCapDimens.touch),
        horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).alpha(if (stale) 0.55f else 1f)) {
            Text(group.title, color = if (stale) NoCapColors.text3 else NoCapColors.ink, style = GroupsStyle.nameStyle())
            ActivityLines(group, now, stale)
        }
        InkButton(if (added) "Added" else "Add", onClick = onAdd, enabled = !added)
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
        if (loading) CheckSpinner() else InkButton("Refresh", onClick = onRefresh, filled = false)
    }
}

@Composable
private fun PickList(
    groups: List<GroupInfo>,
    picked: List<Long>,
    loading: Boolean,
    now: Instant,
    onToggle: (Long) -> Unit,
    modifier: Modifier,
) {
    if (loading && groups.isEmpty()) {
        CircularProgressIndicator(color = NoCapColors.onGround, modifier = modifier)
        return
    }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(groups, key = { it.id }) { group -> PickRow(group, group.id in picked, now, onToggle) }
    }
}

@Composable
private fun PickRow(group: GroupInfo, selected: Boolean, now: Instant, onToggle: (Long) -> Unit) {
    val stale = nothingInWindow(group.lastPostAt, now)
    LoudCard(modifier = Modifier.clickable { onToggle(group.id) }) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = NoCapDimens.touch).alpha(if (stale) 0.55f else 1f),
            horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PickBox(selected, onToggle, group.id)
            Column(Modifier.weight(1f)) {
                Text(group.title, color = if (stale) NoCapColors.text3 else NoCapColors.ink, style = GroupsStyle.nameStyle())
                ActivityLines(group, now, stale)
            }
        }
    }
}

@Composable
private fun PickBox(selected: Boolean, onToggle: (Long) -> Unit, id: Long) {
    Checkbox(
        checked = selected,
        onCheckedChange = { onToggle(id) },
        colors = CheckboxDefaults.colors(
            checkedColor = NoCapColors.ground,
            uncheckedColor = NoCapColors.ink,
            checkmarkColor = NoCapColors.surface,
        ),
    )
}

@Composable
private fun ActivityLines(group: GroupInfo, now: Instant, stale: Boolean) {
    val color = if (stale) NoCapColors.text3 else NoCapColors.text2
    Text(groupMeta(group), color = color, style = GroupsStyle.smallStyle())
    Text(lastPostLabel(group.lastPostAt, now), color = color, style = GroupsStyle.smallStyle())
    if (stale) Text(NOTHING_IN_WINDOW, color = NoCapColors.text3, style = GroupsStyle.smallStyle())
}
