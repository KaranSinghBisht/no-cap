package com.no_cap.ui.groups

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.no_cap.data.store.AlertCheck
import com.no_cap.data.store.LocalStore
import com.no_cap.data.store.NoCapStore
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val REFRESH_MS = 20_000L

/** Small print under the alerts switch: when your groups were last checked and what was found. */
@Composable
internal fun LastCheckLine() {
    val context = LocalContext.current
    val check by produceState<AlertCheck?>(null, context) {
        val store = NoCapStore(LocalStore.open(context.applicationContext))
        while (true) {
            value = store.alertCheck()
            delay(REFRESH_MS)
        }
    }
    val shown = check ?: return
    Text(lastCheckLine(shown), style = GroupsStyle.smallStyle())
}

/** "Last check 7:42 PM: read 3 of 4 groups, 2 new calls. Telegram asked us to wait." */
internal fun lastCheckLine(check: AlertCheck, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = DateTimeFormatter.ofPattern("h:mm a", Locale.US).format(Instant.ofEpochSecond(check.at).atZone(zone))
    val head = "Last check $time"
    val note = check.note?.trim().orEmpty()
    if (check.groups == 0) return if (note.isEmpty()) head else "$head: $note"
    val groups = if (check.groups == 1) "group" else "groups"
    val read = "read ${check.read} of ${check.groups} $groups"
    val started = if (check.started > 0) ", now watching ${check.started}" else ""
    val calls = when (check.newCalls) {
        0 -> "no new calls"
        1 -> "1 new call"
        else -> "${check.newCalls} new calls"
    }
    val tail = if (note.isEmpty()) "" else ". $note"
    return "$head: $read$started, $calls$tail"
}
