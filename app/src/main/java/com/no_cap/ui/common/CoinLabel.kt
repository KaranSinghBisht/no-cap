package com.no_cap.ui.common

/** A symbol or name worth showing. Blank and "N/A" count as missing. */
fun shownCoinName(value: String?): String? {
    val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (text.equals("N/A", ignoreCase = true)) return null
    return text
}

/** "Abcd…wxyz" when the mint is longer than eight characters. */
fun shortMint(mint: String): String {
    if (mint.length <= 8) return mint
    return mint.take(4) + "…" + mint.takeLast(4)
}

/** Symbol, then name, then the short mint. Never "N/A". */
fun coinTitle(symbol: String?, name: String?, mint: String): String =
    shownCoinName(symbol) ?: shownCoinName(name) ?: shortMint(mint)

/** The name under a symbol, when it says something the title does not. */
fun coinSubtitle(symbol: String?, name: String?): String? {
    val full = shownCoinName(name) ?: return null
    val ticker = shownCoinName(symbol) ?: return null
    return full.takeIf { it != ticker }
}
