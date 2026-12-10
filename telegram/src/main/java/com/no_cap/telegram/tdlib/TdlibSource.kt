package com.no_cap.telegram.tdlib

import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.MessageSource
import com.no_cap.telegram.RawPost
import com.no_cap.telegram.SourceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import java.time.Instant

/**
 * The user's own Telegram, read-only, through TDLib. Login steps are driven by [submitPhone], [submitCode]
 * and [submitPassword]; [state] says which one Telegram wants next.
 * Never sends, reads-receipts, opens or joins anything on the user's behalf.
 */
class TdlibSource(private val config: TdlibConfig) : MessageSource {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<SourceState>(SourceState.Starting)
    override val state: StateFlow<SourceState> = _state.asStateFlow()
    private val newMessages = MutableSharedFlow<TdApi.Message>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val client = TdClient(::onUpdate) { error -> _state.value = SourceState.Failed(error.message ?: "Telegram error") }
    private val filter = PostFilter(client)

    suspend fun submitPhone(phone: String): Result<Unit> =
        attempt { client.send(TdApi.SetAuthenticationPhoneNumber(phone, null)) }

    suspend fun submitCode(code: String): Result<Unit> =
        attempt { client.send(TdApi.CheckAuthenticationCode(code)) }

    suspend fun submitPassword(password: String): Result<Unit> =
        attempt { client.send(TdApi.CheckAuthenticationPassword(password)) }

    /**
     * Test servers only: names a brand-new throwaway test account so it can finish signing up. No Cap never creates
     * accounts on Telegram's real servers; there, a new number is sent back to Telegram's own app.
     */
    suspend fun registerTestAccount(firstName: String): Result<Unit> {
        if (!config.useTestDc) return Result.failure(IllegalStateException("Only on Telegram's test servers"))
        return attempt { client.send(TdApi.RegisterUser(firstName, "", true)) }
    }

    /** One round trip to Telegram's servers that works before login (it asks which country the IP is in). */
    suspend fun ping(): Result<Unit> = attempt { client.send(TdApi.GetCountryCode()) }

    /** The signed-in account's first name. The phone number on that record is not read. */
    suspend fun firstName(): Result<String> = try {
        Result.success(client.send(TdApi.GetMe()).firstName ?: "")
    } catch (e: TdException) {
        Result.failure(e)
    }

    override suspend fun groups(): List<GroupInfo> {
        val ids = LinkedHashSet<Long>()
        for (list in listOf(TdApi.ChatListMain(), TdApi.ChatListArchive())) {
            loadAll(list)
            ids += client.send(TdApi.GetChats(list, MAX_CHATS)).chatIds.toList()
        }
        return ids.mapNotNull { id -> toGroupInfo(client.send(TdApi.GetChat(id))) }
    }

    override fun history(groupId: Long, since: Instant, resumeFrom: Long?): Flow<RawPost> = flow {
        var fromId = resumeFrom ?: 0L
        var seen = 0
        while (seen < MAX_HISTORY_POSTS) {
            val page = FloodWait.retry { client.send(TdApi.GetChatHistory(groupId, fromId, 0, PAGE_SIZE, false)) }
            val messages = page.messages.filter { it.id != fromId }
            if (messages.isEmpty()) return@flow
            for (message in messages) {
                if (message.date.toLong() < since.epochSecond) return@flow
                seen++
                if (filter.keep(message)) PostMapper.toRawPost(message)?.let { emit(it) }
            }
            fromId = messages.last().id
            delay(PAGE_PAUSE_MS)
        }
    }

    override fun live(groupIds: Set<Long>): Flow<RawPost> = newMessages
        .filter { it.chatId in groupIds && filter.keep(it) }
        .mapNotNull { PostMapper.toRawPost(it) }

    override suspend fun disconnect() {
        attempt { client.send(TdApi.LogOut()) }
        config.databaseDir.deleteRecursively()
        scope.cancel()
    }

    private fun onUpdate(update: TdApi.Object) {
        when (update) {
            is TdApi.UpdateAuthorizationState -> onAuthorization(update.authorizationState)
            is TdApi.UpdateNewMessage -> newMessages.tryEmit(update.message)
            else -> Unit
        }
    }

    private fun onAuthorization(step: TdApi.AuthorizationState) {
        if (step is TdApi.AuthorizationStateWaitTdlibParameters) {
            scope.launch { attempt { client.send(parameters()) }.onFailure { _state.value = SourceState.Failed(it.message ?: "Setup failed") } }
        }
        AuthSteps.toState(step)?.let { _state.value = it }
    }

    private fun parameters() = TdApi.SetTdlibParameters().apply {
        useTestDc = config.useTestDc
        databaseDirectory = config.databaseDir.absolutePath
        filesDirectory = ""
        databaseEncryptionKey = config.databaseKey
        useFileDatabase = false
        useChatInfoDatabase = false
        useMessageDatabase = false
        useSecretChats = false
        apiId = config.apiId
        apiHash = config.apiHash
        systemLanguageCode = config.languageCode
        deviceModel = config.deviceModel
        systemVersion = config.systemVersion
        applicationVersion = config.appVersion
    }

    /** Loads a chat list fully. TDLib answers 404 once every chat is loaded. */
    private suspend fun loadAll(list: TdApi.ChatList) {
        while (true) {
            try {
                client.send(TdApi.LoadChats(list, PAGE_SIZE))
            } catch (e: TdException) {
                if (e.code == 404) return
                throw e
            }
        }
    }

    private suspend fun toGroupInfo(chat: TdApi.Chat): GroupInfo? = when (val type = chat.type) {
        is TdApi.ChatTypeSupergroup -> GroupInfo(
            chat.id, chat.title, type.isChannel, client.send(TdApi.GetSupergroup(type.supergroupId)).memberCount,
        )
        is TdApi.ChatTypeBasicGroup -> GroupInfo(
            chat.id, chat.title, false, client.send(TdApi.GetBasicGroup(type.basicGroupId)).memberCount,
        )
        else -> null
    }

    private suspend fun attempt(block: suspend () -> Unit): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: TdException) {
        Result.failure(e)
    }

    private companion object {
        const val PAGE_SIZE = 100
        const val MAX_CHATS = 1000
        const val MAX_HISTORY_POSTS = 3000
        const val PAGE_PAUSE_MS = 300L
    }
}
