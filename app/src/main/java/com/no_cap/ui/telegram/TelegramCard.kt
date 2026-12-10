package com.no_cap.ui.telegram

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapDimens

/** The connect card under the sample groups, or the account row once Telegram is signed in. */
@Composable
fun TelegramSlot(
    telegram: TelegramUi,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onPickGroups: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (telegram.connected) AccountRow(telegram.firstName, onDisconnect, onPickGroups, modifier)
    else ConnectCard(onConnect, modifier)
}

@Composable
private fun ConnectCard(onConnect: () -> Unit, modifier: Modifier) {
    LoudCard(modifier = modifier.clickable(onClick = onConnect)) {
        Text(
            CONNECT_CARD,
            style = GroupsStyle.bodyStyle(),
            modifier = Modifier.fillMaxWidth().heightIn(min = NoCapDimens.touch),
        )
    }
}

@Composable
private fun AccountRow(firstName: String, onDisconnect: () -> Unit, onPickGroups: () -> Unit, modifier: Modifier) {
    LoudCard(modifier) {
        Text(connectedLine(firstName), style = GroupsStyle.bodyStyle())
        Column {
            InkButton("Change groups", onClick = onPickGroups, filled = false, modifier = Modifier.fillMaxWidth())
            InkButton("Disconnect", onClick = onDisconnect, filled = false, modifier = Modifier.fillMaxWidth())
        }
    }
}
