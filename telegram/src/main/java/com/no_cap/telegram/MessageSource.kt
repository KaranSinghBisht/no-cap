package com.no_cap.telegram

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import java.time.Instant

/**
 * Where posts come from: the user's own Telegram through TDLib, or the built-in sample groups.
 * Both run through the same pipeline, so sample mode exercises the real code.
 */
interface MessageSource {
    val state: StateFlow<SourceState>

    /** Groups and channels the account can read. Private chats are never listed. */
    suspend fun groups(): List<GroupInfo>

    /** Posts from newest to oldest, stopping at [since]. Resumes below [resumeFrom] when given. */
    fun history(groupId: Long, since: Instant, resumeFrom: Long?): Flow<RawPost>

    /**
     * Posts newer than [since], newest first, reading at most [maxMessages] messages.
     * TDLib stops there. A source that cannot stop early may return its whole window.
     */
    fun historySince(groupId: Long, since: Instant, maxMessages: Int): Flow<RawPost> =
        if (maxMessages < 1) emptyFlow() else history(groupId, since, null)

    /**
     * Counts from the last [history] read of [groupId]: newest message, messages of any kind, and why it stopped.
     * Null when this source does not record them. No message text.
     */
    fun historyScan(groupId: Long): HistoryScan? = null

    /** New posts in the given groups while the source is running. */
    fun live(groupIds: Set<Long>): Flow<RawPost>

    /** Logs out and wipes local session data. */
    suspend fun disconnect()
}

sealed interface SourceState {
    data object Starting : SourceState
    data object NeedsPhone : SourceState
    /** [how] says how Telegram sent the code ("sms, 5 digits", "a word", …), so the user knows what to type. */
    data class NeedsCode(val sentTo: String, val how: String = "") : SourceState
    data class NeedsPassword(val hint: String) : SourceState
    data object Ready : SourceState

    /** Telegram asks for a step we don't support (email login, sign-up, Premium, QR). Finish it in Telegram first. */
    data class FinishInTelegram(val step: String) : SourceState
    data object SignedOut : SourceState
    data class Failed(val reason: String) : SourceState
}

data class GroupInfo(
    val id: Long,
    val title: String,
    val isChannel: Boolean,
    val memberCount: Int?,
    /** When the chat's latest message was sent. Already on the chat record; no extra request. */
    val lastPostAt: Instant? = null,
    /** Public name, without @, when the chat has one. */
    val username: String? = null,
)

/** Why reading a chat's history stopped. */
enum class ReadStop {
    /** A message older than the window was reached. */
    AGE,
    /** The 3,000-message cap was reached. */
    CAP,
    /** Telegram had no older message. */
    END,
}

/**
 * What a history read saw. Counts and dates: never message text.
 * [oldestAt] is the oldest message counted, and only when [stop] is [ReadStop.CAP].
 */
data class HistoryScan(
    val newestAt: Instant?,
    val messagesSeen: Int,
    val stop: ReadStop,
    val oldestAt: Instant? = null,
)

/** One post, reduced to what the extractor needs. Never stored and never sent off the phone. */
data class RawPost(
    val groupId: Long,
    val messageId: Long,
    val postedAt: Instant,
    val editedAt: Instant?,
    val text: String,
    val links: List<String>,
    val codeSpans: List<String>,
    /** A bot sent this inside a group. The grader decides later whether those posts are calls. */
    val fromBot: Boolean = false,
)
