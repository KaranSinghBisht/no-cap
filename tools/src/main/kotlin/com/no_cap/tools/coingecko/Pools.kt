package com.no_cap.tools.coingecko

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.format.DateTimeParseException

private const val PREFIX = "solana_"
const val TOKEN_BATCH = 30

/** One pool from megafilter, with its base token. */
data class PoolHit(val pool: String, val mint: String, val name: String, val createdAt: Long, val dex: String?)

/** What the server's resolve returns for a token: symbol, today's liquidity and its top pool's creation time. */
data class TokenInfo(val mint: String, val symbol: String?, val name: String?, val liquidityUsd: Double?, val createdAt: Long?)

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
internal fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }
internal fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.content?.toDoubleOrNull()?.takeIf { it.isFinite() }

private fun parseTime(s: String?): Long? = try {
    s?.let { Instant.parse(it).epochSecond }
} catch (_: DateTimeParseException) {
    null
}

private fun unprefix(id: String?): String? = id?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)

private fun firstRefId(rel: JsonObject?, key: String): String? {
    val data = rel?.obj(key)?.get("data")
    val ref = (data as? JsonArray)?.firstOrNull() ?: data
    return (ref as? JsonObject)?.text("id")
}

object Pools {
    /** One megafilter page of Solana pools; [query] holds sort, filters and `page`. */
    fun megafilter(client: CoinGeckoClient, query: Map<String, String>): List<PoolHit> {
        val body = client.get("/onchain/pools/megafilter", mapOf("networks" to "solana") + query) ?: return emptyList()
        return (body["data"] as? JsonArray).orEmpty().mapNotNull { toHit(it as? JsonObject) }
    }

    private fun toHit(pool: JsonObject?): PoolHit? {
        val a = pool?.obj("attributes") ?: return null
        val rel = pool.obj("relationships")
        return PoolHit(
            pool = a.text("address") ?: return null,
            mint = unprefix(firstRefId(rel, "base_token")) ?: return null,
            name = a.text("name") ?: "",
            createdAt = parseTime(a.text("pool_created_at")) ?: return null,
            dex = firstRefId(rel, "dex"),
        )
    }

    /** Up to [TOKEN_BATCH] tokens in one call, read like the server's `fetchTokens`. Unknown tokens are missing. */
    fun tokens(client: CoinGeckoClient, mints: List<String>): Map<String, TokenInfo> {
        require(mints.size <= TOKEN_BATCH) { "At most $TOKEN_BATCH tokens per call" }
        if (mints.isEmpty()) return emptyMap()
        val body = client.get("/onchain/networks/solana/tokens/multi/${mints.joinToString(",")}", mapOf("include" to "top_pools"))
            ?: return emptyMap()
        val pools = (body["included"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.associateBy { it.text("id") }
        val out = mutableMapOf<String, TokenInfo>()
        for (token in (body["data"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }) {
            val a = token.obj("attributes") ?: continue
            val mint = a.text("address") ?: continue
            val topPool = pools[firstRefId(token.obj("relationships"), "top_pools")]
            out[mint] = TokenInfo(
                mint, a.text("symbol"), a.text("name"), a.number("total_reserve_in_usd"),
                parseTime(topPool?.obj("attributes")?.text("pool_created_at")),
            )
        }
        return out
    }
}
