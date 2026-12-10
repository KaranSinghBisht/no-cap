package com.no_cap.ui.groups

import com.no_cap.telegram.GroupInfo

private val SAMPLE_ORDER = listOf("Early Birds", "Pump Chasers", "Volume Watch")

/** Sample mode keeps a fixed order. Early Birds, the pump.fun group, stays first. */
fun List<GroupRow>.sampleOrder(): List<GroupRow> = sortedBy { row ->
    val index = SAMPLE_ORDER.indexOfFirst { row.group.title.startsWith(it) }
    if (index < 0) SAMPLE_ORDER.size else index
}

/** Picked groups stay in pick order, above the sample groups. */
fun List<GroupRow>.ranked(): List<GroupRow> {
    val (own, samples) = partition { it.yours }
    return own + samples.sampleOrder()
}

const val YOUR_GROUP = "your group"
const val PUBLIC_UNJOINED = "public channel · not joined"

/** "your group", or "public channel · not joined" when the chat was added by name. */
fun membershipTag(yours: Boolean, joined: Boolean): String? = when {
    !yours -> null
    !joined -> PUBLIC_UNJOINED
    else -> YOUR_GROUP
}

/**
 * Keeps a group's grade while its title is refreshed from Telegram. Samples stay put.
 * [joinedIds] are chats in the user's list. Omitted, every chosen chat counts as joined.
 */
fun mergeOwnRows(rows: List<GroupRow>, chosen: List<GroupInfo>, joinedIds: Set<Long>? = null): List<GroupRow> {
    val joined = joinedIds ?: chosen.map { it.id }.toSet()
    val previous = rows.filter { it.yours }.associateBy { it.group.id }
    val own = chosen.map { group ->
        val old = previous[group.id]
        val member = group.id in joined
        if (old == null) GroupRow(group, null, RowStatus.Waiting, yours = true, joined = member)
        else old.copy(group = group, joined = member)
    }
    return own + rows.filter { !it.yours }
}
