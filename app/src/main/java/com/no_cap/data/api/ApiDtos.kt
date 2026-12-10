package com.no_cap.data.api

import com.no_cap.core.calls.Resolved
import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.CandleSet
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class ResolveResponse(val items: List<ResolveItemDto>, val asOf: Long = 0)

@Serializable
data class PricesResponse(val items: List<PriceItemDto>, val asOf: Long = 0)

@Serializable
data class PriceItemDto(val mint: String, val priceUsd: Double? = null, val liquidityUsd: Double? = null)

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

/** What the server knows about a coin; [resolved] is what the call builder needs. */
/** Spot price from the server; [priceUsd] null when CoinGecko has none. */
data class MintPrice(val mint: String, val priceUsd: Double?, val liquidityUsd: Double?)

fun PriceItemDto.toDomain() = MintPrice(mint, priceUsd, liquidityUsd)

data class ResolvedToken(
    val address: String,
    val resolved: Resolved,
    val symbol: String?,
    val name: String?,
    val logoUrl: String?,
    val liquidityUsd: Double?,
    val createdAt: Instant?,
)

fun ResolveItemDto.toDomain(): ResolvedToken {
    val kind = when (kind) {
        "token" -> ResolvedKind.TOKEN
        "pool" -> ResolvedKind.POOL
        "quote" -> ResolvedKind.QUOTE
        else -> ResolvedKind.UNKNOWN
    }
    return ResolvedToken(address, Resolved(kind, mint), symbol, name, logoUrl, liquidityUsd, createdAt?.let(Instant::ofEpochSecond))
}

/** Rows are `[t, open, high, low, close, volumeUsd]`; a row of any other shape is a bad response. */
fun CandlesResponse.toDomain(): CandleSet = CandleSet(minute.map(::candle), hour.map(::candle), lastTradeAt, asOf)

private fun candle(row: List<Double>): Candle {
    if (row.size < 6) throw ApiError.BadResponse()
    return Candle(row[0].toLong(), row[1], row[2], row[3], row[4], row[5])
}
