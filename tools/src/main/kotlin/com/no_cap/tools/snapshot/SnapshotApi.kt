package com.no_cap.tools.snapshot

import com.no_cap.core.grade.CandleSet

/** Network access for snapshot generation (mirrors the app's [com.no_cap.data.api.NoCapApi]). */
interface SnapshotApi {
    suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken>
    suspend fun candles(mint: String, postMinute: Long): CandleSet
}

class SnapshotApiException(message: String, val retryable: Boolean = false) : Exception(message)