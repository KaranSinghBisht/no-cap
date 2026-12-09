package com.no_cap.core.calls

import com.no_cap.core.extract.Extractor
import com.no_cap.core.extract.Post
import java.time.Duration
import java.time.Instant

/** What the server's resolver said an address is. */
enum class ResolvedKind { TOKEN, POOL, QUOTE, UNKNOWN }

/** [mint] is the token the address points at (for a pool, its non-quote token). */
data class Resolved(val kind: ResolvedKind, val mint: String?)

/** The first time a group posted a token in 30 days. */
data class Call(
    val groupId: Long,
    val messageId: Long,
    val mint: String,
    val postedAt: Instant,
    val edited: Boolean,
)

/**
 * Counts of posts that gave no call.
 * [unknown]: posts with an address that did not resolve to a token or pool (and no usable one).
 */
data class CallStats(val lists: Int, val warnings: Int, val tickerOnly: Int, val unknown: Int)

/** [totalBeforeCap] is the number of calls found; [capped] is true when only [MAX_CALLS] were kept. */
data class CallsResult(
    val calls: List<Call>,
    val stats: CallStats,
    val capped: Boolean,
    val totalBeforeCap: Int,
)

const val MAX_CALLS = 150
private const val MAX_MINTS_PER_POST = 3
private val REPEAT_WINDOW = Duration.ofDays(30)

/** Turns one group's posts into calls. */
object CallBuilder {
    fun build(posts: List<Post>, resolver: Map<String, Resolved>): CallsResult {
        val lastMention = HashMap<String, Instant>()
        val calls = ArrayList<Call>()
        var lists = 0; var warnings = 0; var tickerOnly = 0; var unknown = 0

        for (post in posts.sortedWith(compareBy({ it.postedAt }, { it.messageId }))) {
            val ex = Extractor.extract(post)
            if (ex.warning) { warnings++; continue }
            if (ex.tickerOnly) tickerOnly++
            val resolved = ex.candidates.map { resolver[it.address] }
            val mints = resolved.mapNotNull(::mintOf).distinct()
            if (mints.isEmpty()) {
                if (resolved.any { it == null || it.kind == ResolvedKind.UNKNOWN }) unknown++
                continue
            }
            if (mints.size > MAX_MINTS_PER_POST) { lists++; continue }
            for (mint in mints) {
                val last = lastMention[mint]
                if (last == null || Duration.between(last, post.postedAt) > REPEAT_WINDOW) {
                    calls += Call(post.groupId, post.messageId, mint, post.postedAt, post.editedAt != null)
                }
                lastMention[mint] = post.postedAt
            }
        }
        val stats = CallStats(lists, warnings, tickerOnly, unknown)
        return CallsResult(spread(calls), stats, calls.size > MAX_CALLS, calls.size)
    }

    private fun mintOf(r: Resolved?): String? =
        if (r != null && (r.kind == ResolvedKind.TOKEN || r.kind == ResolvedKind.POOL)) r.mint else null

    /** Keeps [MAX_CALLS] calls spread evenly over time, always including the first and last. */
    private fun spread(calls: List<Call>): List<Call> {
        if (calls.size <= MAX_CALLS) return calls
        val last = calls.size - 1
        return List(MAX_CALLS) { i -> calls[i * last / (MAX_CALLS - 1)] }
    }
}
