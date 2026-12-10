package com.no_cap.ui.telegram

import com.no_cap.telegram.GroupInfo
import java.time.Duration
import java.time.Instant
import java.util.Locale

const val MAX_PICKED_GROUPS = 5

const val PICK_LIMIT = "Five groups is the most."

const val NOTHING_IN_WINDOW = "nothing to grade in the last 90 days"

private const val WINDOW_DAYS = 90L

data class PickChange(val picked: List<Long>, val atLimit: Boolean)

/** Title contains [query], any case. A blank query keeps the list as it arrived. */
fun filterByTitle(groups: List<GroupInfo>, query: String): List<GroupInfo> {
    val needle = query.trim()
    if (needle.isEmpty()) return groups
    return groups.filter { it.title.contains(needle, ignoreCase = true) }
}

/**
 * Joined chats, plus picked chats that are not in that list (a public channel you have not joined).
 * Filtered by title, then [pickerOrder].
 */
fun pickerRows(
    catalog: List<GroupInfo>,
    also: List<GroupInfo>,
    query: String,
    picked: Collection<Long>,
): List<GroupInfo> {
    val known = catalog.map { it.id }.toSet()
    return pickerOrder(filterByTitle(catalog + also.filter { it.id !in known }, query), picked)
}

/** Ticked chats first, then the most recently active. A chat with no message sorts last. */
fun pickerOrder(groups: List<GroupInfo>, picked: Collection<Long>): List<GroupInfo> {
    val ticked = picked.toSet()
    return groups.sortedWith(
        compareByDescending<GroupInfo> { it.id in ticked }
            .thenByDescending { it.lastPostAt?.epochSecond ?: Long.MIN_VALUE },
    )
}

/** True when [at] is missing or strictly older than 90 days. A post at exactly 90 days still counts. */
fun nothingInWindow(at: Instant?, now: Instant): Boolean {
    if (at == null) return true
    return Duration.between(at, now) > Duration.ofDays(WINDOW_DAYS)
}

/**
 * "last post just now", "last post 2 h ago", "last post 3 days ago", or "over 90 days ago".
 * Under an hour is just now. Exactly 90 days is still "90 days ago".
 */
fun lastPostLabel(at: Instant?, now: Instant): String {
    if (at == null) return "over 90 days ago"
    val age = Duration.between(at, now)
    if (age.isNegative || age < Duration.ofHours(1)) return "last post just now"
    if (age < Duration.ofDays(1)) return "last post ${age.toHours()} h ago"
    if (age > Duration.ofDays(WINDOW_DAYS)) return "over 90 days ago"
    val days = age.toDays()
    val unit = if (days == 1L) "day" else "days"
    return "last post $days $unit ago"
}

/** Ticks up to [MAX_PICKED_GROUPS]. Ticking a picked group removes it. Order is the order they were picked. */
fun togglePick(picked: List<Long>, id: Long): PickChange {
    if (id in picked) return PickChange(picked.filter { it != id }, atLimit = false)
    if (picked.size >= MAX_PICKED_GROUPS) return PickChange(picked, atLimit = true)
    return PickChange(picked + id, atLimit = false)
}

fun memberCountLabel(count: Int?): String = when (count) {
    null -> "members unknown"
    1 -> "1 member"
    else -> String.format(Locale.US, "%,d members", count)
}

/** Picks that are still in [groups], in the order they were picked. */
fun stillPicked(picked: List<Long>, groups: List<GroupInfo>): List<Long> {
    val ids = groups.map { it.id }.toSet()
    return picked.filter { it in ids }
}

fun groupMeta(group: GroupInfo): String {
    val count = memberCountLabel(group.memberCount)
    return if (group.isChannel) "$count · channel" else count
}

/** Ids only. A stored `@name` is ignored here. Junk and extras past the limit are dropped. */
fun parsePickedIds(stored: String?): List<Long> = parsePicks(stored).map { it.id }

fun formatPickedIds(ids: List<Long>): String =
    ids.distinct().take(MAX_PICKED_GROUPS).joinToString(",")
