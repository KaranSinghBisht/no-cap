package com.no_cap.tools.sample

import com.no_cap.tools.DAY
import com.no_cap.tools.HOUR
import com.no_cap.tools.candle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val created = 1_700_000_000L - 1_700_000_000L % 60

    @Test
    fun earlyBirdPostsWhenTheCrossingMinuteEnds() {
        val minute = listOf(
            candle(created, volume = 20_000.0),
            candle(created + 60, volume = 20_000.0),
            candle(created + 600, volume = 10_000.0),
            candle(created + 660, volume = 99_000.0),
        )
        assertEquals(created + 660, EarlyBirdRule(50_000.0).detect(minute, created))
    }

    @Test
    fun earlyBirdThresholdIsInclusiveAndUsesVolumeSinceLaunch() {
        val minute = listOf(candle(created, volume = 30_000.0), candle(created + 120, volume = 20_000.0))
        assertEquals(created + 180, EarlyBirdRule(50_000.0).detect(minute, created))
        assertNull(EarlyBirdRule(50_001.0).detect(minute, created))
    }

    @Test
    fun earlyBirdIgnoresCrossingsAfterTheFirstHour() {
        val minute = listOf(candle(created, volume = 1_000.0), candle(created + HOUR, volume = 80_000.0))
        assertNull(EarlyBirdRule().detect(minute, created))
    }

    @Test
    fun earlyBirdAcceptsTheLastMinuteOfTheFirstHour() {
        val minute = listOf(candle(created + HOUR - 60, volume = 60_000.0))
        assertEquals(created + HOUR, EarlyBirdRule().detect(minute, created))
    }

    @Test
    fun pumpChaserFiresOnTheFirstMinuteAtTwiceThePriceFromAnHourBefore() {
        val minute = listOf(
            candle(created, close = 1.0),
            candle(created + 3_600, close = 1.9),
            candle(created + 3_660, close = 2.0),
            candle(created + 3_720, close = 5.0),
        )
        assertEquals(created + 3_720, PumpChaserRule().detect(minute, created))
    }

    @Test
    fun pumpChaserNeedsAPriceAnHourEarlier() {
        val minute = listOf(candle(created, close = 1.0), candle(created + 1_800, close = 9.0))
        assertNull(PumpChaserRule().detect(minute, created))
    }

    @Test
    fun pumpChaserStopsAtOneDayOld() {
        val minute = listOf(candle(created, close = 1.0), candle(created + DAY, close = 9.0))
        assertNull(PumpChaserRule().detect(minute, created))
        val inside = listOf(candle(created, close = 1.0), candle(created + DAY - 3_600, close = 9.0))
        assertEquals(created + DAY - 3_540, PumpChaserRule().detect(inside, created))
    }

    @Test
    fun pumpChaserRatioChangesTheFiringPoint() {
        val minute = listOf(candle(created, close = 1.0), candle(created + 3_600, close = 1.5))
        assertNull(PumpChaserRule(2.0).detect(minute, created))
        assertEquals(created + 3_660, PumpChaserRule(1.5).detect(minute, created))
    }

    @Test
    fun volumeWatchFiresOnTheFirstLoudHourAfterTwoQuietDays() {
        val start = created + 10 * DAY
        val hours = listOf(
            candle(start + 60 * HOUR, volume = 100_000.0),
            candle(start + 72 * HOUR, volume = 250_000.0),
            candle(start + 73 * HOUR, volume = 900_000.0),
        )
        assertEquals(start + 73 * HOUR, VolumeWatchRule().detect(hours, created, coveredFrom = start))
    }

    @Test
    fun volumeWatchSkipsALoudHourThatFollowsAnotherWithinTwoDays() {
        val start = created + 10 * DAY
        val hours = listOf(candle(start + 60 * HOUR, volume = 300_000.0), candle(start + 80 * HOUR, volume = 300_000.0))
        assertEquals(start + 61 * HOUR, VolumeWatchRule().detect(hours, created, coveredFrom = start))
        assertNull(VolumeWatchRule().detect(hours.drop(1), created, coveredFrom = start + 40 * HOUR))
    }

    @Test
    fun volumeWatchNeedsTwoQuietDaysOfKnownHistory() {
        val start = created + 10 * DAY
        val loud = listOf(candle(start + 60 * HOUR, volume = 300_000.0))
        assertNull(VolumeWatchRule().detect(loud, created, coveredFrom = start + 20 * HOUR))
        assertEquals(start + 61 * HOUR, VolumeWatchRule().detect(loud, created, coveredFrom = start + 12 * HOUR))
    }

    @Test
    fun volumeWatchNeedsATokenOverSevenDaysOldAtTheEndOfTheHour() {
        val loud = candle(created + 7 * DAY - HOUR, volume = 300_000.0)
        assertNull(VolumeWatchRule().detect(listOf(loud), created, coveredFrom = created))
        val later = candle(created + 7 * DAY, volume = 300_000.0)
        assertEquals(created + 7 * DAY + HOUR, VolumeWatchRule().detect(listOf(later), created, coveredFrom = created))
    }

    @Test
    fun ruleTextsStateTheThresholdsThatWereApplied() {
        assertTrue("$50,000" in EarlyBirdRule(50_000.0).text)
        assertTrue("$10,000" in EarlyBirdRule(10_000.0).text)
        assertTrue("twice" in PumpChaserRule(2.0).text)
        assertTrue("1.5 times" in PumpChaserRule(1.5).text)
        assertTrue("$250,000" in VolumeWatchRule().text)
        assertTrue("48" in VolumeWatchRule().text && "7 days" in VolumeWatchRule().text)
    }
}
