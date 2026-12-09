package com.no_cap.core.extract

import java.time.Instant

/** One post, mirroring the telegram module's RawPost (`:core` does not depend on it). */
data class Post(
    val groupId: Long,
    val messageId: Long,
    val postedAt: Instant,
    val editedAt: Instant?,
    val text: String,
    val links: List<String>,
    val codeSpans: List<String>,
)

/** What kind of thing a link said the address is. */
enum class Hint { TOKEN, POOL, UNKNOWN }

/** An address found in a post. */
data class Candidate(val address: String, val hint: Hint)

/**
 * What the extractor found in one post.
 * [candidates] is empty for a [warning] post; [tickerOnly] means cashtags but no address.
 */
data class Extraction(
    val candidates: List<Candidate>,
    val warning: Boolean,
    val tickerOnly: Boolean,
)
