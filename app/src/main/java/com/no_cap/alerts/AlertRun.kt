package com.no_cap.alerts

import kotlinx.coroutines.CancellationException

internal enum class AlertOutcome { OK, RETRY, FAILED }

/** The Telegram source runs only when alerts are on, a group is picked, and a session is already on the phone. */
internal fun telegramAlertsWanted(alertsOn: Boolean, picks: Int, session: Boolean): Boolean =
    alertsOn && picks > 0 && session

internal fun combineOutcomes(outcomes: List<AlertOutcome>): AlertOutcome = when {
    outcomes.any { it == AlertOutcome.RETRY } -> AlertOutcome.RETRY
    outcomes.any { it == AlertOutcome.FAILED } -> AlertOutcome.FAILED
    else -> AlertOutcome.OK
}

/** Runs each step. A failure in one is recorded and the next step still runs. */
internal suspend fun runEach(count: Int, run: suspend (Int) -> AlertOutcome): List<AlertOutcome> {
    val out = ArrayList<AlertOutcome>(count)
    for (index in 0 until count) out += oneStep(index, run)
    return out
}

private suspend fun oneStep(index: Int, run: suspend (Int) -> AlertOutcome): AlertOutcome =
    try {
        run(index)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        AlertOutcome.FAILED
    }
