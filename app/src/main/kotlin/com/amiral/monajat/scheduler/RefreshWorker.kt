package com.amiral.monajat.scheduler

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.amiral.monajat.data.Repo
import java.util.concurrent.TimeUnit

/**
 * Safety net that runs about twice a day (and once after boot): re-arms the alarms and, if the cache for the
 * current Jalali year is missing (year rollover, first run, new city), fetches it. Never fails the work item
 * because of a missing network; the next run simply tries again.
 */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        Repo.init(applicationContext)
        Scheduler.rescheduleAll(applicationContext)
        Repo.ensureData(force = false)
        return Result.success()
    }

    companion object {
        fun enqueuePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "monajat_refresh",
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun enqueueNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<RefreshWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "monajat_refresh_now",
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
