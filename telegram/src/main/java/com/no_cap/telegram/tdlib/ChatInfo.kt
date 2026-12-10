package com.no_cap.telegram.tdlib

import com.no_cap.telegram.GroupInfo
import org.drinkless.tdlib.TdApi
import java.time.Instant

/** A group or channel, or null for a private chat, a bot, or a secret chat. */
internal suspend fun TdClient.toGroupInfo(chat: TdApi.Chat): GroupInfo? = when (val type = chat.type) {
    is TdApi.ChatTypeSupergroup -> supergroupInfo(chat, type)
    is TdApi.ChatTypeBasicGroup -> basicInfo(chat, type)
    else -> null
}

private suspend fun TdClient.supergroupInfo(chat: TdApi.Chat, type: TdApi.ChatTypeSupergroup): GroupInfo {
    val supergroup = send(TdApi.GetSupergroup(type.supergroupId))
    return GroupInfo(
        id = chat.id,
        title = chat.title,
        isChannel = type.isChannel,
        memberCount = supergroup.memberCount,
        lastPostAt = lastPostAt(chat),
        username = primaryUsername(supergroup.usernames),
    )
}

private suspend fun TdClient.basicInfo(chat: TdApi.Chat, type: TdApi.ChatTypeBasicGroup): GroupInfo {
    val members = send(TdApi.GetBasicGroup(type.basicGroupId)).memberCount
    return GroupInfo(chat.id, chat.title, isChannel = false, memberCount = members, lastPostAt = lastPostAt(chat))
}

private fun lastPostAt(chat: TdApi.Chat): Instant? =
    chat.lastMessage?.let { Instant.ofEpochSecond(it.date.toLong()) }

/** The name Telegram shows first, without @. */
internal fun primaryUsername(names: TdApi.Usernames?): String? {
    val active = names?.activeUsernames?.firstOrNull { it.isNotBlank() }
    if (!active.isNullOrBlank()) return active
    return names?.editableUsername?.takeIf { it.isNotBlank() }
}
