package com.no_cap.tools.baseline

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** What $10 on random coins of one age bucket became at one horizon (graded calls only). */
@Serializable
data class BaselineRow(val bucket: String, val horizon: String, val n: Int, val median: Double, val mean: Double)

@Serializable
data class BaselineFile(
    val version: Int = 1,
    val generatedAt: Long,
    val date: String,
    val seed: Long,
    val method: String,
    val entries: List<BaselineRow>,
) {
    fun toJson(): String = PRETTY.encodeToString(this)

    companion object {
        private val PRETTY = Json { prettyPrint = true; encodeDefaults = true }
    }
}
