package com.no_cap.grading

import com.no_cap.data.api.ResolvedToken
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

internal const val RESOLVE_BATCH = 30
internal const val RESOLVE_PARALLEL = 2

/**
 * Resolves [addresses] in batches of [RESOLVE_BATCH], with at most [RESOLVE_PARALLEL] requests at once.
 * [onProgress] sees 0, then the running total, up to [addresses].size.
 */
internal suspend fun resolveInBatches(
    addresses: List<String>,
    fetch: suspend (List<String>) -> Map<String, ResolvedToken>,
    onProgress: suspend (done: Int, total: Int) -> Unit,
): Map<String, ResolvedToken> {
    if (addresses.isEmpty()) return emptyMap()
    val batches = addresses.chunked(RESOLVE_BATCH)
    val gate = Semaphore(RESOLVE_PARALLEL)
    val lock = Mutex()
    val found = LinkedHashMap<String, ResolvedToken>()
    val done = AtomicInteger()
    onProgress(0, addresses.size)
    coroutineScope {
        batches.map { batch ->
            async {
                val fetched = gate.withPermit { fetch(batch) }
                lock.withLock {
                    found.putAll(fetched)
                    onProgress(done.addAndGet(batch.size), addresses.size)
                }
            }
        }.awaitAll()
    }
    return found
}
