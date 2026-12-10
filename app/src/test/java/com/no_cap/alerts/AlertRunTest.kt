package com.no_cap.alerts

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertRunTest {
    @Test fun telegramIsSkippedWithoutASessionOrPicksOrTheSwitch() {
        assertFalse(telegramAlertsWanted(alertsOn = true, picks = 2, session = false))
        assertFalse(telegramAlertsWanted(alertsOn = false, picks = 2, session = true))
        assertFalse(telegramAlertsWanted(alertsOn = true, picks = 0, session = true))
        assertTrue(telegramAlertsWanted(alertsOn = true, picks = 1, session = true))
    }

    @Test fun oneStepFailingDoesNotStopTheNext() = runBlocking {
        val ran = ArrayList<Int>()
        val outcomes = runEach(2) { index ->
            ran += index
            if (index == 0) throw IllegalStateException("down")
            AlertOutcome.OK
        }
        assertEquals(listOf(0, 1), ran)
        assertEquals(listOf(AlertOutcome.FAILED, AlertOutcome.OK), outcomes)
        assertEquals(AlertOutcome.FAILED, combineOutcomes(outcomes))
    }

    @Test fun retryBeatsAHardFailure() {
        val mixed = listOf(AlertOutcome.FAILED, AlertOutcome.RETRY, AlertOutcome.OK)
        assertEquals(AlertOutcome.RETRY, combineOutcomes(mixed))
        assertEquals(AlertOutcome.OK, combineOutcomes(emptyList()))
    }
}
