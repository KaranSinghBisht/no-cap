package com.no_cap.telegram.tdlib

import kotlinx.coroutines.delay
import org.drinkless.tdlib.TdApi
import java.util.concurrent.ConcurrentHashMap

/** Whether a message is kept, and whether a bot sent it. */
internal sealed interface PostDecision {
    data object Drop : PostDecision
    data class Keep(val fromBot: Boolean) : PostDecision
}

/**
 * Drops your own posts and the automatic copies a linked channel drops into its discussion group.
 * A bot's post in a group is kept and marked. The grader decides, per group, whether that bot is the caller.
 */
internal class PostFilter(private val client: TdClient) {
    private val bots = ConcurrentHashMap<Long, Boolean>()

    suspend fun classify(message: TdApi.Message): PostDecision {
        if (message.isOutgoing) return PostDecision.Drop
        if (linkedChannelCopy(message)) return PostDecision.Drop
        val sender = message.senderId
        val fromBot = sender is TdApi.MessageSenderUser && !message.isChannelPost && isBot(sender.userId)
        return PostDecision.Keep(fromBot)
    }

    private fun linkedChannelCopy(message: TdApi.Message): Boolean {
        val sender = message.senderId as? TdApi.MessageSenderChat ?: return false
        return sender.chatId != message.chatId && message.forwardInfo != null
    }

    private suspend fun isBot(userId: Long): Boolean {
        bots[userId]?.let { return it }
        val bot = try {
            client.send(TdApi.GetUser(userId)).type is TdApi.UserTypeBot
        } catch (e: TdException) {
            false // Unknown sender (deleted or hidden account): keep the post rather than drop a real call.
        }
        bots[userId] = bot
        return bot
    }
}

/** Waits as long as Telegram asks when it answers "Too Many Requests: retry after N", then tries again. */
internal object FloodWait {
    private val RETRY_AFTER = Regex("retry after (\\d+)", RegexOption.IGNORE_CASE)
    private const val MAX_RETRIES = 3

    suspend fun <T> retry(block: suspend () -> T): T {
        repeat(MAX_RETRIES) {
            try {
                return block()
            } catch (e: TdException) {
                val seconds = RETRY_AFTER.find(e.message)?.groupValues?.get(1)?.toLongOrNull()
                if (e.code != 429 || seconds == null) throw e
                delay(seconds * 1000)
            }
        }
        return block()
    }
}
