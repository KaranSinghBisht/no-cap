package com.no_cap.alerts

import com.no_cap.data.store.NoCapStore
import com.no_cap.grading.GroupReport
import java.time.Instant

/** One notification the worker should post. */
data class AlertNotice(
    val mint: String,
    val title: String,
    val text: String,
    val call: LiveCall,
)

/**
 * Which live calls still need a notification, and the words on each one.
 * [plan] does not write. [remember] records the mints that were actually posted.
 */
class AlertDecider(
    private val source: AlertSource,
    private val store: NoCapStore,
    private val now: () -> Instant = Instant::now,
) {
    suspend fun plan(): List<AlertNotice> {
        val seen = store.notifiedMints(now()).toMutableSet()
        val fresh = selectFresh(source.newCalls(), seen)
        return noticesFor(fresh)
    }

    suspend fun remember(notices: Collection<AlertNotice>) {
        store.rememberNotified(notices.map { alertKey(it.call.groupId, it.mint) }, now())
    }

    private suspend fun noticesFor(calls: List<LiveCall>): List<AlertNotice> {
        val reports = HashMap<Long, GroupReport?>()
        val out = ArrayList<AlertNotice>(calls.size)
        for (call in calls) {
            if (call.groupId !in reports) reports[call.groupId] = store.report(call.groupId)?.report
            out += notice(call, reports[call.groupId])
        }
        return out
    }

    private fun selectFresh(calls: List<LiveCall>, seen: MutableSet<String>): List<LiveCall> {
        val fresh = ArrayList<LiveCall>()
        for (call in calls) {
            if (call.mint.isBlank() || !seen.add(alertKey(call.groupId, call.mint))) continue
            fresh += call
        }
        return fresh
    }

    private fun notice(call: LiveCall, report: GroupReport?) = AlertNotice(
        mint = call.mint,
        title = alertTitle(call.groupTitle, call.symbol, call.mint),
        text = withMore(alertText(report, sample = call.rule != null), call.more),
        call = call,
    )
}
