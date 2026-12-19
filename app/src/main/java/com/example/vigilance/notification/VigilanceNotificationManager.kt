package com.example.vigilance.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.vigilance.data.VigilanceSettingsState
import com.example.vigilance.model.AlertCategory
import com.example.vigilance.model.AlertPriority
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceAlertMatchEntity
import java.util.Calendar

object VigilanceNotificationManager {

    const val CHANNEL_CRITICAL_RECALL = "vigilance_critical_recall"
    const val CHANNEL_SAFETY_WARNING = "vigilance_safety_warning"
    const val CHANNEL_SUPPLY_TENSION = "vigilance_supply_tension"
    const val CHANNEL_PRESCRIRE_AVOID = "vigilance_prescrire_avoid"
    const val CHANNEL_SCIENTIFIC_SIGNAL = "vigilance_scientific_signal"
    const val CHANNEL_BATCH_VERIFY = "vigilance_batch_verify"

    private const val GROUP_KEY = "com.example.vigilance.ALERT_GROUP"
    private const val SUMMARY_ID = 79000

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(
                CHANNEL_CRITICAL_RECALL,
                "Rappels et retraits critiques",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Rappels de lots et suspensions officielles de médicaments" },
            NotificationChannel(
                CHANNEL_SAFETY_WARNING,
                "Alertes de sécurité et posologie",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Contre-indications, grossesse et sécurité d'emploi ANSM/EMA" },
            NotificationChannel(
                CHANNEL_SUPPLY_TENSION,
                "Ruptures et tensions d'approvisionnement",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Disponibilité des médicaments en pharmacie" },
            NotificationChannel(
                CHANNEL_PRESCRIRE_AVOID,
                "Revue Prescrire — Médicaments à écarter",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Informations scientifiques indépendantes Prescrire" },
            NotificationChannel(
                CHANNEL_SCIENTIFIC_SIGNAL,
                "Signaux scientifiques et publications",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Signaux de pharmacovigilance issus de la littérature" },
            NotificationChannel(
                CHANNEL_BATCH_VERIFY,
                "Vérification de numéro de lot",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Demande de vérification du lot sur votre boîte" }
        )
        manager.createNotificationChannels(channels)
    }

    fun channelFor(alert: VigilanceAlertEntity, match: VigilanceAlertMatchEntity): String = when {
        match.requiresBatchVerification -> CHANNEL_BATCH_VERIFY
        alert.priorityEnum == AlertPriority.CRITICAL -> CHANNEL_CRITICAL_RECALL
        alert.categoryEnum == AlertCategory.DRUG_AVOID -> CHANNEL_PRESCRIRE_AVOID
        alert.categoryEnum == AlertCategory.STOCK_SHORTAGE ||
            alert.categoryEnum == AlertCategory.SUPPLY_TENSION -> CHANNEL_SUPPLY_TENSION
        alert.categoryEnum == AlertCategory.SCIENTIFIC_PUBLICATION ||
            alert.categoryEnum == AlertCategory.PHARMACOVIGILANCE_SIGNAL -> CHANNEL_SCIENTIFIC_SIGNAL
        else -> CHANNEL_SAFETY_WARNING
    }

    fun shouldNotify(
        alert: VigilanceAlertEntity,
        match: VigilanceAlertMatchEntity,
        settings: VigilanceSettingsState,
        calendar: Calendar = Calendar.getInstance()
    ): Boolean {
        if (!settings.globalWatchEnabled || match.notified) return false

        val categoryEnabled = when (alert.categoryEnum) {
            AlertCategory.OFFICIAL_RECALL,
            AlertCategory.WITHDRAWAL_SUSPENSION -> settings.notifyCriticalRecalls
            AlertCategory.STOCK_SHORTAGE,
            AlertCategory.SUPPLY_TENSION -> settings.notifySupplyShortages
            AlertCategory.DRUG_AVOID -> settings.notifyPrescrireAvoid
            AlertCategory.SCIENTIFIC_PUBLICATION,
            AlertCategory.PHARMACOVIGILANCE_SIGNAL -> settings.notifyScientificSignals
            else -> settings.notifySafetyAlerts
        }
        if (!categoryEnabled) return false

        // Les rappels critiques peuvent passer les heures calmes ; les autres alertes respectent le mode silencieux
        if (settings.quietHoursEnabled && alert.priorityEnum != AlertPriority.CRITICAL) {
            if (isInsideQuietHours(calendar, settings.quietHoursStart, settings.quietHoursEnd)) {
                return false
            }
        }
        return true
    }

    internal fun isInsideQuietHours(cal: Calendar, startHHmm: String, endHHmm: String): Boolean {
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val start = parseHHmm(startHHmm) ?: (22 * 60)
        val end = parseHHmm(endHHmm) ?: (7 * 60 + 30)
        return if (start <= end) {
            nowMinutes in start..end
        } else {
            nowMinutes >= start || nowMinutes <= end
        }
    }

    private fun parseHHmm(raw: String): Int? {
        val parts = raw.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    fun dispatchAlertNotification(
        context: Context,
        alert: VigilanceAlertEntity,
        match: VigilanceAlertMatchEntity,
        settings: VigilanceSettingsState
    ): Boolean {
        if (!shouldNotify(alert, match, settings)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }

        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = channelFor(alert, match)

        val deepLinkIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("medisnap://vigilance/alert/${alert.alertId}"),
            context,
            MainActivity::class.java
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            alert.alertId.hashCode(),
            deepLinkIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lockscreenPlaceholder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("MediSnap Vigilance")
            .setContentText("Nouvelle information de veille médicamenteuse disponible.")
            .build()

        val title = if (match.requiresBatchVerification) {
            "Vérifiez votre boîte : ${match.medicationName}"
        } else {
            "${alert.priorityEnum.labelFr} — ${match.medicationName}"
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(alert.title)
            .setStyle(NotificationCompat.BigTextStyle().bigText("${alert.title}\n${match.matchReason}"))
            .setPriority(
                if (alert.priorityEnum == AlertPriority.CRITICAL) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setVisibility(
                if (settings.lockscreenPrivateNotifications) NotificationCompat.VISIBILITY_PRIVATE
                else NotificationCompat.VISIBILITY_PUBLIC
            )
            .setPublicVersion(lockscreenPlaceholder)
            .setGroup(GROUP_KEY)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(match.matchKey.hashCode(), notification)

        val summary = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("MediSnap Vigilance")
            .setContentText("Nouvelles informations sur vos traitements")
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .build()

        manager.notify(SUMMARY_ID, summary)
        return true
    }
}
