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
fun readFactsLine(read: ReadFacts, now: Instant): String = when {
    read.posts == 0 && (read.newestAt == null || over90(read.newestAt, now)) -> deadLine(read)
    read.posts == 0 -> noneWerePosts(read)
    else -> activeLine(read)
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
    val extra = when (stop) {
        ReadStop.CAP -> "Reading stopped at the 3,000-post cap."
        ReadStop.AGE -> "Reading stopped at 90 days back."
        else -> null
    }
    return if (extra == null) base else "$base $extra"
}

private fun over90(at: Instant, now: Instant): Boolean = Duration.between(at, now) > Duration.ofDays(90)

private fun count(n: Int): String = if (n < 1000) n.toString() else String.format(Locale.US, "%,d", n)

private fun posts(n: Int) = if (n == 1) "1 post" else "${count(n)} posts"

private fun messages(n: Int) = if (n == 1) "1 message" else "${count(n)} messages"

private fun times(n: Int) = if (n == 1) "1 time" else "${count(n)} times"
