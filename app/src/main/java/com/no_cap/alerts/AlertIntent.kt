package com.no_cap.alerts

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.no_cap.MainActivity
import com.no_cap.grading.CallReport

/** The call page a notification tap opens. */
data class OpenedAlert(
    val call: CallReport,
    val groupTitle: String,
    val rule: String?,
)

/** Explicit extras on [MainActivity]. The pending intent is immutable. */
object AlertIntent {
    private const val MINT = "com.no_cap.alert.MINT"
    private const val SYMBOL = "com.no_cap.alert.SYMBOL"
    private const val NAME = "com.no_cap.alert.NAME"
    private const val CALLED_AT = "com.no_cap.alert.CALLED_AT"
    private const val GROUP_ID = "com.no_cap.alert.GROUP_ID"
    private const val GROUP_TITLE = "com.no_cap.alert.GROUP_TITLE"
    private const val RULE = "com.no_cap.alert.RULE"

    private val keys = listOf(MINT, SYMBOL, NAME, CALLED_AT, GROUP_ID, GROUP_TITLE, RULE)

    fun pending(context: Context, notice: AlertNotice): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val request = alertRequestCode(notice.call.groupId, notice.mint)
        return PendingIntent.getActivity(context, request, intent(context, notice), flags)
    }

    fun read(intent: Intent): OpenedAlert? {
        val mint = intent.getStringExtra(MINT)?.takeIf { it.isNotBlank() } ?: return null
        if (!intent.hasExtra(CALLED_AT)) return null
        val title = intent.getStringExtra(GROUP_TITLE)?.takeIf { it.isNotBlank() } ?: "Early Birds (sample)"
        val rule = intent.getStringExtra(RULE)?.trim()?.takeIf { it.isNotEmpty() }
        return OpenedAlert(alertCallReport(liveCall(intent, mint, title, rule)), title, rule)
    }

    fun clear(intent: Intent) {
        keys.forEach(intent::removeExtra)
    }

    private fun intent(context: Context, notice: AlertNotice): Intent {
        val call = notice.call
        return Intent(context, MainActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MINT, call.mint)
            putExtra(SYMBOL, call.symbol)
            putExtra(NAME, call.name)
            putExtra(CALLED_AT, call.calledAt)
            putExtra(GROUP_ID, call.groupId)
            putExtra(GROUP_TITLE, call.groupTitle)
            putExtra(RULE, call.rule)
        }
    }

    private fun liveCall(intent: Intent, mint: String, title: String, rule: String?) = LiveCall(
        mint = mint,
        symbol = intent.getStringExtra(SYMBOL),
        name = intent.getStringExtra(NAME),
        pool = "",
        calledAt = intent.getLongExtra(CALLED_AT, 0L),
        volumeUsd = null,
        groupId = intent.getLongExtra(GROUP_ID, 0L),
        groupTitle = title,
        rule = rule,
    )
}
