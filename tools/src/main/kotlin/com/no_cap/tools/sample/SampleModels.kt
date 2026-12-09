package com.no_cap.tools.sample

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

const val SAMPLE_NOTE = "Sample groups made by No Cap. Every post was written by a rule over real CoinGecko price history. " +
    "Not a real group, person or message. Tokens were drawn from pools CoinGecko still lists, newest 20 in each slice of pool age, " +
    "never chosen by today's price, volume or liquidity. Pools CoinGecko has dropped are missing, and rules were tried on a sample of tokens, not all of them."

@Serializable
data class SamplePost(
    val messageId: Int,
    val postedAt: Long,
    val text: String,
    val links: List<String>,
    val codeSpans: List<String>,
)

@Serializable
data class SampleGroup(val id: Long, val title: String, val rule: String, val posts: List<SamplePost>)

@Serializable
data class SampleFile(
    val version: Int = 1,
    val generatedAt: Long,
    val seed: Long,
    val windowFrom: Long,
    val windowTo: Long,
    val note: String = SAMPLE_NOTE,
    val groups: List<SampleGroup>,
) {
    fun toJson(): String = PRETTY.encodeToString(this)

    companion object {
        private val PRETTY = Json { prettyPrint = true; encodeDefaults = true }
    }
}
