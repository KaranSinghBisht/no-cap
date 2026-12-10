package com.no_cap.data.api

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RateRetryTest {
    @Test fun fourWaitsThenTheCallFails() = runBlocking {
        val clock = FakeClock()
        var tries = 0
        val retry = RateRetry(clock::sleep, jitterMs = { 0 })
        val error = try {
            retry.run {
                tries++
                RateAttempt.Limited(ApiError.RateLimited(), null)
            }
            null
        } catch (e: ApiError.RateLimited) {
            e
        }
        assertTrue(error is ApiError.RateLimited)
        assertEquals(5, tries)
        assertEquals(listOf(2_000L, 5_000L, 15_000L, 30_000L), clock.slept)
        assertEquals(52_000L, clock.nowMs)
    }

    @Test fun retryAfterBeatsAShorterSchedule() = runBlocking {
        val clock = FakeClock()
        var tries = 0
        val retry = RateRetry(clock::sleep, jitterMs = { 10 })
        val result = retry.run {
            tries++
            if (tries == 1) RateAttempt.Limited(ApiError.RateLimited(), 7) else RateAttempt.Ok("ok")
        }
        assertEquals("ok", result)
        assertEquals(listOf(7_010L), clock.slept)
    }

    @Test fun aLaterSuccessStopsWaiting() = runBlocking {
        val clock = FakeClock()
        var tries = 0
        val retry = RateRetry(clock::sleep, jitterMs = { 0 })
        val result = retry.run {
            tries++
            if (tries < 3) RateAttempt.Limited(ApiError.RateLimited(), null) else RateAttempt.Ok("ok")
        }
        assertEquals("ok", result)
        assertEquals(3, tries)
        assertEquals(listOf(2_000L, 5_000L), clock.slept)
    }

    @Test fun aDifferentServerErrorIsNotRetried() = runBlocking {
        val clock = FakeClock()
        var tries = 0
        val retry = RateRetry(clock::sleep, jitterMs = { 0 })
        val error = try {
            retry.run {
                tries++
                RateAttempt.Failed(ApiError.Server(503))
            }
            null
        } catch (e: ApiError.Server) {
            e
        }
        assertTrue(error is ApiError.Server)
        assertEquals(503, (error as ApiError.Server).status)
        assertEquals(1, tries)
        assertTrue(clock.slept.isEmpty())
    }

    @Test fun waitingIsMarkedUntilTheTriesEnd() = runBlocking {
        val clock = FakeClock()
        val marks = ArrayList<String>()
        var tries = 0
        var failed = false
        val retry = RateRetry(clock::sleep, jitterMs = { 0 }, onWait = { marks += if (it) "wait" else "done" })
        try {
            retry.run {
                tries++
                marks += "try$tries"
                RateAttempt.Limited(ApiError.RateLimited(), null)
            }
        } catch (e: ApiError.RateLimited) {
            failed = true
            assertTrue(e.message?.isNotEmpty() == true)
        }
        assertTrue(failed)
        assertEquals(listOf("try1", "wait", "try2", "try3", "try4", "try5", "done"), marks)
    }

    @Test fun waitUsesTheLongerOfScheduleAndHeaderPlusJitter() {
        assertEquals(2_000L, rateWaitMs(0, null, 0))
        assertEquals(2_040L, rateWaitMs(0, null, 40))
        assertEquals(5_000L, rateWaitMs(1, null, 0))
        assertEquals(15_000L, rateWaitMs(2, null, 0))
        assertEquals(30_000L, rateWaitMs(3, null, 0))
        assertEquals(7_010L, rateWaitMs(0, 7, 10))
        assertEquals(2_000L, rateWaitMs(0, 1, 0))
    }

    @Test fun only429AndCoinGecko503AreLimited() {
        val json = Json { ignoreUnknownKeys = true }
        val busy = """{"error":{"code":"rate_limited","message":"busy"}}"""
        val limited = rateAttempt(429, busy, 7, json) as RateAttempt.Limited
        assertEquals(7L, limited.retryAfterSeconds)
        assertTrue(limited.error is ApiError.RateLimited)
        assertTrue(rateAttempt(503, busy, null, json) is RateAttempt.Limited)
        assertTrue(rateAttempt(429, "not json", null, json) is RateAttempt.Limited)
        val upstream = rateAttempt(503, """{"error":{"code":"upstream","message":"x"}}""", null, json)
        assertTrue(upstream is RateAttempt.Failed)
        assertTrue(rateAttempt(200, "ok", null, json) is RateAttempt.Ok)
    }

    @Test fun retryAfterIsWholeSecondsOrAbsent() {
        assertEquals(7L, retryAfterSeconds("7"))
        assertEquals(12L, retryAfterSeconds(" 12 "))
        assertEquals(null, retryAfterSeconds(null))
        assertEquals(null, retryAfterSeconds(""))
        assertEquals(null, retryAfterSeconds("Wed, 21 Oct 2015 07:28:00 GMT"))
        assertEquals(null, retryAfterSeconds("-1"))
    }

    @Test fun priceRateLimitMatchesTheTwoServerAnswers() {
        assertTrue(isPriceRateLimit(429, null))
        assertTrue(isPriceRateLimit(429, "rate_limited"))
        assertTrue(isPriceRateLimit(503, "rate_limited"))
        assertTrue(!isPriceRateLimit(503, "upstream"))
        assertTrue(!isPriceRateLimit(503, null))
        assertTrue(!isPriceRateLimit(500, "rate_limited"))
        assertTrue(!isPriceRateLimit(200, "rate_limited"))
    }
}

private class FakeClock {
    var nowMs = 0L
        private set
    val slept = ArrayList<Long>()

    suspend fun sleep(ms: Long) {
        slept += ms
        nowMs += ms
    }
}
