package com.no_cap.ui.telegram

import com.no_cap.grading.ReadFacts
import com.no_cap.telegram.ReadStop
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MONTH_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US).withZone(ZoneOffset.UTC)

/**
 * The sentence for what a read found: how many messages came back, the newest date, and why it stopped.
 * Counts and dates only.
 */
fun readFactsLine(read: ReadFacts, now: Instant): String = appendBot(readFactsBody(read, now), read)

/** The date a capped read reached, such as "Dec 6". Null when the read was not stopped by the cap. */
fun coveredSince(read: ReadFacts): String? {
    if (read.stop != ReadStop.CAP) return null
    val at = read.oldestAt ?: return null
    return MONTH_DAY.format(at)
}

/** Empty-state sentence. A capped read never claims the record covers 90 days. */
fun noCallsFoundLine(read: ReadFacts): String {
    val since = coveredSince(read)
    return when {
        since != null -> "No calls found since $since."
        read.stop == ReadStop.CAP -> "No calls found in the posts that were read."
        else -> "No calls found in the last 90 days."
    }
}

/** Bot-feed sentence, or the count of bot posts left out. Null when neither applies. */
fun botNote(read: ReadFacts): String? = when {
    read.botFeed -> "Calls here are posted by a bot, so its posts are graded."
    read.ignoredBotPosts == 1 -> "Ignored 1 post by bots (buy bots and trackers)."
    read.ignoredBotPosts > 1 -> "Ignored ${groupedCount(read.ignoredBotPosts)} posts by bots (buy bots and trackers)."
    else -> null
}

internal fun readFactsBody(read: ReadFacts, now: Instant): String = when {
    read.stop == ReadStop.CAP -> cappedLine(read)
    read.posts == 0 && (read.newestAt == null || over90(read.newestAt, now)) -> deadLine(read)
    read.posts == 0 -> noneWerePosts(read)
    else -> activeLine(read)
}

internal fun appendBot(base: String, read: ReadFacts): String {
    val note = botNote(read) ?: return base
    return "$base $note"
}

internal fun groupedCount(n: Int): String = if (n < 1000) n.toString() else String.format(Locale.US, "%,d", n)

private fun cappedLine(read: ReadFacts): String {
    val back = coveredSince(read)?.let { " (back to $it)" }.orEmpty()
    val base = "Read the newest ${posts(read.messagesSeen)}$back."
    if (read.posts > 0) return base
    return "$base Telegram returned ${messages(read.messagesSeen)}, and none of them is a post we can grade."
}

private fun deadLine(read: ReadFacts): String {
    if (read.messagesSeen <= 0) return "Telegram returned no messages, so there is nothing to grade."
    val newest = read.newestAt ?: return "Telegram returned ${messages(read.messagesSeen)}, so there is nothing to grade."
    val whenText = MONTH_DAY.format(newest)
    return "Telegram returned ${messages(read.messagesSeen)}. The newest is from $whenText, over 90 days ago, so there is nothing to grade."
}

private fun noneWerePosts(read: ReadFacts): String {
    val base = "Telegram returned ${messages(read.messagesSeen)} from the last 90 days, and none of them is a post we can grade."
    return appendStop(base, read.stop)
}

private fun activeLine(read: ReadFacts): String {
    val since = read.newestAt?.let { " since ${MONTH_DAY.format(it)}" }.orEmpty()
    val base = "Read ${posts(read.posts)} from the last 90 days (the channel has posted ${times(read.messagesSeen)}$since)."
    return appendStop(base, read.stop)
}

private fun appendStop(base: String, stop: ReadStop?): String {
    val extra = if (stop == ReadStop.AGE) "Reading stopped at 90 days back." else null
    return if (extra == null) base else "$base $extra"
}

private fun over90(at: Instant, now: Instant): Boolean = Duration.between(at, now) > Duration.ofDays(90)

private fun posts(n: Int) = if (n == 1) "1 post" else "${groupedCount(n)} posts"

private fun messages(n: Int) = if (n == 1) "1 message" else "${groupedCount(n)} messages"

private fun times(n: Int) = if (n == 1) "1 time" else "${groupedCount(n)} times"
