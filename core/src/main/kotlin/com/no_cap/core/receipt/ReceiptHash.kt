package com.no_cap.core.receipt

import java.security.MessageDigest
import java.util.Locale

/** One graded call in a receipt hash. [value] is what $10 became at the report's horizon. */
data class ReceiptLine(val mint: String, val postMinute: Long, val value: Double)

/**
 * SHA-256, lowercase hex, of one line per graded call.
 * Each line is `mint|postMinute|value` with the value at two decimals.
 * Lines are sorted by post minute, then mint, and joined with `\n`.
 */
object ReceiptHash {
    fun of(lines: List<ReceiptLine>): String {
        val text = lines
            .sortedWith(compareBy({ it.postMinute }, { it.mint }))
            .joinToString("\n") { "${it.mint}|${it.postMinute}|${formatValue(it.value)}" }
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun formatValue(value: Double): String =
        if (!value.isFinite()) "0.00" else String.format(Locale.US, "%.2f", value)
}
