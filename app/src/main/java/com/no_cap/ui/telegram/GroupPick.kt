package com.no_cap.ui.telegram

import com.no_cap.telegram.GroupInfo
import java.util.Locale

const val MAX_PICKED_GROUPS = 5

const val PICK_LIMIT = "Five groups is the most."

data class PickChange(val picked: List<Long>, val atLimit: Boolean)

/** Title contains [query], any case. A blank query keeps the list as it arrived. */
fun filterByTitle(groups: List<GroupInfo>, query: String): List<GroupInfo> {
    val needle = query.trim()
    if (needle.isEmpty()) return groups
    return groups.filter { it.title.contains(needle, ignoreCase = true) }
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

/** Ids only. Junk and extras past the limit are dropped. */
fun parsePickedIds(stored: String?): List<Long> {
    if (stored.isNullOrBlank()) return emptyList()
    return stored.split(',').mapNotNull { it.trim().toLongOrNull() }.distinct().take(MAX_PICKED_GROUPS)
}

fun formatPickedIds(ids: List<Long>): String =
    ids.distinct().take(MAX_PICKED_GROUPS).joinToString(",")
