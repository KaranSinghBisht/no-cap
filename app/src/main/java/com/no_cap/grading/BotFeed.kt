package com.no_cap.grading

import com.no_cap.core.extract.Extractor
import com.no_cap.core.extract.Post
import com.no_cap.telegram.RawPost

/**
 * A bot is the caller when its posts with an address are at least 10 and at least four times
 * the posts by people or by the channel itself that also have an address.
 */
internal fun isBotFeed(humanWithAddress: Int, botWithAddress: Int): Boolean =
    botWithAddress >= BOT_FEED_MIN && botWithAddress >= BOT_FEED_RATIO * humanWithAddress

internal data class GradedPosts(
    val posts: List<Post>,
    val botFeed: Boolean,
    val ignoredBotPosts: Int,
)

/** Keeps bot posts only when [isBotFeed] says this group is a bot feed. */
internal fun postsToGrade(raws: List<RawPost>): GradedPosts {
    val human = raws.count { !it.fromBot && hasAddress(it) }
    val bots = raws.count { it.fromBot && hasAddress(it) }
    val feed = isBotFeed(human, bots)
    val kept = if (feed) raws else raws.filter { !it.fromBot }
    val ignored = if (feed) 0 else raws.count { it.fromBot }
    return GradedPosts(kept.map(::toPost), feed, ignored)
}

private fun hasAddress(raw: RawPost): Boolean = Extractor.extract(toPost(raw)).candidates.isNotEmpty()

private fun toPost(raw: RawPost) = Post(
    raw.groupId, raw.messageId, raw.postedAt, raw.editedAt, raw.text, raw.links, raw.codeSpans,
)

private const val BOT_FEED_MIN = 10
private const val BOT_FEED_RATIO = 4
