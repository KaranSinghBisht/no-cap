package com.no_cap.alerts

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

private const val UNIQUE_NAME = "sample-live-alerts"

/** The 15-minute Early Birds check. [enable] keeps a run that is already scheduled. */
object AlertSchedule {
    fun enable(context: Context) {
        val request = PeriodicWorkRequestBuilder<AlertWorker>(15, TimeUnit.MINUTES)
            .setConstraints(network())
            .build()
        manager(context).enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        manager(context).cancelUniqueWork(UNIQUE_NAME)
    }

    /** One pass immediately, for a debug build. Does not replace the periodic work. */
    fun checkNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<AlertWorker>().setConstraints(network()).build()
        manager(context).enqueue(request)
    }

    private fun network() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    private fun manager(context: Context) = WorkManager.getInstance(context)
}
