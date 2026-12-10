package com.no_cap.telegram.tdlib

import com.no_cap.telegram.CHANNEL_LOOKUP_FAILED
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.HistoryScan
import com.no_cap.telegram.MessageSource
import com.no_cap.telegram.NO_SUCH_CHANNEL
import com.no_cap.telegram.NOT_A_CHANNEL
import com.no_cap.telegram.RawPost
import com.no_cap.telegram.SourceState
import com.no_cap.telegram.cleanPublicUsername
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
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
import java.util.concurrent.ConcurrentHashMap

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
    private val reader = HistoryReader(client, filter)
    private val catchUp = ChannelCatchUp(client)
    private val scans = ConcurrentHashMap<Long, HistoryScan>()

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
        return ids.mapNotNull { id -> client.toGroupInfo(client.send(TdApi.GetChat(id))) }
    }

    /**
     * Looks up a public channel or supergroup by name. Does not join it.
     * Users, bots, and unknown names come back as a plain error.
     */
    suspend fun findPublic(raw: String): Result<GroupInfo> {
        val name = cleanPublicUsername(raw).getOrElse { return Result.failure(it) }
        return try {
            val chat = client.send(TdApi.SearchPublicChat(name))
            if (chat.type !is TdApi.ChatTypeSupergroup) return Result.failure(IllegalArgumentException(NOT_A_CHANNEL))
            val info = client.toGroupInfo(chat) ?: return Result.failure(IllegalArgumentException(NOT_A_CHANNEL))
            Result.success(info.copy(username = info.username ?: name))
        } catch (e: TdException) {
            Result.failure(IllegalArgumentException(lookupError(e)))
        }
    }

    override fun history(groupId: Long, since: Instant, resumeFrom: Long?): Flow<RawPost> = flow {
        if (resumeFrom == null) catchUp.run(groupId)
        scans[groupId] = reader.read(groupId, since, resumeFrom) { emit(it) }
    }

    /** Alert reads stay out of [scans], so a short check does not replace the grade's history facts. */
    override fun historySince(groupId: Long, since: Instant, maxMessages: Int): Flow<RawPost> = flow {
        catchUp.run(groupId)
        reader.read(groupId, since, null, maxMessages) { emit(it) }
    }

    override fun historyScan(groupId: Long): HistoryScan? = scans[groupId]

    override fun live(groupIds: Set<Long>): Flow<RawPost> = newMessages
        .filter { it.chatId in groupIds }
        .mapNotNull { message ->
            when (val decision = filter.classify(message)) {
                PostDecision.Drop -> null
                is PostDecision.Keep -> PostMapper.toRawPost(message, decision.fromBot)
            }
        }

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

    private fun lookupError(error: TdException): String = when (error.code) {
        400, 404 -> NO_SUCH_CHANNEL
        else -> CHANNEL_LOOKUP_FAILED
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
    }
}
