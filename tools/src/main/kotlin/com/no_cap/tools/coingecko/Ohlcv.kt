package com.no_cap.tools.coingecko

import com.no_cap.core.grade.Candle
import com.no_cap.core.grade.CandleSet
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

enum class Frame { MINUTE, HOUR }

const val PAGE_LIMIT = 1_000
private const val WEEK_AND_2H = 7 * 86_400L + 2 * 3_600L

/** The candle windows of the server's `/v1/candles`, as pure functions so they can be tested. */
object CandleWindows {
    fun minuteBefore(postMinute: Long) = (postMinute + 126) * 60
    fun hourBefore(postMinute: Long) = postMinute * 60 + WEEK_AND_2H

    fun minute(raw: List<Candle>, postMinute: Long): List<Candle> =
        raw.filter { it.t >= (postMinute + 1) * 60 && it.t < (postMinute + 126) * 60 }

    /** What `ohlcv/hour?before_timestamp=hourBefore&limit=172` answers, cut from a longer ascending history. */
    fun hour(history: List<Candle>, postMinute: Long): List<Candle> =
        history.filter { it.t < hourBefore(postMinute) }.takeLast(172).filter { it.t >= postMinute * 60 - 3_600 }

    fun build(minute: List<Candle>, hour: List<Candle>, lastTradeAt: Long?, asOf: Long) =
        CandleSet(minute, hour, lastTradeAt, asOf)
}

object Ohlcv {
    private fun path(mint: String, frame: Frame) =
        "/onchain/networks/solana/tokens/$mint/ohlcv/${frame.name.lowercase()}"

    /** Candles starting before [before] (or the latest ones), ascending; empty intervals are left out by CoinGecko. */
    fun fetch(client: CoinGeckoClient, mint: String, frame: Frame, before: Long?, limit: Int): List<Candle> {
        val query = mutableMapOf("aggregate" to "1", "limit" to limit.toString(), "currency" to "usd")
        if (before != null) query["before_timestamp"] = before.toString()
        return parse(client.get(path(mint, frame), query))
    }

    /** Candles ascending, and the time from which they are known to be complete (earlier history was not read). */
    class History(val candles: List<Candle>, val coveredFrom: Long)

    /**
     * Walks back from [before] page by page until the history reaches [wantFrom], a page comes back short,
     * or [maxPages] pages are read.
     */
    fun history(client: CoinGeckoClient, mint: String, frame: Frame, before: Long, wantFrom: Long, maxPages: Int): History {
        val all = mutableListOf<Candle>()
        var end = before
        repeat(maxPages) {
            val page = fetch(client, mint, frame, end, PAGE_LIMIT)
            all += page
            if (page.size < PAGE_LIMIT || page.first().t <= wantFrom) return History(all.sortedBy { it.t }, wantFrom)
            end = page.first().t
        }
        val sorted = all.sortedBy { it.t }
        return History(sorted, sorted.first().t)
    }

    /** The three-call grade input the server builds for `/v1/candles/{mint}/{minute}`. */
    fun fetchCandleSet(client: CoinGeckoClient, mint: String, postMinute: Long, asOf: Long): CandleSet {
        val minute = fetch(client, mint, Frame.MINUTE, CandleWindows.minuteBefore(postMinute), 126)
        val hour = fetch(client, mint, Frame.HOUR, CandleWindows.hourBefore(postMinute), 172)
        return CandleWindows.build(
            CandleWindows.minute(minute, postMinute),
            hour.filter { it.t >= postMinute * 60 - 3_600 },
            lastTradeAt(client, mint),
            asOf,
        )
    }

    fun lastTradeAt(client: CoinGeckoClient, mint: String): Long? = fetch(client, mint, Frame.MINUTE, null, 1).lastOrNull()?.t

    fun parse(body: JsonObject?): List<Candle> {
        val data = body?.get("data") as? JsonObject
        val attributes = data?.get("attributes") as? JsonObject
        val list = attributes?.get("ohlcv_list") as? JsonArray ?: return emptyList()
        return list.mapNotNull { row -> toCandle(row as? JsonArray) }.sortedBy { it.t }
    }

    private fun toCandle(row: JsonArray?): Candle? {
        if (row == null || row.size < 6) return null
        val n = row.take(6).map { (it as? JsonPrimitive)?.content?.toDoubleOrNull() ?: return null }
        if (n.any { !it.isFinite() }) return null
        return Candle(n[0].toLong(), n[1], n[2], n[3], n[4], n[5])
    }
}
