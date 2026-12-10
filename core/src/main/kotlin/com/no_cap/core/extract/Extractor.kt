package com.no_cap.core.extract

/**
 * Finds coin addresses in one post. Pure; reads nothing but the post.
 * A known exchange link keeps its hint. Every other run of 32–44 base58 characters
 * that decodes to 32 bytes is [Hint.UNKNOWN], including inside a bot link.
 * Transaction and account links are skipped.
 */
object Extractor {
    private const val B58 = Base58.ALPHABET
    private val bare = Regex("(?<![$B58])[$B58]{32,44}(?![$B58])")
    private val cashtag = Regex("(?<![\\w$])\\$[A-Za-z][A-Za-z0-9]{1,9}(?![A-Za-z0-9])")
    private val warning = Regex(
        "\\b(?:rug|rugged|scam|avoid|honeypot|don['\u2019]?t\\s+buy|do\\s+not\\s+buy|stay\\s+away)\\b",
        RegexOption.IGNORE_CASE,
    )

    fun extract(post: Post): Extraction {
        if (warning.containsMatchIn(post.text)) return Extraction(emptyList(), warning = true, tickerOnly = false)
        val found = LinkedHashMap<String, Candidate>()
        fun add(c: Candidate) {
            val prev = found[c.address]
            if (prev == null || (prev.hint == Hint.UNKNOWN && c.hint != Hint.UNKNOWN)) found[c.address] = c
        }
        post.links.forEach { takeLink(it, ::add) }
        takeText(post.text, ::add)
        post.codeSpans.forEach { takeText(it, ::add) }
        val candidates = found.values.toList()
        val tickerOnly = candidates.isEmpty() && cashtag.containsMatchIn(post.text)
        return Extraction(candidates, warning = false, tickerOnly = tickerOnly)
    }

    /** Host names only, in first-seen order. No URL and no message text. */
    fun linkHosts(post: Post): List<String> = Links.hostsOf(post)

    private fun takeLink(url: String, add: (Candidate) -> Unit) {
        val hit = Links.inspect(url)
        if (hit?.ignored == true) return
        hit?.candidate?.let(add)
        addressesAt(url).forEach { add(Candidate(it.second, Hint.UNKNOWN)) }
    }

    private fun takeText(text: String, add: (Candidate) -> Unit) {
        val hits = Links.findIn(text)
        val hidden = hits.filter { it.ignored }.map { it.range }
        val found = ArrayList<Pair<Int, Candidate>>()
        hits.forEach { hit -> hit.candidate?.let { found += hit.range.first to it } }
        addressesAt(text).forEach { (at, address) ->
            if (hidden.none { at in it }) found += at to Candidate(address, Hint.UNKNOWN)
        }
        found.sortBy { it.first }
        found.forEach { add(it.second) }
    }

    private fun addressesAt(text: String): List<Pair<Int, String>> =
        bare.findAll(text)
            .filter { Base58.isSolanaAddress(it.value) }
            .map { it.range.first to it.value }
            .toList()
}
