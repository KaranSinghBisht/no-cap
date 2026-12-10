package com.no_cap.data.auth

/** `GET /v1/wallet/seeker`. [skr] is whole tokens. Throws [com.no_cap.data.api.ApiError]. */
interface SeekerApi {
    suspend fun seeker(token: String): SeekerStatus
}

data class SeekerStatus(
    val address: String,
    val seekerGenesis: Boolean,
    val skr: Long,
    val asOf: String,
)
