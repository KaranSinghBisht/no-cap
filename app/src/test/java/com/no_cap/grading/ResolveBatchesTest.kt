package com.no_cap.grading

import com.no_cap.data.api.ResolvedToken
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ResolveBatchesTest {
    @Test fun batchesAreThirtyWithAShortLastBatch() = runBlocking {
        val sizes = ArrayList<Int>()
        resolveInBatches(names(75), { batch ->
            sizes += batch.size
            emptyMap()
        }) { _, _ -> }
        assertEquals(listOf(15, 30, 30), sizes.sorted())
    }

    @Test fun atMostTwoBatchesAreInFlight() = runBlocking {
        val entered = AtomicInteger(0)
        val release = CompletableDeferred<Unit>()
        val twoIn = CompletableDeferred<Unit>()
        val job = launch {
            resolveInBatches(names(90), { _ ->
                if (entered.incrementAndGet() == RESOLVE_PARALLEL) twoIn.complete(Unit)
                release.await()
                emptyMap<String, ResolvedToken>()
            }) { _, _ -> }
        }
        withTimeout(2_000) { twoIn.await() }
        delay(40)
        assertEquals(RESOLVE_PARALLEL, entered.get())
        release.complete(Unit)
        job.join()
    }

    @Test fun progressStartsAtZeroAndEndsAtTheTotal() = runBlocking {
        val seen = ArrayList<Pair<Int, Int>>()
        resolveInBatches(names(75), { emptyMap() }) { done, total -> seen += done to total }
        assertEquals(0 to 75, seen.first())
        assertEquals(75, seen.last().first)
        assertTrue(seen.all { it.second == 75 })
        assertTrue(seen.zipWithNext().all { (a, b) -> b.first >= a.first })
    }

    @Test fun anEmptyListDoesNoWork() = runBlocking {
        var fetches = 0
        var progress = 0
        val got = resolveInBatches(emptyList(), {
            fetches++
            emptyMap<String, ResolvedToken>()
        }) { _, _ -> progress++ }
        assertTrue(got.isEmpty())
        assertEquals(0, fetches)
        assertEquals(0, progress)
    }

    private fun names(n: Int): List<String> = List(n) { "addr-$it" }
}
