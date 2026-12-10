package com.no_cap.telegram.tdlib

import kotlinx.coroutines.delay
import org.drinkless.tdlib.TdApi

/**
 * Makes TDLib learn a channel's newest messages before a read.
 *
 * TDLib answers "the newest messages" from memory. It hears about new messages in a channel or supergroup
 * only through updates, and a channel the user hasn't joined sends none. So a client that has been running
 * for a while keeps returning the same newest messages, and an alert check sees nothing new.
 *
 * Asking for the message ids just after the newest one TDLib knows fixes that. When one of them exists, TDLib
 * won't take it out of order and fetches the channel's difference instead (TDLib's MessagesManager.cpp:
 * "received not through update", then `schedule_get_channel_difference`). After that its history is current.
 *
 * This only reads: nothing is opened, joined or marked as read.
 */
internal class ChannelCatchUp(private val client: TdClient) {
    suspend fun run(chatId: Long) {
        try {
            catchUp(chatId)
        } catch (e: TdException) {
            // Not fatal. The read that follows still returns what TDLib already has.
            return
        }
    }

    private suspend fun catchUp(chatId: Long) {
        if (client.send(TdApi.GetChat(chatId)).type !is TdApi.ChatTypeSupergroup) return
        val before = newestKnown(chatId) ?: return
        if (!isServerId(before)) return
        val next = LongArray(PROBE_IDS) { before + (it + 1L) * SERVER_ID_STEP }
        FloodWait.retry { client.send(TdApi.GetMessages(chatId, next)) }
        waitForNewer(chatId, before)
    }

    /** The difference arrives a moment after the probe. Nothing tells us when there was nothing new, so the wait is short. */
    private suspend fun waitForNewer(chatId: Long, before: Long) {
        repeat(WAIT_STEPS) {
            delay(WAIT_STEP_MS)
            val now = newestKnown(chatId)
            if (now != null && now != before) return
        }
    }

    /** The newest message TDLib has in memory for this chat. A local question: it does not ask the server. */
    private suspend fun newestKnown(chatId: Long): Long? =
        client.send(TdApi.GetChatHistory(chatId, 0, 0, 1, true)).messages.firstOrNull()?.id

    private companion object {
        /** TDLib's id for a server message is the server's number shifted left by 20 bits. */
        const val SERVER_ID_STEP = 1L shl 20
        const val PROBE_IDS = 20
        const val WAIT_STEPS = 10
        const val WAIT_STEP_MS = 250L

        fun isServerId(id: Long): Boolean = id > 0 && id % SERVER_ID_STEP == 0L
    }
}
