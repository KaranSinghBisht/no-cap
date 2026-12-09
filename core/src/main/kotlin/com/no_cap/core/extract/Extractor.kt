package com.no_cap.core.extract

/** Finds coin addresses in one post. Pure; reads nothing but the post. */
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
        fun add(c: Candidate) { found.putIfAbsent(c.address, c) }

        post.links.forEach { Links.parse(it)?.let(::add) }
        val urls = Links.findIn(post.text)
        val inText = urls.mapNotNull { u -> u.candidate?.let { u.range.first to it } } +
            bareIn(post.text, urls.map { it.range }).map { it.first to Candidate(it.second, Hint.UNKNOWN) }
        inText.sortedBy { it.first }.forEach { add(it.second) }
        post.codeSpans.forEach { span ->
            val spanUrls = Links.findIn(span)
            spanUrls.forEach { u -> u.candidate?.let(::add) }
            bareIn(span, spanUrls.map { it.range }).forEach { add(Candidate(it.second, Hint.UNKNOWN)) }
        }

        val candidates = found.values.toList()
        val tickerOnly = candidates.isEmpty() && cashtag.containsMatchIn(post.text)
        return Extraction(candidates, warning = false, tickerOnly = tickerOnly)
    }

    /** Valid addresses in [text] that sit outside every range in [masked], with their position. */
    private fun bareIn(text: String, masked: List<IntRange>): List<Pair<Int, String>> =
        bare.findAll(text)
            .filter { m -> masked.none { m.range.first in it } }
            .filter { Base58.isSolanaAddress(it.value) }
            .map { it.range.first to it.value }
            .toList()
}
