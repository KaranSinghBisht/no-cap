package com.no_cap.ui.receipt

import com.no_cap.data.receipt.ReceiptCallError
import com.no_cap.ui.wallet.WalletFault
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Which request had already finished when a stamp failed. */
enum class ReceiptStage { PREPARE, SUBMIT, CONFIRM }

/** The sentences the stamp screen shows. */
internal object ReceiptCopy {
    const val CONNECT = "CONNECT WALLET TO STAMP IT"
    const val STAMP = "STAMP IT ON SOLANA"
    const val FINE_PRINT =
        "Free: your wallet signs, we pay the network fee. It is public and permanent: this name and these numbers, signed by your wallet."
    const val PREPARING = "Preparing…"
    const val WAITING = "Waiting for your wallet…"
    const val SENDING = "Sending…"
    const val CONFIRMING = "Confirming…"
    const val OFFLINE = "Can't reach the server"
    const val LIMIT = "Five receipts a day per wallet. Try again tomorrow."
    const val PAUSED = "Receipts are paused right now."
    const val NOTHING_SENT = "Couldn't stamp it. Nothing was sent."
    const val MAYBE_SENT = "It may have been sent. Check again in a minute."
    const val REJECTED = "The network rejected it. Nothing was stamped."
    const val SIGN_IN_AGAIN = "Sign in again."
    const val STILL_CONFIRMING = "sent, still confirming"
    const val NO_BROWSER = "No browser installed."
    const val ON_SOLANA = "ON SOLANA"
    const val DECLINED = "Declined in the wallet."

    fun workingLine(step: ReceiptStep): String = when (step) {
        ReceiptStep.Preparing -> PREPARING
        ReceiptStep.WaitingForWallet -> WAITING
        ReceiptStep.Sending -> SENDING
        ReceiptStep.Confirming -> CONFIRMING
        else -> ""
    }

    fun message(error: Throwable, stage: ReceiptStage): String {
        coded(error)?.let { return it }
        if (error is ReceiptCallError.Offline && stage != ReceiptStage.CONFIRM) return OFFLINE
        if (error is WalletFault.Declined) return DECLINED
        return if (stage == ReceiptStage.PREPARE) NOTHING_SENT else MAYBE_SENT
    }

    fun shortSignature(signature: String): String {
        val clean = signature.trim()
        return if (clean.length > 9) clean.take(4) + "…" + clean.takeLast(4) else clean
    }

    fun stampedLine(at: Instant, inUsd: Long, outUsd: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val day = DateTimeFormatter.ofPattern("MMM d", Locale.US).format(at.atZone(zone))
        return "stamped $day: ${groupedUsd(inUsd)} → ${groupedUsd(outUsd)}"
    }

    fun groupedUsd(amount: Long): String = String.format(Locale.US, "$%,d", amount)

    private fun coded(error: Throwable): String? {
        val code = when (error) {
            is ReceiptCallError.Unauthorized -> "unauthorized"
            is ReceiptCallError.Coded -> error.code
            else -> return null
        }
        return when (code) {
            "unauthorized" -> SIGN_IN_AGAIN
            "receipt_limit" -> LIMIT
            "receipts_paused", "not_configured" -> PAUSED
            "bad_receipt" -> NOTHING_SENT
            else -> null
        }
    }
}
