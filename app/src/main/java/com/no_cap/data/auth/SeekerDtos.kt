package com.no_cap.data.auth

import com.no_cap.data.api.ApiError
import kotlinx.serialization.Serializable

@Serializable
internal data class SeekerResponse(
    val address: String,
    val seekerGenesis: Boolean,
    val skr: Double,
    val asOf: String,
)

internal fun SeekerResponse.toStatus(): SeekerStatus {
    if (address.isBlank() || asOf.isBlank()) throw ApiError.BadResponse()
    return SeekerStatus(address, seekerGenesis, wholeSkr(skr), asOf)
}

private fun wholeSkr(skr: Double): Long = when {
    !skr.isFinite() || skr <= 0.0 -> 0L
    skr >= Long.MAX_VALUE.toDouble() -> Long.MAX_VALUE
    else -> skr.toLong()
}
