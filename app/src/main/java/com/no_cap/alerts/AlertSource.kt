package com.no_cap.alerts

import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.SampleLiveCall
import com.no_cap.data.api.SampleLiveGroup

/**
 * One new call an alert source can notify on. [calledAt] is Unix seconds.
 * [volumeUsd] and [rule] are set for the sample feed. A Telegram call leaves them null.
 * [more] is how many newer calls in that group did not get their own notification.
 */
data class LiveCall(
    val mint: String,
    val symbol: String?,
    val name: String?,
    val pool: String,
    val calledAt: Long,
    val volumeUsd: Double?,
    val groupId: Long,
    val groupTitle: String,
    val rule: String?,
    val more: Int = 0,
)

/** A group or public channel the user picked, with the name a notification should use. */
data class AlertPick(val id: Long, val title: String)

/** Where new calls come from: the sample feed, or the groups the user picked. */
interface AlertSource {
    suspend fun newCalls(): List<LiveCall>
}

/** One alert per coin per group. The notified store keeps this string, not the mint alone. */
internal fun alertKey(groupId: Long, mint: String): String = "$groupId:$mint"

/** Notification and pending-intent id. The same mint in two groups must not replace each other. */
internal fun alertRequestCode(groupId: Long, mint: String): Int {
    var hash = groupId.hashCode()
    hash = 31 * hash + mint.hashCode()
    return hash
}

/** Early Birds (sample), from `GET /v1/sample/live`. A partial answer still yields the calls it has. */
class SampleAlertSource(private val api: NoCapApi) : AlertSource {
    override suspend fun newCalls(): List<LiveCall> {
        val live = api.sampleLive()
        return live.calls.map { it.toLive(live.group) }
    }
}

private fun SampleLiveCall.toLive(group: SampleLiveGroup) = LiveCall(
    mint = mint,
    symbol = symbol,
    name = name,
    pool = pool,
    calledAt = calledAt,
    volumeUsd = volumeUsd,
    groupId = group.id,
    groupTitle = group.title,
    rule = group.rule,
)
