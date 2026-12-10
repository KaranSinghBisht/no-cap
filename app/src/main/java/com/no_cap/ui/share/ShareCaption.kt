package com.no_cap.ui.share

import com.no_cap.core.verdict.Verdict
import java.text.NumberFormat
import java.util.Locale

fun shareCaption(data: ShareCardData): String {
    val prefix = if (data.sample) "Sample: " else ""
    val perCall = perCallUsd(data.investedUsd, data.calls)
    val callsWord = if (data.calls == 1) "call" else "calls"
    val title = data.title.trim()
    val headline =
        "$title: \$$perCall on each of ${data.calls} $callsWord, ${data.horizonLabel.lowercase(Locale.US)}. " +
            "${moneyComma(data.investedUsd)} in, ${moneyComma(data.backUsd)} back. " +
            "Verdict: ${verdictLabel(data.verdict)}. Graded by No Cap with CoinGecko prices."
    val link = data.receipt?.explorerUrl?.trim().orEmpty()
    return if (link.isEmpty()) prefix + headline else prefix + headline + " " + link
}

private fun perCallUsd(investedUsd: Int, calls: Int): Int {
    if (calls <= 0) return investedUsd.coerceAtLeast(0)
    return (investedUsd.toDouble() / calls).toInt().coerceAtLeast(0)
}

private fun moneyComma(amount: Int): String {
    val fmt = NumberFormat.getIntegerInstance(Locale.US)
    return "$${fmt.format(amount)}"
}

private fun verdictLabel(verdict: Verdict): String = when (verdict) {
    Verdict.NO_CAP -> "NO CAP"
    Verdict.MID -> "MID"
    Verdict.CAP -> "CAP"
    Verdict.TOO_FEW -> "TOO FEW"
}

fun investLine(data: ShareCardData): String {
    val perCall = perCallUsd(data.investedUsd, data.calls)
    val callsWord = if (data.calls == 1) "call" else "calls"
    return "\$$perCall on each of ${data.calls} $callsWord, ${data.horizonLabel.lowercase(Locale.US)}"
}