package com.no_cap.core.extract

/** A known URL found in text or in a link entity. [candidate] is null for ignored links. */
internal data class FoundUrl(val range: IntRange, val candidate: Candidate?)

/** Recognises exchange and explorer links. */
internal object Links {
    private class Rule(val host: String, val prefix: List<String>, val hint: Hint?)

    private val rules = listOf(
        Rule("pump.fun", listOf("coin"), Hint.TOKEN),
        Rule("birdeye.so", listOf("token"), Hint.TOKEN),
        Rule("gmgn.ai", listOf("sol", "token"), Hint.TOKEN),
        Rule("solscan.io", listOf("token"), Hint.TOKEN),
        Rule("jup.ag", listOf("tokens"), Hint.TOKEN),
        Rule("dexscreener.com", listOf("solana"), Hint.POOL),
        Rule("geckoterminal.com", listOf("solana", "pools"), Hint.POOL),
        Rule("axiom.trade", listOf("meme"), Hint.POOL),
        Rule("photon-sol.tinyastro.io", listOf("*", "lp"), Hint.POOL),
        // Ignored: nothing inside these is a coin.
        Rule("solscan.io", listOf("tx"), null),
        Rule("solscan.io", listOf("account"), null),
        Rule("x.com", emptyList(), null),
        Rule("twitter.com", emptyList(), null),
        Rule("t.me", emptyList(), null),
    )

    private val hosts = rules.map { it.host }.distinct().joinToString("|") { Regex.escape(it) }
    private val urlRegex = Regex(
        "(?<![\\w.@-])(?:https?://)?(?:www\\.)?(?:$hosts)(?![\\w.-])(?:[/?#][^\\s<>\"'`]*)?",
        RegexOption.IGNORE_CASE,
    )
    private val trailing = ".,;:!?)]}>\"'"

    /** Every known URL in [text], in order. */
    fun findIn(text: String): List<FoundUrl> = urlRegex.findAll(text).map { m ->
        val raw = m.value.trimEnd { it in trailing }
        FoundUrl(m.range.first until m.range.first + raw.length, parse(raw))
    }.toList()

    /** The candidate in a single link, or null when ignored or unrecognised. */
    fun parse(url: String): Candidate? {
        val m = urlRegex.matchEntire(url.trim().trimEnd { it in trailing }) ?: return null
        val noScheme = m.value.replace(Regex("^https?://", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^www\\.", RegexOption.IGNORE_CASE), "")
        val hostEnd = noScheme.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) noScheme.length else it }
        val host = noScheme.substring(0, hostEnd).lowercase()
        val segs = noScheme.substring(hostEnd).substringBefore('?').substringBefore('#')
            .split('/').filter { it.isNotEmpty() }
        val rule = rules.firstOrNull { it.host == host && matchesPrefix(it, segs) } ?: return null
        val hint = rule.hint ?: return null
        val address = segs.getOrNull(rule.prefix.size) ?: return null
        return if (Base58.isSolanaAddress(address)) Candidate(address, hint) else null
    }

    private fun matchesPrefix(rule: Rule, segs: List<String>): Boolean =
        segs.size >= rule.prefix.size &&
            rule.prefix.indices.all { rule.prefix[it] == "*" || rule.prefix[it].equals(segs[it], ignoreCase = true) }
}
