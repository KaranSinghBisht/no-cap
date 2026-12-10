package com.no_cap.core.extract

/** A URL found in text. [candidate] is set only for a known exchange shape. [ignored] links are not coins. */
internal data class LinkHit(
    val range: IntRange,
    val url: String,
    val candidate: Candidate?,
    val ignored: Boolean,
    val host: String,
)

/** Recognises exchange links, and the explorer links that are not coins. */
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
        Rule("solscan.io", listOf("tx"), null),
        Rule("solscan.io", listOf("account"), null),
        Rule("explorer.solana.com", listOf("tx"), null),
        Rule("explorer.solana.com", listOf("address"), null),
        Rule("solana.fm", listOf("tx"), null),
    )

    private val urlRegex = Regex(
        """(?<![\w.@-])(?:https?://)?(?:www\.)?(?:[a-z0-9-]+\.)+[a-z]{2,}(?::\d+)?(?:[/?#][^\s<>"'`]*)?""",
        RegexOption.IGNORE_CASE,
    )
    private val hostName = Regex("""(?:[a-z0-9-]+\.)+[a-z]{2,}""")
    private const val TRAILING = ".,;:!?)]}>\"'"

    /** Every URL in [text], in order. */
    fun findIn(text: String): List<LinkHit> = urlRegex.findAll(text).mapNotNull { match ->
        val raw = match.value.trimEnd { it in TRAILING }
        if (raw.isEmpty()) null else toHit(match.range.first, raw)
    }.toList()

    /** One link entity or button URL, or null when it has no host. */
    fun inspect(url: String): LinkHit? {
        val raw = url.trim().trimEnd { it in TRAILING }
        if (raw.isEmpty()) return null
        return toHit(0, raw)
    }

    /** Host name only, lowercased, without `www`. Null when [url] has no host. */
    fun hostOf(url: String): String? {
        val host = hostPart(url).lowercase()
        if (host.isEmpty() || !hostName.matches(host)) return null
        return host
    }

    /** Hosts of the links in [post]. A URL that is both in the text and in [Post.links] counts once. */
    fun hostsOf(post: Post): List<String> {
        val seen = HashSet<String>()
        val hosts = ArrayList<String>()
        fun take(raw: String) {
            val key = raw.trim().trimEnd { it in TRAILING }.trimEnd('/').lowercase()
            if (key.isEmpty() || !seen.add(key)) return
            hostOf(raw)?.let { hosts += it }
        }
        post.links.forEach(::take)
        findIn(post.text).forEach { take(it.url) }
        post.codeSpans.forEach { span -> findIn(span).forEach { take(it.url) } }
        return hosts
    }

    private fun toHit(start: Int, raw: String): LinkHit? {
        val host = hostOf(raw) ?: return null
        val parsed = parse(raw, host)
        return LinkHit(start until start + raw.length, raw, parsed.candidate, parsed.ignored, host)
    }

    private fun parse(url: String, host: String): Parsed {
        val segs = pathSegments(url)
        val rule = rules.firstOrNull { it.host == host && matchesPrefix(it, segs) } ?: return Parsed(null, false)
        if (rule.hint == null) return Parsed(null, true)
        val address = segs.getOrNull(rule.prefix.size)
        val candidate = if (address != null && Base58.isSolanaAddress(address)) Candidate(address, rule.hint) else null
        return Parsed(candidate, false)
    }

    private fun pathSegments(url: String): List<String> {
        val rest = withoutScheme(url)
        val hostEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        if (hostEnd < 0 || rest[hostEnd] != '/') return emptyList()
        return rest.substring(hostEnd).substringBefore('?').substringBefore('#')
            .split('/').filter { it.isNotEmpty() }
    }

    private fun hostPart(url: String): String {
        val rest = withoutScheme(url)
        return rest.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
    }

    /** Scheme and `www` removed. The path keeps its case: a Solana address is case-sensitive. */
    private fun withoutScheme(url: String): String {
        var rest = url.trim().trimEnd { it in TRAILING }
        if (rest.startsWith("https://", ignoreCase = true)) rest = rest.substring(8)
        else if (rest.startsWith("http://", ignoreCase = true)) rest = rest.substring(7)
        if (rest.startsWith("www.", ignoreCase = true)) rest = rest.substring(4)
        return rest
    }

    private fun matchesPrefix(rule: Rule, segs: List<String>): Boolean =
        segs.size >= rule.prefix.size &&
            rule.prefix.indices.all { rule.prefix[it] == "*" || rule.prefix[it].equals(segs[it], ignoreCase = true) }

    private data class Parsed(val candidate: Candidate?, val ignored: Boolean)
}
