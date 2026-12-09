package com.no_cap.data.api

import com.no_cap.core.grade.CandleSet

/** Server calls. Throws [ApiError]. */
interface NoCapApi {
    /** Everything the server knows about [addresses], keyed by address. Batches of 30. */
    suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken>

    suspend fun candles(mint: String, postMinute: Long): CandleSet

    /** Early Birds (sample) calls from the last hour. */
    suspend fun sampleLive(): SampleLive
}
