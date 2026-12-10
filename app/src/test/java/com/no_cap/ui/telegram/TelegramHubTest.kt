package com.no_cap.ui.telegram

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class TelegramHubTest {
    @Test fun twoCallersShareOneClientAndStartRunsOnce() = runBlocking {
        var opens = 0
        val hub = SharedClient<Any>()
        val first = hub.get { opens += 1; Any() }
        val second = hub.get { opens += 1; Any() }
        assertSame(first, second)
        assertEquals(1, opens)
        var starts = 0
        val opened = hub.start({ error("already open") }) {
            delay(20)
            starts += 1
            Result.success(Unit)
        }
        val skipped = hub.start({ error("already open") }) {
            starts += 1
            Result.success(Unit)
        }
        assertTrue(opened.isSuccess)
        assertTrue(skipped.isSuccess)
        assertEquals(1, starts)
    }

    @Test fun concurrentStartsRunTheOpenerOnce() = runBlocking {
        val hub = SharedClient<Any>()
        val starts = AtomicInteger()
        var opens = 0
        coroutineScope {
            repeat(8) {
                launch {
                    hub.start({ synchronized(hub) { opens += 1; Any() } }) {
                        delay(30)
                        starts.incrementAndGet()
                        Result.success(Unit)
                    }
                }
            }
        }
        assertEquals(1, opens)
        assertEquals(1, starts.get())
    }

    @Test fun aFailedStartCanBeTriedAgain() = runBlocking {
        val hub = SharedClient<Any>()
        val first = hub.start({ Any() }) { Result.failure(IllegalStateException("down")) }
        assertTrue(first.isFailure)
        val second = hub.start({ error("already open") }) { Result.success(Unit) }
        assertTrue(second.isSuccess)
    }

    @Test fun allowStartLetsTheNextStartRun() = runBlocking {
        val hub = SharedClient<Any>()
        var starts = 0
        hub.start({ Any() }) {
            starts += 1
            Result.success(Unit)
        }
        hub.allowStart()
        hub.start({ error("already open") }) {
            starts += 1
            Result.success(Unit)
        }
        assertEquals(2, starts)
    }
}
