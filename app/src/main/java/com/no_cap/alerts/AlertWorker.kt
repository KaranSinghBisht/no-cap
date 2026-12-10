package com.no_cap.alerts

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.no_cap.BuildConfig
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.HttpNoCapApi
import com.no_cap.data.api.NoCapApi
import com.no_cap.data.store.AlertCheck
import com.no_cap.data.store.LocalStore
import com.no_cap.data.store.NoCapStore
import com.no_cap.grading.GroupReport
import com.no_cap.ui.telegram.PickedIds
import com.no_cap.ui.telegram.TelegramHub
import com.no_cap.ui.telegram.telegramSessionExists
import kotlinx.coroutines.CancellationException

/**
 * One pass of the alert check. The sample feed runs when the switch is on.
 * Picked groups run only when that switch is on, a chat is picked, and a Telegram session is already on the phone.
 */
class AlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!AlertPrefs.open(applicationContext).enabled()) return Result.success()
        val store = NoCapStore(LocalStore.open(applicationContext))
        val api = HttpNoCapApi(BuildConfig.API_BASE)
        val steps = steps(store, api)
        return resultOf(combineOutcomes(runEach(steps.size) { steps[it]() }))
    }

    private fun steps(store: NoCapStore, api: NoCapApi): List<suspend () -> AlertOutcome> {
        val steps = ArrayList<suspend () -> AlertOutcome>()
        steps += { deliver(AlertDecider(SampleAlertSource(api), store)) }
        if (telegramWanted()) steps += { runTelegram(store, api) }
        return steps
    }

    private fun telegramWanted(): Boolean {
        val context = applicationContext
        val count = PickedIds.open(context).read().size
        return telegramAlertsWanted(true, count, telegramSessionExists(context))
    }

    private suspend fun runTelegram(store: NoCapStore, api: NoCapApi): AlertOutcome {
        val started = TelegramHub.start(applicationContext)
        if (started.isFailure) {
            skipped(store, "Telegram couldn't start.")
            return quietOrRetry(started.exceptionOrNull())
        }
        return readReady(store, api)
    }

    private suspend fun readReady(store: NoCapStore, api: NoCapApi): AlertOutcome {
        // Leave the client running. It is cheap, and stopping it could cut off a screen that is just opening.
        val client = TelegramHub.client(applicationContext)
        if (!client.awaitReady()) return skipped(store, "Telegram wasn't ready.")
        val messages = client.messages() ?: return skipped(store, "Telegram wasn't connected.")
        val picks = titles(store)
        val source = OwnGroupsAlertSource(messages, api, store, picks)
        val posted = deliver(AlertDecider(source, store))
        store.saveAlertCheck(
            AlertCheck(nowSeconds(), picks.size, source.readGroups, source.startedGroups, source.foundCalls, source.trouble),
        )
        if (posted == AlertOutcome.FAILED) return posted
        return if (source.retry != null) AlertOutcome.RETRY else posted
    }

    /** Records why the user's groups weren't read this time. The check still counts as done. */
    private suspend fun skipped(store: NoCapStore, why: String): AlertOutcome {
        store.saveAlertCheck(AlertCheck(at = nowSeconds(), note = why))
        return AlertOutcome.OK
    }

    private fun nowSeconds(): Long = System.currentTimeMillis() / 1000

    private suspend fun titles(store: NoCapStore): List<AlertPick> =
        PickedIds.open(applicationContext).readPicks().map { saved ->
            AlertPick(saved.id, groupTitle(store.report(saved.id)?.report, saved.username))
        }

    private suspend fun deliver(decider: AlertDecider): AlertOutcome {
        val notices = try {
            decider.plan()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            return apiOutcome(e)
        }
        return post(decider, notices)
    }

    private suspend fun post(decider: AlertDecider, notices: List<AlertNotice>): AlertOutcome {
        val posted = ArrayList<AlertNotice>()
        val notifier = AlertNotifier(applicationContext)
        return try {
            for (notice in notices) {
                notifier.show(notice)
                posted += notice
            }
            AlertOutcome.OK
        } catch (_: SecurityException) {
            AlertOutcome.FAILED
        } finally {
            decider.remember(posted)
        }
    }

    private fun resultOf(outcome: AlertOutcome): Result = when (outcome) {
        AlertOutcome.OK -> Result.success()
        AlertOutcome.RETRY -> Result.retry()
        AlertOutcome.FAILED -> Result.failure()
    }

    private fun apiOutcome(error: ApiError): AlertOutcome = when (error) {
        is ApiError.Offline, is ApiError.RateLimited -> AlertOutcome.RETRY
        else -> AlertOutcome.FAILED
    }

    private fun quietOrRetry(error: Throwable?): AlertOutcome = when (error) {
        is ApiError.Offline, is ApiError.RateLimited -> AlertOutcome.RETRY
        else -> AlertOutcome.OK
    }
}

private fun groupTitle(report: GroupReport?, username: String?): String {
    val named = report?.group?.title?.trim().orEmpty()
    if (named.isNotEmpty()) return named
    val handle = username?.trim()?.removePrefix("@").orEmpty()
    if (handle.isNotEmpty()) return handle
    return "Group"
}
