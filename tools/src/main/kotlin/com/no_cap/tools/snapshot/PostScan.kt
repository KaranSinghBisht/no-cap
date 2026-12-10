package com.no_cap.tools.snapshot

import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.extract.Extractor
import com.no_cap.core.extract.Post

private const val TOP_HOSTS = 5

internal data class HostCount(val host: String, val count: Int)

internal data class ReadFacts(
    val posts: Int,
    val postsWithAddress: Int,
    val distinctAddresses: Int,
    val resolvedCoins: Int,
    val unknownOrQuote: Int,
    val hosts: List<HostCount>,
)

internal class PostScan(
    val addresses: List<String>,
    val posts: Int,
    val postsWithAddress: Int,
    val hosts: List<HostCount>,
)

internal fun scanPosts(posts: List<Post>): PostScan {
    val addresses = LinkedHashSet<String>()
    var withAddress = 0
    for (post in posts) {
        val found = Extractor.extract(post).candidates
        if (found.isNotEmpty()) withAddress++
        found.forEach { addresses += it.address }
    }
    return PostScan(addresses.toList(), posts.size, withAddress, topHosts(posts))
}

internal fun PostScan.finish(tokens: Map<String, ResolvedToken>): ReadFacts {
    var coins = 0
    var other = 0
    for (address in addresses) {
        val kind = tokens[address]?.resolved?.kind
        if (kind == ResolvedKind.TOKEN || kind == ResolvedKind.POOL) coins++ else other++
    }
    return ReadFacts(posts, postsWithAddress, addresses.size, coins, other, hosts)
}

private fun topHosts(posts: List<Post>): List<HostCount> {
    val counts = HashMap<String, Int>()
    for (post in posts) {
        for (host in Extractor.linkHosts(post)) counts[host] = (counts[host] ?: 0) + 1
    }
    return counts.entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(TOP_HOSTS)
        .map { HostCount(it.key, it.value) }
}