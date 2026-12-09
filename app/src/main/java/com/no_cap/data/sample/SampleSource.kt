package com.no_cap.data.sample

import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.MessageSource
import com.no_cap.telegram.RawPost
import com.no_cap.telegram.SourceState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant

@Serializable
data class SampleFile(
    val version: Int = 1,
    val generatedAt: Long = 0,
    val note: String = "",
    val groups: List<SampleGroup> = emptyList(),
)

@Serializable
data class SampleGroup(val id: Long, val title: String, val rule: String = "", val posts: List<SamplePost> = emptyList())

@Serializable
data class SamplePost(
    val messageId: Long,
    val postedAt: Long,
    val text: String = "",
    val links: List<String> = emptyList(),
    val codeSpans: List<String> = emptyList(),
)

/** The built-in sample groups, behind the same interface as Telegram. */
class SampleSource(private val file: SampleFile) : MessageSource {
    override val state: StateFlow<SourceState> = MutableStateFlow(SourceState.Ready)

    /** The file's note about how the posts were chosen. */
    val note: String get() = file.note

    /** The stated rule of a group, or null for an unknown id. */
    fun ruleOf(groupId: Long): String? = file.groups.firstOrNull { it.id == groupId }?.rule?.ifBlank { null }

    override suspend fun groups(): List<GroupInfo> =
        file.groups.map { GroupInfo(it.id, it.title, isChannel = false, memberCount = null) }

    override fun history(groupId: Long, since: Instant, resumeFrom: Long?): Flow<RawPost> {
        val group = file.groups.firstOrNull { it.id == groupId } ?: return emptyFlow()
        return group.posts
            .filter { it.postedAt >= since.epochSecond && (resumeFrom == null || it.messageId < resumeFrom) }
            .sortedWith(compareByDescending<SamplePost> { it.postedAt }.thenByDescending { it.messageId })
            .map { RawPost(groupId, it.messageId, Instant.ofEpochSecond(it.postedAt), null, it.text, it.links, it.codeSpans) }
            .asFlow()
    }

    override fun live(groupIds: Set<Long>): Flow<RawPost> = emptyFlow()

    override suspend fun disconnect() = Unit

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): SampleSource = SampleSource(json.decodeFromString<SampleFile>(text))
    }
}
