package com.no_cap.tools.snapshot

import com.no_cap.core.grade.Horizon
import com.no_cap.core.verdict.AgeBucket
import com.no_cap.core.verdict.Baseline
import com.no_cap.core.verdict.BaselineEntry
import com.no_cap.tools.baseline.BaselineFile
import kotlinx.serialization.json.Json
import java.time.LocalDate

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