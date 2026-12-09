package com.no_cap.alerts

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.no_cap.BuildConfig
import com.no_cap.data.api.ApiError
import com.no_cap.data.api.HttpNoCapApi
import com.no_cap.data.store.LocalStore
import com.no_cap.data.store.NoCapStore
import kotlinx.coroutines.CancellationException

/** Polls Early Birds and posts one notification per mint not already alerted. */
class AlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val decider = decider()
        val notices = try {
            decider.plan()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            return outcome(e)
        }
        return post(decider, notices)
    }

    private suspend fun post(decider: AlertDecider, notices: List<AlertNotice>): Result {
        val posted = ArrayList<String>()
        val notifier = AlertNotifier(applicationContext)
        val result = try {
            for (notice in notices) {
                notifier.show(notice)
                posted += notice.mint
            }
            Result.success()
        } catch (_: SecurityException) {
            Result.failure()
        } finally {
            decider.remember(posted)
        }
        return result
    }

    private fun decider(): AlertDecider {
        val store = NoCapStore(LocalStore.open(applicationContext))
        val api = HttpNoCapApi(BuildConfig.API_BASE)
        return AlertDecider(SampleAlertSource(api), store)
    }

    private fun outcome(error: ApiError): Result = when (error) {
        is ApiError.Offline, is ApiError.RateLimited -> Result.retry()
        else -> Result.failure()
    }
}
