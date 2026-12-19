package com.tarek.blocknumber

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Periodic background worker that keeps the offline spam database updated
 * once a day when a network connection is available.
 */
class SpamDbSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {

    override fun doWork(): Result {
        val prefs = Prefs(applicationContext)
        if (!prefs.autoUpdateDb) return Result.success()
        return when (SpamDbUpdater.updateSync(applicationContext, force = false)) {
            is SpamDbUpdater.Result.Updated,
            is SpamDbUpdater.Result.UpToDate -> Result.success()
            is SpamDbUpdater.Result.Failed -> Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "hush_spam_db_daily_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<SpamDbSyncWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }
    }
}
