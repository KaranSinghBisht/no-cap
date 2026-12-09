package com.no_cap.data.baseline

import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.AgeBucket
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.verdict.BaselineEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

@Serializable
data class BaselineFile(val version: Int = 1, val date: String, val entries: List<BaselineRow> = emptyList())

@Serializable
data class BaselineRow(val bucket: String, val horizon: String, val n: Int, val median: Double, val mean: Double)

/** Reads `baseline.json` into core's [Baseline]. Rows with names core doesn't know are skipped. */
object BaselineParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): Baseline {
        val file = json.decodeFromString<BaselineFile>(text)
        val entries = file.entries.mapNotNull { row ->
            val bucket = AgeBucket.entries.firstOrNull { it.name == row.bucket } ?: return@mapNotNull null
            val horizon = Horizon.entries.firstOrNull { it.name == row.horizon } ?: return@mapNotNull null
            (bucket to horizon) to BaselineEntry(row.median, row.mean, row.n)
        }.toMap()
        return Baseline(entries, LocalDate.parse(file.date))
    }
}
