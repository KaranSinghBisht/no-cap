package com.no_cap.alerts

import com.no_cap.MainActivity
import android.content.Intent
import android.app.PendingIntent
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.no_cap.R

private const val CHANNEL_ID = "group_calls"
private const val CHANNEL_NAME = "Calls from your groups"
private const val GROUP_KEY = "com.no_cap.alerts.CALLS"
private const val SUMMARY_ID = 0x4E43

/** Posts one alert. The channel is created the first time a notification is shown, at default importance. */
class AlertNotifier(private val context: Context) {
    fun show(notice: AlertNotice) {
        val manager = context.getSystemService(NotificationManager::class.java)
            ?: throw IllegalStateException("Notifications are unavailable")
        if (!canPost(manager)) throw SecurityException("Notifications are off")
        ensureChannel(manager)
        manager.notify(alertRequestCode(notice.call.groupId, notice.mint), build(notice))
        manager.notify(SUMMARY_ID, summary())
    }

    private fun build(notice: AlertNotice): android.app.Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_nocap)
            .setContentTitle(notice.title)
            .setContentText(notice.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notice.text))
            .setAutoCancel(true)
            .setContentIntent(AlertIntent.pending(context, notice))
            .setGroup(GROUP_KEY)
            .build()

    /**
     * Android bundles four or more alerts by itself, and a tap on that bundle opens the app without the coin.
     * An explicit summary keeps each alert tappable once the bundle is expanded, and opens the groups list when not.
     */
    private fun summary(): android.app.Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_nocap)
            .setContentTitle("New calls from your groups")
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build()

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context,
        SUMMARY_ID,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun ensureChannel(manager: NotificationManager) {
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT)
        manager.createNotificationChannel(channel)
    }

    private fun canPost(manager: NotificationManager): Boolean {
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        return granted == PackageManager.PERMISSION_GRANTED
    }
}
