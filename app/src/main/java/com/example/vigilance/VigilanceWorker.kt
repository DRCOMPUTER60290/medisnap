package com.example.vigilance

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class VigilanceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val store = VigilanceStore(applicationContext)
        if (!store.configured || !store.enabled) return@withContext Result.success()
        try {
            val known = store.lastObservedIds()
            val catalog = PrescrireCatalog(applicationContext)
            val previousEdition = catalog.current().edition
            val newEdition = catalog.refresh().edition
            val changed = MedicationVigilanceMatcher.changedEntries(previousEdition, newEdition)
            val meds = AppDatabase.getDatabase(applicationContext).medicationDao().getAllActiveList()
            if (store.enabled && changed.any { entry -> meds.any { entry.possibleMention(it.name) } }) notifyPossibleMention()
            val feed = store.refresh()
            if (feed.sourceStatus == "error" && feed.sources.values.none { it == "ok" }) return@withContext Result.retry()
            if (known != null && store.enabled) {
                if (feed.publications.any { article ->
                    article.id !in known && article.category != "INDEPENDENT_REVIEW" && meds.any { VigilanceMatcher.possibleMention(it.name, article) }
                }) notifyPossibleMention()
            }
            store.markObserved(feed.publications.map { it.id }.toSet())
            if (feed.sourceStatus == "error") Result.retry() else Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun notifyPossibleMention() {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Veille médicamenteuse", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val intent = PendingIntent.getActivity(context, 7301,
            Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(7301, NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("MediSnap Vigilance")
            .setContentText("Une publication pourrait vous concerner. Consultez la veille dans MediSnap.")
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(intent).setAutoCancel(true).build())
    }

    companion object {
        private const val CHANNEL = "vigilance"
        private const val WORK = "vigilance_periodic"
        fun schedule(context: Context, enabled: Boolean) {
            val manager = WorkManager.getInstance(context)
            if (!enabled) {
                manager.cancelUniqueWork(WORK)
                return
            }
            val request = PeriodicWorkRequestBuilder<VigilanceWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            manager.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
