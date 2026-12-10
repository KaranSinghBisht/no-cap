package com.no_cap.alerts

import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.extract.Extractor
import com.no_cap.core.extract.Post
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.api.ResolvedToken
import com.no_cap.grading.GroupReport
import com.no_cap.grading.resolveInBatches
import com.no_cap.telegram.MessageSource
import com.no_cap.telegram.RawPost
import kotlinx.coroutines.flow.toList
import java.time.Duration
import java.time.Instant

internal const val ALERT_READ_LIMIT = 200
private const val ALERTS_PER_GROUP = 3
private const val MAX_COINS_PER_POST = 3
private val RECENT_CALLS = Duration.ofDays(30)

/** Reads one group's new posts and turns coin calls into [LiveCall]s. Does not move the watermark. */
internal class OwnCallFinder(
    private val messages: MessageSource,
    private val api: NoCapApi,
    private val now: () -> Instant,
) {
    suspend fun find(
        pick: AlertPick,
        watermark: Long,
        report: GroupReport?,
        notified: Set<String>,
    ): Found {
        val read = postsAfter(pick.id, watermark)
        val posts = read.filter { keep(it, report) }
        val addresses = posts.flatMap { candidates(it) }.distinct()
        val tokens = resolve(addresses)
        val calls = cap(pick, collect(pick, posts, tokens, knownMints(report), notified))
        return Found(calls, read.maxOfOrNull { it.postedAt.epochSecond })
    }

    /** The new calls, and the time of the newest post that was read (null when none was). */
    data class Found(val calls: List<LiveCall>, val newestAt: Long?)

    private suspend fun postsAfter(groupId: Long, watermark: Long): List<RawPost> {
        val since = Instant.ofEpochSecond(watermark + 1)
        return messages.historySince(groupId, since, ALERT_READ_LIMIT)
            .toList()
            .filter { it.postedAt.epochSecond > watermark }
            .sortedWith(compareByDescending<RawPost> { it.postedAt }.thenByDescending { it.messageId })
    }

    private suspend fun resolve(addresses: List<String>): Map<String, ResolvedToken> {
        if (addresses.isEmpty()) return emptyMap()
        return resolveInBatches(addresses, api::resolve) { _, _ -> }
    }

    private fun collect(
        pick: AlertPick,
        posts: List<RawPost>,
        tokens: Map<String, ResolvedToken>,
        known: Set<String>,
        notified: Set<String>,
    ): List<Hit> {
        val found = ArrayList<Hit>()
        val seen = HashSet<String>()
        for (post in posts) {
            val coins = coinsIn(post, tokens) ?: continue
            for (coin in coins) add(pick, coin, post, seen, known, notified, found)
        }
        return found
    }

    private fun add(
        pick: AlertPick,
        coin: ResolvedToken,
        post: RawPost,
        seen: MutableSet<String>,
        known: Set<String>,
        notified: Set<String>,
        found: MutableList<Hit>,
    ) {
        val mint = coin.resolved.mint ?: return
        if (!seen.add(mint)) return
        if (mint in known || alertKey(pick.id, mint) in notified) return
        found += Hit(mint, coin.symbol, coin.name, post.postedAt.epochSecond)
    }

    private fun cap(pick: AlertPick, hits: List<Hit>): List<LiveCall> {
        val shown = hits.take(ALERTS_PER_GROUP)
        val extra = hits.size - shown.size
        return shown.mapIndexed { index, hit ->
            val more = if (index == shown.lastIndex && extra > 0) extra else 0
            hit.toLive(pick, more)
        }
    }

    private fun keep(post: RawPost, report: GroupReport?): Boolean {
        if (!post.fromBot) return true
        return report?.read?.botFeed == true
    }

    private fun knownMints(report: GroupReport?): Set<String> {
        if (report == null) return emptySet()
        val cutoff = now().minus(RECENT_CALLS)
        return report.calls.filter { !it.postedAt.isBefore(cutoff) }.map { it.mint }.toSet()
    }

    private fun candidates(post: RawPost): List<String> =
        Extractor.extract(asPost(post)).candidates.map { it.address }

    /** Null when the post names more than three coins: that is a list, not a call. */
    private fun coinsIn(post: RawPost, tokens: Map<String, ResolvedToken>): List<ResolvedToken>? {
        val coins = Extractor.extract(asPost(post)).candidates.mapNotNull { tokens[it.address] }.filter(::isCoin)
        val distinct = coins.distinctBy { it.resolved.mint }
        if (distinct.size > MAX_COINS_PER_POST) return null
        return distinct
    }

    private fun isCoin(token: ResolvedToken): Boolean {
        val kind = token.resolved.kind
        val mint = token.resolved.mint
        val coin = kind == ResolvedKind.TOKEN || kind == ResolvedKind.POOL
        return coin && !mint.isNullOrBlank()
    }

    private fun asPost(raw: RawPost) = Post(
        raw.groupId, raw.messageId, raw.postedAt, raw.editedAt, raw.text, raw.links, raw.codeSpans,
    )

    private data class Hit(val mint: String, val symbol: String?, val name: String?, val at: Long) {
        fun toLive(pick: AlertPick, more: Int) = LiveCall(
            mint = mint,
            symbol = symbol,
            name = name,
            pool = "",
            calledAt = at,
            volumeUsd = null,
            groupId = pick.id,
            groupTitle = pick.title,
            rule = null,
            more = more,
        )
    }
}
