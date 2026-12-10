package com.no_cap.data.api

import com.no_cap.core.grade.CandleSet
import kotlinx.coroutines.flow.StateFlow

/** Server calls. Throws [ApiError]. */
interface NoCapApi {
    /** Everything the server knows about [addresses], keyed by address. Batches of 30. */
    suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken>

    suspend fun candles(mint: String, postMinute: Long): CandleSet

    /** Spot prices for [mints], keyed by mint. Batches of 30. */
    suspend fun prices(mints: List<String>): Map<String, MintPrice> = emptyMap()

    /** Early Birds (sample) calls from the last hour. */
    suspend fun sampleLive(): SampleLive

    /**
     * Telegram app id and hash from `GET /v1/telegram`.
     * Not compiled into the app. Fakes that never connect use the default.
     */
    suspend fun telegramConfig(): TelegramCredentials = throw ApiError.NotConfigured()
}

/** True while this client is waiting out a price-server rate limit. */
interface RateSignals {
    val rateWaiting: StateFlow<Boolean>
}
