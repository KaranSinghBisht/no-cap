package com.no_cap.ui.telegram

import com.no_cap.telegram.GroupInfo
import com.no_cap.ui.groups.GroupsUi

/** A ticked chat. [username] is set when it was added by public name, so it can be found again after a restart. */
data class SavedPick(val id: Long, val username: String?)

internal data class OwnPickPlan(
    val picks: List<SavedPick>,
    val chosen: List<GroupInfo>,
    val joinedIds: Set<Long>,
    val dropped: String?,
)

internal data class PickEdit(
    val picks: List<SavedPick>,
    val chosen: List<GroupInfo>,
    val joinedIds: Set<Long>,
    val atLimit: Boolean,
)

/** Ids, and `@name` on the ones added by public name. Junk is skipped. Stops at five. */
fun parsePicks(stored: String?): List<SavedPick> {
    if (stored.isNullOrBlank()) return emptyList()
    val picks = ArrayList<SavedPick>()
    for (token in stored.split(',')) {
        val trimmed = token.trim()
        val id = trimmed.substringBefore('@').toLongOrNull() ?: continue
        if (picks.any { it.id == id }) continue
        val name = trimmed.substringAfter('@', "").takeIf { '@' in trimmed && it.isNotEmpty() }
        picks += SavedPick(id, name)
        if (picks.size == MAX_PICKED_GROUPS) break
    }
    return picks
}

fun formatPicks(picks: List<SavedPick>): String =
    picks.distinctBy { it.id }.take(MAX_PICKED_GROUPS).joinToString(",") { pick ->
        val name = pick.username
        if (name.isNullOrBlank()) pick.id.toString() else "${pick.id}@$name"
    }

/** One line when a stored public name no longer resolves. Null when nothing was dropped. */
fun droppedLine(names: List<String>): String? {
    val unique = names.distinct()
    if (unique.isEmpty()) return null
    val shown = unique.joinToString(", ") { "@$it" }
    return if (unique.size == 1) "Dropped $shown: that name no longer resolves."
    else "Dropped $shown: those names no longer resolve."
}

/**
 * Resolves stored public names. A name that fails and is not in [listedIds] is dropped.
 * A chat the user has joined is kept even when the name fails, because its id is already known.
 */
suspend fun resolvePublicPicks(
    stored: List<SavedPick>,
    find: suspend (String) -> Result<GroupInfo>,
    listedIds: Set<Long> = emptySet(),
): PublicResolve {
    val kept = ArrayList<SavedPick>()
    val found = ArrayList<GroupInfo>()
    val dropped = ArrayList<String>()
    for (pick in stored) {
        val name = pick.username
        if (name == null) {
            kept += pick
            continue
        }
        accept(pick, name, find(name), listedIds, kept, found, dropped)
    }
    return PublicResolve(kept.distinctBy { it.id }.take(MAX_PICKED_GROUPS), found, dropped)
}

private fun accept(
    pick: SavedPick,
    name: String,
    result: Result<GroupInfo>,
    listedIds: Set<Long>,
    kept: MutableList<SavedPick>,
    found: MutableList<GroupInfo>,
    dropped: MutableList<String>,
) {
    val info = result.getOrNull()
    if (info == null) {
        if (pick.id in listedIds) kept += pick else dropped += name
        return
    }
    val named = if (info.username.isNullOrBlank()) info.copy(username = name) else info
    kept += SavedPick(named.id, name)
    found += named
}

data class PublicResolve(val picks: List<SavedPick>, val found: List<GroupInfo>, val dropped: List<String>)

/** Joined chats stay. Public names are resolved again. Chats the user left, and dead names, are removed. */
internal suspend fun planOwnPicks(
    listed: List<GroupInfo>,
    stored: List<SavedPick>,
    find: suspend (String) -> Result<GroupInfo>,
): OwnPickPlan {
    val listedIds = listed.map { it.id }.toSet()
    val listedById = listed.associateBy { it.id }
    val resolved = resolvePublicPicks(stored, find, listedIds)
    val kept = resolved.picks.mapNotNull { pick ->
        if (pick.username != null || pick.id in listedIds) pick else null
    }.distinctBy { it.id }.take(MAX_PICKED_GROUPS)
    val foundById = resolved.found.associateBy { it.id }
    val chosen = kept.mapNotNull { pick -> listedById[pick.id] ?: foundById[pick.id] }
    return OwnPickPlan(kept, chosen, listedIds, droppedLine(resolved.dropped))
}

/** Applies a public lookup. A query that changed while it was in flight is left alone. */
internal fun TelegramUi.withPublicResult(raw: String, result: Result<GroupInfo>): TelegramUi {
    if (publicQuery != raw) return copy(publicBusy = false)
    return copy(publicBusy = false, publicHit = result.getOrNull(), publicError = result.exceptionOrNull()?.message)
}

/** Adds [hit] to the five picks, remembering its username. Null when it is already picked. */
internal fun addPublicPick(ui: GroupsUi, hit: GroupInfo, stored: List<SavedPick>): PickEdit? {
    val name = hit.username ?: return null
    if (hit.id in ui.telegram.picked) return null
    val change = togglePick(ui.telegram.picked, hit.id)
    if (hit.id !in change.picked) return PickEdit(stored, emptyList(), emptySet(), atLimit = true)
    val names = stored.associate { it.id to it.username } + (hit.id to name)
    val picks = change.picked.map { SavedPick(it, names[it]) }
    val own = ui.rows.filter { it.yours }.map { it.group }
    val byId = (ui.telegram.catalog + own + hit).associateBy { it.id }
    val joined = ui.telegram.catalog.map { it.id }.toSet()
    return PickEdit(picks, change.picked.mapNotNull { byId[it] }, joined, atLimit = false)
}
