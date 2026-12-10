package com.no_cap.ui.groups

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.no_cap.BuildConfig
import com.no_cap.ui.telegram.PickedIds
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens

private const val ALERTS_OFF = "Notifications are off for No Cap. Turn them on in Settings to get alerts."
private const val OWN_ALERTS = "Alerts for new calls"
private const val OWN_ALERTS_DETAIL = "your groups, and Early Birds (sample)"
private const val SAMPLE_ALERTS = "Live alerts from Early Birds (sample)"

internal fun alertSwitchLabel(hasPicks: Boolean): Pair<String, String?> =
    if (hasPicks) OWN_ALERTS to OWN_ALERTS_DETAIL else SAMPLE_ALERTS to null

@Composable
fun SampleAlertsRow(
    enabled: Boolean,
    refused: Boolean,
    onAlerts: (Boolean) -> Unit,
    onRefused: () -> Unit,
    onCheckNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onAlerts(true) else onRefused()
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(GroupsStyle.gap)) {
        AlertSwitch(enabled) { want -> onSwitch(want, context, ask, onAlerts) }
        if (enabled) LastCheckLine()
        if (refused && !enabled) RefusedNote()
        if (BuildConfig.DEBUG) DebugCheckNow(onCheckNow)
    }
}

@Composable
private fun AlertSwitch(enabled: Boolean, onChecked: (Boolean) -> Unit) {
    val label = alertSwitchLabel(PickedIds.open(LocalContext.current).read().isNotEmpty())
    Row(
        Modifier.fillMaxWidth().heightIn(min = NoCapDimens.touch),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(GroupsStyle.tight)) {
            Text(label.first, style = GroupsStyle.largeStyle())
            label.second?.let { Text(it, style = GroupsStyle.smallStyle()) }
        }
        Switch(
            checked = enabled,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(
                checkedTrackColor = NoCapColors.ink,
                checkedThumbColor = NoCapColors.paper,
                uncheckedTrackColor = NoCapColors.desk,
                uncheckedThumbColor = NoCapColors.ink,
                uncheckedBorderColor = NoCapColors.ink,
            ),
        )
    }
}

@Composable
private fun RefusedNote() {
    Text(ALERTS_OFF, style = GroupsStyle.bodyStyle(), color = NoCapColors.redInk)
}

private fun onSwitch(
    want: Boolean,
    context: Context,
    ask: ActivityResultLauncher<String>,
    onAlerts: (Boolean) -> Unit,
) {
    if (!want) {
        onAlerts(false)
        return
    }
    if (notificationsAllowed(context)) onAlerts(true) else ask.launch(Manifest.permission.POST_NOTIFICATIONS)
}

private fun notificationsAllowed(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
    return granted == PackageManager.PERMISSION_GRANTED
}
