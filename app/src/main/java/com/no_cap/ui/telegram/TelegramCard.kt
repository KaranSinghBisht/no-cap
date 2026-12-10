package com.no_cap.ui.telegram

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.no_cap.ui.common.CapMark
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.common.LoudCard
import com.no_cap.ui.groups.GroupsStyle
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens
import com.no_cap.ui.theme.NoCapType
import java.util.Locale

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
    LoudCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CapTile()
            Text(
                "Grade your own groups".uppercase(Locale.US),
                style = NoCapType.heading,
                modifier = Modifier.weight(1f),
            )
        }
        Text(CONNECT_CARD, style = GroupsStyle.bodyStyle())
        InkButton("Connect Telegram", onClick = onConnect, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun CapTile() {
    Box(
        Modifier
            .size(44.dp)
            .border(NoCapDimens.borderIn, NoCapColors.ink, RoundedCornerShape(14.dp))
            .background(NoCapColors.highlight, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        CapMark(
            Modifier.size(34.dp, 20.dp),
            fill = NoCapColors.ink,
            strike = NoCapColors.ground,
            halo = NoCapColors.highlight,
            showStrike = false,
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
