package com.no_cap.data.store

import com.no_cap.core.grade.GradeResult
import com.no_cap.data.api.ResolvedToken
import com.no_cap.grading.GroupReport
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

private val NOTIFIED_FOR = Duration.ofHours(48)

/** The last saved report for one group, and when it was saved. */
data class CachedReport(val report: GroupReport, val savedAt: Instant)

/**
 * Grades, resolver results, the last report for each group, and mints already alerted.
 * A bad file is treated as empty. The failure is kept in [problems] for the caller.
 */
class NoCapStore internal constructor(private val files: StoreFiles) {
    constructor(directory: File) : this(LocalStore(directory))

    private val seen = CopyOnWriteArrayList<StoreProblem>()

    fun problems(): List<StoreProblem> = seen.toList()

    suspend fun token(address: String, now: Instant): ResolvedToken? {
        val path = StorePaths.token(address)
        val file = read(path, TokenFile.serializer()) ?: return null
        val token = decode(path) { file.toToken() } ?: return null
        return if (CacheRules.freshToken(token.resolved.kind, Instant.ofEpochMilli(file.fetchedAt), now)) token else null
    }

    suspend fun saveToken(address: String, token: ResolvedToken, fetchedAt: Instant) {
        write(StorePaths.token(address), token.toFile(address, fetchedAt), TokenFile.serializer())
    }

    suspend fun grade(mint: String, postMinute: Long, now: Instant): GradeResult? {
        val path = StorePaths.grade(mint, postMinute)
        val file = read(path, GradeFile.serializer()) ?: return null
        val grade = decode(path) { file.toGrade() } ?: return null
        return if (CacheRules.freshGrade(grade, Instant.ofEpochMilli(file.fetchedAt), now)) grade else null
    }

    suspend fun saveGrade(mint: String, postMinute: Long, grade: GradeResult, fetchedAt: Instant) {
        write(StorePaths.grade(mint, postMinute), grade.toFile(fetchedAt), GradeFile.serializer())
    }

    suspend fun report(groupId: Long): CachedReport? {
        val path = StorePaths.report(groupId)
        val file = read(path, ReportFile.serializer()) ?: return null
        val report = decode(path) { file.toReport() } ?: return null
        return CachedReport(report, Instant.ofEpochMilli(file.savedAt))
    }

    suspend fun saveReport(report: GroupReport, savedAt: Instant) {
        write(StorePaths.report(report.group.id), report.toFile(savedAt), ReportFile.serializer())
    }

    suspend fun deleteEverything() {
        files.deleteEverything()
    }

    suspend fun receipt(kind: String, groupId: Long): StoredReceipt? {
        val path = StorePaths.receipts()
        val file = read(path, ReceiptIndexFile.serializer()) ?: return null
        val match = file.items.firstOrNull { it.kind == kind && it.groupId == groupId } ?: return null
        return decode(path) { match.toStored() }
    }

    /**
     * Replaces the receipt with the same kind and group id.
     * [accept] runs inside the file lock. A false result leaves the stored receipts unchanged and this returns false.
     * A disk failure also returns false, after the failure is kept in [problems].
     */
    suspend fun saveReceipt(receipt: StoredReceipt, accept: () -> Boolean): Boolean {
        var wrote = false
        return try {
            files.update(StorePaths.receipts(), ReceiptIndexFile.serializer(), ReceiptIndexFile()) { current ->
                if (!accept()) current else {
                    wrote = true
                    replaced(current, receipt)
                }
            }
            wrote
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            note(StorePaths.receipts(), e)
            false
        } catch (e: SerializationException) {
            note(StorePaths.receipts(), e)
            false
        }
    }

    suspend fun clearReceipts() {
        write(StorePaths.receipts(), ReceiptIndexFile(), ReceiptIndexFile.serializer())
    }

    /**
     * Mints notified at [now] or within the previous 48 hours.
     * A mint notified exactly 48 hours ago is still here. One second later it is dropped.
     */
    suspend fun notifiedMints(now: Instant): Set<String> {
        val path = StorePaths.notified()
        val file = read(path, NotifiedFile.serializer()) ?: return emptySet()
        val kept = file.mints.filter { notifiedStill(it.at, now) }
        if (kept.size != file.mints.size) write(path, NotifiedFile(kept), NotifiedFile.serializer())
        return kept.map { it.mint }.toSet()
    }

    /** What the last alert check did with the user's groups. Null until one has run. */
    suspend fun alertCheck(): AlertCheck? = read(StorePaths.alertCheck(), AlertCheck.serializer())

    suspend fun saveAlertCheck(check: AlertCheck) {
        write(StorePaths.alertCheck(), check, AlertCheck.serializer())
    }

    /** Epoch seconds of the last successful alert read for [groupId]. Null until the first run. */
    suspend fun watermark(groupId: Long): Long? {
        val file = read(StorePaths.watermarks(), WatermarksFile.serializer()) ?: return null
        return file.groups.firstOrNull { it.groupId == groupId }?.at
    }

    /** Stores the alert watermark. A disk failure is kept in [problems] and this returns. */
    suspend fun saveWatermark(groupId: Long, epochSeconds: Long) {
        val path = StorePaths.watermarks()
        try {
            files.update(path, WatermarksFile.serializer(), WatermarksFile()) { current ->
                val kept = current.groups.filterNot { it.groupId == groupId }
                WatermarksFile(kept + WatermarkEntry(groupId, epochSeconds))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            note(path, e)
        } catch (e: SerializationException) {
            note(path, e)
        }
    }

    /** Remember [mints] as notified at [at]. A mint already inside the window keeps its earlier time. */
    suspend fun rememberNotified(mints: Collection<String>, at: Instant) {
        val incoming = mints.filter { it.isNotBlank() }.distinct()
        if (incoming.isEmpty()) return
        val path = StorePaths.notified()
        val current = read(path, NotifiedFile.serializer()) ?: NotifiedFile()
        val kept = current.mints.filter { notifiedStill(it.at, at) }
        val known = kept.map { it.mint }.toSet()
        val added = incoming.filter { it !in known }.map { NotifiedMintFile(it, at.toEpochMilli()) }
        write(path, NotifiedFile(kept + added), NotifiedFile.serializer())
    }

    companion object {
        /** The same rules as the file store, with nothing written to disk. For tests. */
        fun memory(): NoCapStore = NoCapStore(MemoryFiles())
    }

    private suspend fun <T> read(path: String, serializer: KSerializer<T>): T? {
        val stored = files.read(path, serializer)
        val error = stored.error
        if (error != null) {
            note(path, error)
            return null
        }
        return stored.value
    }

    private fun <T> decode(path: String, block: () -> T): T? =
        try {
            block()
        } catch (e: StoreFormatException) {
            note(path, e)
            null
        }

    private suspend fun <T> write(path: String, value: T, serializer: KSerializer<T>) {
        try {
            files.write(path, value, serializer)
        } catch (e: IOException) {
            note(path, e)
        } catch (e: SerializationException) {
            note(path, e)
        }
    }

    private fun note(path: String, error: Throwable) {
        seen += StoreProblem(path, error)
    }

    private fun replaced(current: ReceiptIndexFile, receipt: StoredReceipt): ReceiptIndexFile {
        val kept = current.items.filterNot { it.kind == receipt.kind && it.groupId == receipt.groupId }
        return ReceiptIndexFile(kept + receipt.toFile())
    }

    private fun notifiedStill(atMillis: Long, now: Instant): Boolean =
        Duration.between(Instant.ofEpochMilli(atMillis), now) <= NOTIFIED_FOR
}
