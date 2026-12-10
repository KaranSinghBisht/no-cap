package com.no_cap.telegram.tdlib

import com.no_cap.telegram.RawPost
import org.drinkless.tdlib.TdApi
import java.time.Instant

/** Turns a TDLib message into a [RawPost]: its text, the links in it and its buttons, and its code spans. */
internal object PostMapper {

    fun toRawPost(message: TdApi.Message, fromBot: Boolean = false): RawPost? {
        val text = formattedText(message.content) ?: return null
        val links = mutableListOf<String>()
        val codeSpans = mutableListOf<String>()
        for (entity in text.entities) {
            val piece = text.text.slice(entity) ?: continue
            when (val type = entity.type) {
                is TdApi.TextEntityTypeUrl -> links += piece
                is TdApi.TextEntityTypeTextUrl -> links += type.url
                is TdApi.TextEntityTypeCode, is TdApi.TextEntityTypePre, is TdApi.TextEntityTypePreCode -> codeSpans += piece
                else -> Unit
            }
        }
        links += buttonUrls(message.replyMarkup)
        return RawPost(
            groupId = message.chatId,
            messageId = message.id,
            postedAt = Instant.ofEpochSecond(message.date.toLong()),
            editedAt = message.editDate.takeIf { it > 0 }?.let { Instant.ofEpochSecond(it.toLong()) },
            text = text.text,
            links = links,
            codeSpans = codeSpans,
            fromBot = fromBot,
        )
    }

    /** Text posts and the captions of photos, videos, GIFs and files. Calls are often a chart with a caption. */
    private fun formattedText(content: TdApi.MessageContent): TdApi.FormattedText? = when (content) {
        is TdApi.MessageText -> content.text
        is TdApi.MessagePhoto -> content.caption
        is TdApi.MessageVideo -> content.caption
        is TdApi.MessageAnimation -> content.caption
        is TdApi.MessageDocument -> content.caption
        else -> null
    }

    private fun buttonUrls(markup: TdApi.ReplyMarkup?): List<String> {
        val keyboard = markup as? TdApi.ReplyMarkupInlineKeyboard ?: return emptyList()
        return keyboard.rows.flatMap { row -> row.mapNotNull { (it.type as? TdApi.InlineKeyboardButtonTypeUrl)?.url } }
    }

    /** TDLib offsets count UTF-16 code units, the same unit as Kotlin strings. */
    private fun String.slice(entity: TdApi.TextEntity): String? {
        val end = entity.offset + entity.length
        return if (entity.offset < 0 || end > length) null else substring(entity.offset, end)
    }
}
