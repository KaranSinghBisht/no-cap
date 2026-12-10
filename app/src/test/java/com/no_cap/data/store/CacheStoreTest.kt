package com.no_cap.data.store

import com.no_cap.core.calls.CallStats
import com.no_cap.core.calls.Resolved
import com.no_cap.core.calls.ResolvedKind
import com.no_cap.core.grade.GradeResult
import com.no_cap.core.grade.GradeState
import com.no_cap.core.grade.Horizon
import com.no_cap.core.grade.HorizonGrade
import com.no_cap.core.verdict.GroupSummary
import com.no_cap.core.verdict.Verdict
import com.no_cap.data.api.ResolvedToken
import com.no_cap.grading.CallReport
import com.no_cap.grading.GroupReport
import com.no_cap.grading.ReadFacts
import com.no_cap.telegram.GroupInfo
import com.no_cap.telegram.ReadStop
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.Duration
import java.time.Instant

private const val MINT = "MintA"
private const val MINUTE = 28_333_333L
private const val ENTRY = 1_700_000_000L

class CacheStoreTest {
    @Test fun gradeExactlyFiveMinutesOldIsReused() = test { open ->
        val at = Instant.ofEpochSecond(ENTRY)
        open.store.saveGrade(MINT, MINUTE, graded(ENTRY), at)
        assertEquals(graded(ENTRY), open.store.grade(MINT, MINUTE, at.plus(Duration.ofMinutes(5))))
    }

    @Test fun gradeOneSecondPastFiveMinutesIsRefetched() = test { open ->
        val at = Instant.ofEpochSecond(ENTRY)
        open.store.saveGrade(MINT, MINUTE, graded(ENTRY), at)
        val later = at.plus(Duration.ofMinutes(5)).plusSeconds(1)
        assertNull(open.store.grade(MINT, MINUTE, later))
        assertNull(open.store.grade(MINT, MINUTE, at.plus(Duration.ofDays(365))))
    }

    @Test fun noTradesLastsADayNotFiveMinutes() = test { open ->
        val at = Instant.ofEpochSecond(ENTRY)
        val grade = noTrades()
        open.store.saveGrade(MINT, MINUTE, grade, at)
        assertEquals(grade, open.store.grade(MINT, MINUTE, at.plus(Duration.ofMinutes(5)).plusSeconds(1)))
        assertEquals(grade, open.store.grade(MINT, MINUTE, at.plus(Duration.ofHours(24))))
        assertNull(open.store.grade(MINT, MINUTE, at.plus(Duration.ofHours(24)).plusSeconds(1)))
    }

    @Test fun unknownFollowsTheFiveMinuteRule() = test { open ->
        val at = Instant.ofEpochSecond(ENTRY)
        val grade = unknown()
        open.store.saveGrade(MINT, MINUTE, grade, at)
        assertEquals(grade, open.store.grade(MINT, MINUTE, at.plus(Duration.ofMinutes(5))))
        assertNull(open.store.grade(MINT, MINUTE, at.plus(Duration.ofMinutes(5)).plusSeconds(1)))
    }

    @Test fun settledAtExactlyTwentyFourHoursAfterTheD7Target() = test { open ->
        val at = d7Ready(ENTRY)
        open.store.saveGrade(MINT, MINUTE, graded(ENTRY), at)
        assertEquals(graded(ENTRY), open.store.grade(MINT, MINUTE, at.plus(Duration.ofDays(400))))
    }

    @Test fun gradedBeforeTheSettleTimeFollowsTheFiveMinuteRule() = test { open ->
        val at = d7Ready(ENTRY).minusSeconds(1)
        open.store.saveGrade(MINT, MINUTE, graded(ENTRY), at)
        assertNotNull(open.store.grade(MINT, MINUTE, at.plus(Duration.ofMinutes(5))))
        assertNull(open.store.grade(MINT, MINUTE, at.plus(Duration.ofMinutes(5)).plusSeconds(1)))
        assertNull(open.store.grade(MINT, MINUTE, at.plus(Duration.ofDays(365))))
    }

    @Test fun missingEntryTimeIsNotSettled() = test { open ->
        val at = d7Ready(ENTRY)
        open.store.saveGrade(MINT, MINUTE, graded(ENTRY).copy(entryAt = null), at)
        assertNull(open.store.grade(MINT, MINUTE, at.plus(Duration.ofMinutes(5)).plusSeconds(1)))
    }

    @Test fun knownTokenLastsExactlyOneDay() = test { open ->
        val at = Instant.ofEpochMilli(1_700_000_000_000)
        val token = token("Addr1", ResolvedKind.POOL)
        open.store.saveToken(token.address, token, at)
        assertEquals(token, open.store.token(token.address, at.plus(Duration.ofHours(1)).plusSeconds(1)))
        assertEquals(token, open.store.token(token.address, at.plus(Duration.ofHours(24))))
        assertNull(open.store.token(token.address, at.plus(Duration.ofHours(24)).plusSeconds(1)))
    }

    @Test fun unknownAddressLastsExactlyOneHour() = test { open ->
        val at = Instant.ofEpochMilli(1_700_000_000_000)
        val token = token("AddrUnknown", ResolvedKind.UNKNOWN)
        open.store.saveToken(token.address, token, at)
        assertEquals(token, open.store.token(token.address, at.plus(Duration.ofHours(1))))
        assertNull(open.store.token(token.address, at.plus(Duration.ofHours(1)).plusSeconds(1)))
    }

    @Test fun corruptFileReadsEmptyAndReportsTheError() = test { open ->
        val path = StorePaths.grade("MintBad", 3)
        File(open.root, "grades").mkdirs()
        File(open.root, path).writeText("{")
        val direct = open.files.read(path, GradeFile.serializer())
        assertNull(direct.value)
        assertNotNull(direct.error)
        assertNull(open.store.grade("MintBad", 3, Instant.EPOCH))
        val problem = open.store.problems().single()
        assertEquals(path, problem.path)
        assertNotNull(problem.error)
    }

    @Test fun unreadableFileReadsEmptyAndReportsTheError() = test { open ->
        val path = StorePaths.grade("MintDir", 4)
        File(open.root, path).mkdirs()
        val direct = open.files.read(path, GradeFile.serializer())
        assertNull(direct.value)
        assertNotNull(direct.error)
        assertNull(open.store.grade("MintDir", 4, Instant.EPOCH))
        assertEquals(path, open.store.problems().single().path)
    }

    @Test fun missingFileIsEmptyWithoutAnError() = test { open ->
        val direct = open.files.read(StorePaths.grade("Nobody", 1), GradeFile.serializer())
        assertNull(direct.value)
        assertNull(direct.error)
        assertTrue(open.store.problems().isEmpty())
    }

    @Test fun savedGradeDoesNotContainCandlesAndSurvivesANewStore() = test { open ->
        val at = d7Ready(ENTRY)
        open.store.saveGrade(MINT, MINUTE, graded(ENTRY, 2.5), at)
        open.store.saveGrade(MINT, MINUTE, graded(ENTRY, 3.5), at)
        val text = File(open.root, StorePaths.grade(MINT, MINUTE)).readText()
        assertFalse(text.contains("candle"))
        assertFalse(text.contains("volume"))
        assertFalse(text.contains("\"minute\""))
        assertFalse(text.contains("\"hour\""))
        val reopened = NoCapStore(LocalStore(open.root))
        assertEquals(graded(ENTRY, 3.5), reopened.grade(MINT, MINUTE, at.plus(Duration.ofDays(10))))
    }

    @Test fun aCappedBotFeedSurvivesANewStore() = test { open ->
        val at = Instant.parse("2026-12-10T00:00:00Z")
        val oldest = Instant.parse("2026-12-06T00:00:00Z")
        val saved = report().copy(
            read = ReadFacts(
                12, 10, 10, 10, 0, emptyList(),
                newestAt = at, messagesSeen = 3000, stop = ReadStop.CAP,
                oldestAt = oldest, botFeed = true,
            ),
        )
        open.store.saveReport(saved, at)
        assertEquals(saved, NoCapStore(LocalStore(open.root)).report(-5)?.report)
    }

    @Test fun reportSurvivesANewStore() = test { open ->
        val at = Instant.ofEpochMilli(1_700_000_000_000)
        open.store.saveReport(report(), at)
        val reopened = NoCapStore(LocalStore(open.root))
        val cached = reopened.report(-5)
        assertEquals(report(), cached?.report)
        assertEquals(at, cached?.savedAt)
    }

    @Test fun deleteEverythingRemovesEveryCacheFile() = test { open ->
        val at = Instant.ofEpochSecond(ENTRY)
        open.store.saveGrade(MINT, MINUTE, graded(ENTRY), at)
        open.store.saveToken("Addr1", token("Addr1", ResolvedKind.TOKEN), at)
        open.store.saveReport(report(), at)
        assertTrue(fileCount(open.root) >= 3)
        open.files.deleteEverything()
        assertEquals(0, fileCount(open.root))
        assertNull(open.store.grade(MINT, MINUTE, at))
        assertNull(open.store.token("Addr1", at))
        assertNull(open.store.report(-5))
        open.store.saveGrade(MINT, MINUTE, graded(ENTRY), at)
        assertNotNull(open.store.grade(MINT, MINUTE, at))
        open.store.deleteEverything()
        assertEquals(0, fileCount(open.root))
        assertNull(open.store.grade(MINT, MINUTE, at))
    }

    @Test fun memoryDeleteEverythingEmptiesTheFake() = runBlocking {
        val store = NoCapStore.memory()
        val at = Instant.ofEpochSecond(ENTRY)
        store.saveGrade(MINT, MINUTE, graded(ENTRY), at)
        store.saveToken("Addr1", token("Addr1", ResolvedKind.TOKEN), at)
        store.deleteEverything()
        assertNull(store.grade(MINT, MINUTE, at))
        assertNull(store.token("Addr1", at))
    }

    private fun graded(entryAt: Long, price: Double = 1.25) = GradeResult(
        state = GradeState.GRADED,
        entryPrice = price,
        entryAt = entryAt,
        horizons = mapOf(
            Horizon.H1 to HorizonGrade(GradeState.GRADED, 11.0, 11.0, false),
            Horizon.D1 to HorizonGrade(GradeState.GRADED, 12.0, 12.0, false),
            Horizon.D7 to HorizonGrade(GradeState.GRADED, 13.0, 0.0, true),
        ),
        peakValue = 40.0,
        peakAt = entryAt + 50,
    )

    private fun noTrades() = GradeResult(
        GradeState.NO_TRADES,
        horizons = Horizon.entries.associateWith { HorizonGrade(GradeState.NO_TRADES) },
    )

    private fun unknown() = GradeResult(
        GradeState.UNKNOWN,
        horizons = Horizon.entries.associateWith { HorizonGrade(GradeState.UNKNOWN) },
    )

    private fun d7Ready(entryAt: Long): Instant =
        Instant.ofEpochSecond(entryAt).plus(Duration.ofDays(7)).plus(Duration.ofHours(24))

    private fun token(address: String, kind: ResolvedKind) = ResolvedToken(
        address = address,
        resolved = Resolved(kind, if (kind == ResolvedKind.UNKNOWN) null else "MintOf$address"),
        symbol = if (kind == ResolvedKind.UNKNOWN) null else "POP",
        name = if (kind == ResolvedKind.UNKNOWN) null else "Popcoin",
        logoUrl = if (kind == ResolvedKind.UNKNOWN) null else "https://example.test/p.png",
        liquidityUsd = if (kind == ResolvedKind.UNKNOWN) null else 0.0,
        createdAt = if (kind == ResolvedKind.UNKNOWN) null else Instant.ofEpochMilli(1_700_000_000_000),
    )

    private fun report(): GroupReport {
        val posted = Instant.ofEpochMilli(1_700_000_100_000)
        val call = CallReport(
            mint = MINT, symbol = "POP", name = "Popcoin", logoUrl = null, postedAt = posted,
            state = GradeState.GRADED, entryPrice = 1.0,
            h1 = HorizonGrade(GradeState.GRADED, 10.0, 10.0, false),
            d1 = HorizonGrade(GradeState.GRADED, 20.0, 19.0, false),
            d7 = HorizonGrade(GradeState.TOO_NEW),
            peakValue = 30.0,
        )
        return GroupReport(
            group = GroupInfo(-5, "Early", false, 12),
            rule = "a rule",
            verdict = Verdict.NO_CAP,
            summary = GroupSummary(1, 10.0, 19.0, 19.0, 19.0, 19.0, 1, 1, Horizon.D1),
            headline = "headline",
            braggingCheck = "check",
            stats = CallStats(1, 2, 3, 4),
            capped = true,
            totalBeforeCap = 9,
            calls = listOf(call),
        )
    }
}

private class OpenStore(val root: File) {
    val files = LocalStore(root)
    val store = NoCapStore(files)
}

private fun fileCount(root: File): Int = root.walkTopDown().count { it.isFile }

private fun test(block: suspend (OpenStore) -> Unit) = runBlocking {
    val root = Files.createTempDirectory("nocap-store").toFile()
    try {
        block(OpenStore(root))
    } finally {
        root.deleteRecursively()
    }
}
