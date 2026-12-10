package com.no_cap.tools.snapshot

import com.no_cap.core.calls.Resolved
import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.CandleSet
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class ResolveResponse(val items: List<ResolveItemDto>, val asOf: Long = 0)

@Serializable
data class ResolveItemDto(
    val address: String,
    val kind: String,
    val mint: String? = null,
    val symbol: String? = null,
    val name: String? = null,
    val logoUrl: String? = null,
    val liquidityUsd: Double? = null,
    val createdAt: Long? = null,
)

@Serializable
data class CandlesResponse(
    val minute: List<List<Double>> = emptyList(),
    val hour: List<List<Double>> = emptyList(),
    val lastTradeAt: Long? = null,
    val asOf: Long,
)

data class ResolvedToken(
    val address: String,
    val resolved: Resolved,
    val symbol: String?,
    val name: String?,
    val logoUrl: String?,
    val liquidityUsd: Double?,
    val createdAt: Instant?,
)

fun ResolveItemDto.toToken(): ResolvedToken {
    val kind = when (kind) {
        "token" -> ResolvedKind.TOKEN
        "pool" -> ResolvedKind.POOL
        "quote" -> ResolvedKind.QUOTE
        else -> ResolvedKind.UNKNOWN
    }
    return ResolvedToken(
        address,
        Resolved(kind, mint),
        symbol,
        name,
        logoUrl,
        liquidityUsd,
        createdAt?.let(Instant::ofEpochSecond),
    )
}

fun CandlesResponse.toCandles(): CandleSet = CandleSet(minute.map(::row), hour.map(::row), lastTradeAt, asOf)

private fun row(values: List<Double>): Candle {
    require(values.size >= 6) { "bad candle row" }
    return Candle(values[0].toLong(), values[1], values[2], values[3], values[4], values[5])
}