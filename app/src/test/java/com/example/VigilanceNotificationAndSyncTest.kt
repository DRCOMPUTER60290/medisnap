package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Medication
import com.example.vigilance.data.VigilancePreferences
import com.example.vigilance.data.VigilanceRepository
import com.example.vigilance.data.VigilanceSettingsState
import com.example.vigilance.model.AlertCategory
import com.example.vigilance.model.AlertPriority
import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceAlertMatchEntity
import com.example.vigilance.notification.VigilanceNotificationManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VigilanceNotificationAndSyncTest {

    @Test
    fun `respects category opt-out, dedup notified flag, and quiet hours while allowing critical alerts`() {
        val criticalAlert = VigilanceAlertEntity(
            alertId = "a_crit",
            sourceId = "ansm_fr",
            sourceName = "ANSM",
            sourceType = "ANSM",
            sourceUrl = "https://ansm.sante.fr",
            sourceDocumentId = "doc1",
            sourcePublicationDate = 1000L,
            sourceUpdateDate = 1000L,
            fetchedAt = 1000L,
            title = "Rappel urgent",
            originalTitle = "Rappel urgent",
            summary = "Résumé",
            category = AlertCategory.OFFICIAL_RECALL.name,
            priority = AlertPriority.CRITICAL.name,
            regulatoryStatus = "OFFICIAL_DECISION",
            contentHash = "h1"
        )
        val infoAlert = criticalAlert.copy(
            alertId = "a_info",
            category = AlertCategory.SAFETY_WARNING.name,
            priority = AlertPriority.WARNING.name
        )
        val match = VigilanceAlertMatchEntity(
            matchKey = "1_a_crit",
            medicationId = 1,
            medicationName = "Doliprane",
            alertId = "a_crit",
            matchLevel = MatchLevel.CONFIRMED_MATCH.name,
            matchCriteria = "CIS",
            matchReason = "Exact"
        )

        val nightCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 30)
        }
        val dayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 0)
        }

        val defaultSettings = VigilanceSettingsState(quietHoursEnabled = true)
        assertFalse(VigilanceNotificationManager.shouldNotify(infoAlert, match, defaultSettings, nightCal))
        assertTrue(VigilanceNotificationManager.shouldNotify(criticalAlert, match, defaultSettings, nightCal))
        assertTrue(VigilanceNotificationManager.shouldNotify(infoAlert, match, defaultSettings, dayCal))
        assertFalse(VigilanceNotificationManager.shouldNotify(criticalAlert, match.copy(notified = true), defaultSettings, dayCal))
        assertFalse(VigilanceNotificationManager.shouldNotify(infoAlert, match, defaultSettings.copy(notifySafetyAlerts = false), dayCal))
    }

    @Test
    fun `offline local sync seeds BDPM and matches active medication without network`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = VigilancePreferences(context)
        val repo = VigilanceRepository(
            medicationDao = db.medicationDao(),
            vigilanceDao = db.vigilanceDao(),
            drugReferenceDao = db.drugReferenceDao(),
            prefs = prefs,
            remoteDataSource = null
        )

        db.medicationDao().insertMedication(
            Medication(
                name = "Motilium",
                dosage = "10 mg",
                form = "Comprimé"
            )
        )

        val summary = repo.runFullSyncAndMatch(syncCloud = false)
        assertTrue(summary.totalAlerts >= 5)
        assertTrue(summary.matchedCount >= 1)
        assertTrue(summary.newlyMatchedAlerts.any { it.first.alertId == "prescrire_2026_domperidone" })
        db.close()
    }
}
