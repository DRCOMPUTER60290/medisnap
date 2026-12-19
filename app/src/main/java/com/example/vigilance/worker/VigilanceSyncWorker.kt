package com.example.vigilance.worker

import android.content.Context
import android.os.PowerManager
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.vigilance.data.VigilancePreferences
import com.example.vigilance.data.VigilanceRepository
import com.example.vigilance.notification.VigilanceNotificationManager
import java.util.concurrent.TimeUnit

class VigilanceSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = VigilancePreferences(applicationContext)
        val settings = prefs.current()
        if (!settings.globalWatchEnabled) {
            return Result.success()
        }

        if (settings.batterySaverRespect) {
            val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isPowerSaveMode == true && runAttemptCount == 0) {
                return Result.retry()
            }
        }

        return try {
            val repo = VigilanceRepository(applicationContext)
            val summary = repo.runFullSyncAndMatch(syncCloud = true)
            for ((alert, match) in summary.newlyMatchedAlerts) {
                val sent = VigilanceNotificationManager.dispatchAlertNotification(
                    context = applicationContext,
                    alert = alert,
                    match = match,
                    settings = settings
                )
                if (sent) {
                    repo.markMatchAsNotified(match.matchKey)
                }
            }
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "medisnap_vigilance_periodic_sync"
        private const val IMMEDIATE_WORK_NAME = "medisnap_vigilance_immediate_sync"

        fun schedulePeriodic(context: Context) {
            val prefs = VigilancePreferences(context).current()
            val workManager = WorkManager.getInstance(context.applicationContext)
            if (!prefs.globalWatchEnabled) {
                workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
                return
            }

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(
                    if (prefs.wifiOnlySync) NetworkType.UNMETERED else NetworkType.CONNECTED
                )
                .setRequiresBatteryNotLow(prefs.batterySaverRespect)
                .build()

            val intervalHours = prefs.checkIntervalHours.toLong().coerceIn(1L, 24L)
            val request = PeriodicWorkRequestBuilder<VigilanceSyncWorker>(
                intervalHours,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()

            workManager.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun enqueueImmediateSync(context: Context) {
            val request = OneTimeWorkRequestBuilder<VigilanceSyncWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
