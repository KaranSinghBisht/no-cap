package com.no_cap.data.store

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val StoreJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** Our grade for one mint at one post minute. Candle rows are never written. */
@Serializable
internal data class GradeFile(
    val state: String,
    val entryPrice: Double? = null,
    val entryAt: Long? = null,
    val horizons: Map<String, HorizonFile>,
    val peakValue: Double? = null,
    val peakAt: Long? = null,
    val fetchedAt: Long,
)

@Serializable
internal data class HorizonFile(
    val state: String,
    val paper: Double? = null,
    val value: Double? = null,
    val dead: Boolean = false,
)

/** One resolver result. [fetchedAt] is epoch milliseconds. */
@Serializable
internal data class TokenFile(
    val address: String,
    val kind: String,
    val mint: String? = null,
    val symbol: String? = null,
    val name: String? = null,
    val logoUrl: String? = null,
    val liquidityUsd: Double? = null,
    val createdAt: Long? = null,
    val fetchedAt: Long,
)

/** A host name and how many links used it. Never a URL or any message text. */
@Serializable
internal data class HostCountFile(val host: String, val count: Int)

/** The last group report shown on the Groups screen. [savedAt] is epoch milliseconds. */
@Serializable
internal data class ReportFile(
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
    val oldestMessageAt: Long? = null,
    val botFeed: Boolean = false,
    val ignoredBotPosts: Int = 0,
    val username: String? = null,
    val lastPostAt: Long? = null,
    val savedAt: Long,
)

@Serializable
internal data class SummaryFile(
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
internal data class CallFile(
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

/** Mints already posted as alerts. [at] is epoch milliseconds. */
@Serializable
internal data class NotifiedFile(val mints: List<NotifiedMintFile> = emptyList())

/** One group's alert watermark. [at] is epoch seconds: posts at or before it are not new. */
@Serializable
internal data class WatermarkEntry(val groupId: Long, val at: Long)

/** Alert watermarks for the groups the user picked. Times only: no message text. */
@Serializable
internal data class WatermarksFile(val groups: List<WatermarkEntry> = emptyList())

@Serializable
internal data class NotifiedMintFile(val mint: String, val at: Long)

/** Every receipt kept on the phone. One file so a disconnect can clear them in a single write. */
@Serializable
internal data class ReceiptIndexFile(val items: List<ReceiptFile> = emptyList())

/** One stamped result. [stampedAt] is epoch milliseconds. Picks use group id 0. */
@Serializable
internal data class ReceiptFile(
    val kind: String,
    val groupId: Long,
    val signature: String,
    val cluster: String,
    val explorerUrl: String,
    val memo: String,
    val stampedAt: Long,
    val calls: Int,
    val inUsd: Long,
    val outUsd: Long,
)
