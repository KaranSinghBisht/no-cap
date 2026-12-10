package com.no_cap.data.store

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class SnapshotSeedTest {
    private val bundled = File("src/main/assets/sample-snapshot.json").readText()
    private val sampleIds = Regex("\"groupId\":\\s*(-?\\d+)").findAll(bundled).map { it.groupValues[1].toLong() }.toList()

    @Test
    fun `the bundled snapshot fills an empty store with every sample group`() = runBlocking {
        val store = NoCapStore.memory()
        assertEquals(3, sampleIds.size)
        assertEquals(3, store.seedFromSnapshot(bundled))
        for (id in sampleIds) {
            val cached = store.report(id)
            assertNotNull(cached)
            assertTrue(cached!!.report.group.title.endsWith("(sample)"))
            assertTrue(cached.report.calls.isNotEmpty())
            assertTrue(cached.report.headline.startsWith("\$10 on each of"))
            assertTrue(cached.savedAt.isBefore(Instant.now()))
        }
        assertTrue(store.problems().isEmpty())
    }

    @Test
    fun `seeding twice adds nothing, and a newer report is kept`() = runBlocking {
        val store = NoCapStore.memory()
        store.seedFromSnapshot(bundled)
        val first = store.report(sampleIds.first())!!
        val later = Instant.parse("2027-01-01T00:00:00Z")
        store.saveReport(first.report, later)
        assertEquals(0, store.seedFromSnapshot(bundled))
        assertEquals(later, store.report(sampleIds.first())?.savedAt)
    }

    @Test
    fun `a broken snapshot adds nothing`() = runBlocking {
        val store = NoCapStore.memory()
        assertEquals(0, store.seedFromSnapshot("not json"))
        assertEquals(0, store.seedFromSnapshot("{\"generatedAt\":1}"))
        assertEquals(0, store.seedFromSnapshot("{\"reports\":[{}]}"))
    }
}
