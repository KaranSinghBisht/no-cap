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
import com.no_cap.ui.common.InkButton
import com.no_cap.ui.theme.NoCapColors
import com.no_cap.ui.theme.NoCapDimens

private const val ALERTS_OFF = "Notifications are off for No Cap. Turn them on in Settings to get alerts."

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
        if (refused && !enabled) RefusedNote()
        if (BuildConfig.DEBUG) InkButton("Check now", onClick = onCheckNow, filled = false)
    }
}

@Composable
private fun AlertSwitch(enabled: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = NoCapDimens.touch),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GroupsStyle.gap),
    ) {
        Text("Live alerts from Early Birds (sample)", style = GroupsStyle.largeStyle(), modifier = Modifier.weight(1f))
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
