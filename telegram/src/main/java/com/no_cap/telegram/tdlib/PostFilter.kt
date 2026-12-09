package com.no_cap.telegram.tdlib

import kotlinx.coroutines.delay
import org.drinkless.tdlib.TdApi
import java.util.concurrent.ConcurrentHashMap

/**
 * Posts that are never calls: your own, messages from bots inside groups (buy bots, call trackers), and the
 * automatic copies a linked channel drops into its discussion group.
 */
internal class PostFilter(private val client: TdClient) {
    private val bots = ConcurrentHashMap<Long, Boolean>()

    suspend fun keep(message: TdApi.Message): Boolean {
        if (message.isOutgoing) return false
        val sender = message.senderId
        if (sender is TdApi.MessageSenderChat && sender.chatId != message.chatId && message.forwardInfo != null) return false
        if (sender is TdApi.MessageSenderUser && !message.isChannelPost && isBot(sender.userId)) return false
        return true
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
