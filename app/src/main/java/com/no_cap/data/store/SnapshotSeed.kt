package com.no_cap.data.store

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.time.Instant

/** `assets/sample-snapshot.json`, written by `./gradlew :tools:makeSnapshot`: real grades of the sample groups. */
@Serializable
internal data class SnapshotFile(
    val version: Int = 1,
    val generatedAt: Long,
    val reports: List<ReportFile> = emptyList(),
)

/**
 * First run: stores the bundled sample reports for groups that have no report yet, so the first screen is
 * filled before the network answers. Each keeps the time it was graded, so "updated" stays true, and the
 * usual refresh replaces it. Returns how many were added. A snapshot that can't be read adds nothing.
 */
suspend fun NoCapStore.seedFromSnapshot(json: String): Int {
    val snapshot = try {
        StoreJson.decodeFromString(SnapshotFile.serializer(), json)
    } catch (e: SerializationException) {
        return 0
    } catch (e: IllegalArgumentException) {
        return 0
    }
    var added = 0
    for (file in snapshot.reports) {
        if (report(file.groupId) != null) continue
        val report = try {
            file.toReport()
        } catch (e: StoreFormatException) {
            continue
        }
        saveReport(report, Instant.ofEpochMilli(file.savedAt))
        added++
    }
    return added
}
