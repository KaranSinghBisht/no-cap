package com.no_cap.alerts

import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.SampleLiveCall
import com.no_cap.data.api.SampleLiveGroup

/** One new call an alert source can notify on. [calledAt] is Unix seconds. */
data class LiveCall(
    val mint: String,
    val symbol: String?,
    val name: String?,
    val pool: String,
    val calledAt: Long,
    val volumeUsd: Double,
    val groupId: Long,
    val groupTitle: String,
    val rule: String,
)

/** Where new calls come from. Telegram groups will use this same interface later. */
interface AlertSource {
    suspend fun newCalls(): List<LiveCall>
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
