package com.no_cap.data.api

import kotlinx.serialization.Serializable

@Serializable
data class TelegramConfigDto(val apiId: Int = 0, val apiHash: String = "")

/** TDLib's app id and hash for this session. Kept in memory, never written to our store. */
data class TelegramCredentials(val apiId: Int, val apiHash: String)

fun TelegramConfigDto.toDomain(): TelegramCredentials {
    if (apiId <= 0 || apiHash.isBlank()) throw ApiError.BadResponse()
    return TelegramCredentials(apiId, apiHash)
}
