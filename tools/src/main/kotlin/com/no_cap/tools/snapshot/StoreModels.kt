package com.no_cap.tools.snapshot

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Matches [com.no_cap.data.store.StoreJson] and report JSON on disk. */
val SnapshotStoreJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Serializable
data class HorizonFile(
    val state: String,
    val paper: Double? = null,
    val value: Double? = null,
    val dead: Boolean = false,
)

@Serializable
data class HostCountFile(val host: String, val count: Int)

@Serializable
data class SummaryFile(
    val n: Int,
    val invested: Double,
    val back: Double,
    val median: Double,
    val best: Double,
    val worst: Double,
    val upCount: Int,
    val doubledCount: Int,
    val horizon: String,
)

@Serializable
data class CallFile(
    val mint: String,
    val symbol: String? = null,
    val name: String? = null,
    val logoUrl: String? = null,
    val postedAt: Long,
    val state: String,
    val entryPrice: Double? = null,
    val h1: HorizonFile,
    val d1: HorizonFile,
    val d7: HorizonFile,
    val peakValue: Double? = null,
    val failed: Boolean = false,
)

/** Same shape as the app's [com.no_cap.data.store.ReportFile]. */
@Serializable
data class ReportFile(
    val groupId: Long,
    val title: String,
    val isChannel: Boolean,
    val memberCount: Int? = null,
    val rule: String? = null,
    val verdict: String,
    val summary: SummaryFile,
    val headline: String,
    val braggingCheck: String,
    val lists: Int,
    val warnings: Int,
    val tickerOnly: Int,
    val unknown: Int,
    val capped: Boolean,
    val totalBeforeCap: Int,
    val calls: List<CallFile>,
    val postsRead: Int = 0,
    val postsWithAddress: Int = 0,
    val distinctAddresses: Int = 0,
    val resolvedCoins: Int = 0,
    val unknownOrQuote: Int = 0,
    val hosts: List<HostCountFile> = emptyList(),
    val newestMessageAt: Long? = null,
    val messagesSeen: Int = 0,
    val readStop: String? = null,
    val username: String? = null,
    val lastPostAt: Long? = null,
    val savedAt: Long,
)

@Serializable
data class SnapshotFile(
    val version: Int = 1,
    val generatedAt: Long,
    val reports: List<ReportFile>,
)