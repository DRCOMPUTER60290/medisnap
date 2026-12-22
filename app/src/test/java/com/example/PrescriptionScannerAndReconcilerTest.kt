package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.api.PrescriptionMedicationItem
import com.example.data.api.PrescriptionScannerService
import com.example.data.local.AppDatabase
import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.data.repository.MedicationRepository
import com.example.data.repository.PrescriptionAction
import com.example.data.repository.PrescriptionApplySummary
import com.example.data.repository.PrescriptionReconciler
import com.example.ui.screens.AiScanScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class PrescriptionScannerAndReconcilerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var repository: MedicationRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MedicationRepository(db.medicationDao(), db.medicationLogDao(), db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `normalizeTimesOfDay converts French slot words and sorts HH MM`() {
        assertEquals("08:00,12:00,20:00", PrescriptionScannerService.normalizeTimesOfDay("soir, matin, midi"))
        assertEquals("08:00,16:00,22:00", PrescriptionScannerService.normalizeTimesOfDay("8:00; après-midi / coucher"))
        assertEquals("08:00", PrescriptionScannerService.normalizeTimesOfDay(""))
    }

    @Test
    fun `parsePrescriptionJson extracts items and computes stock when missing`() {
        val json = """
            {
              "prescriberName": "Dr Claire Martin",
              "prescriptionDate": "19/12/2026",
              "summary": "2 médicaments",
              "medications": [
                {
                  "name": "Amoxicilline",
                  "activeIngredient": "Amoxicilline",
                  "dosage": "1 g",
                  "form": "Comprimé",
                  "instructions": "1 matin et soir pendant 7 jours",
                  "timesOfDay": "matin,soir",
                  "durationDays": 7
                }
              ]
            }
        """.trimIndent()

        val result = PrescriptionScannerService.parsePrescriptionJson(json, "Gemini 4 Hydrogen")
        assertNull(result.errorMessage)
        assertTrue(result.isAiVerified)
        assertEquals("Dr Claire Martin", result.prescriberName)
        assertEquals(1, result.items.size)
        assertEquals("08:00,20:00", result.items[0].timesOfDay)
        assertEquals(14, result.items[0].stockQuantity)
    }

    @Test
    fun `reconciler detects updates, additions, unchanged and keeps missing meds unchecked`() {
        val existing = listOf(
            Medication(id = 1, name = "Doliprane", dosage = "500 mg", form = "Comprimé", cisCode = "60234100", timesOfDay = "08:00,20:00", instructions = "En cas de douleur"),
            Medication(id = 2, name = "Amoxicilline", dosage = "500 mg", form = "Gélule", cisCode = "64728192", timesOfDay = "08:00,13:00,20:00", instructions = "Au début des repas"),
            Medication(id = 3, name = "Kardegic", dosage = "75 mg", form = "Sachet", cisCode = "66418912", timesOfDay = "12:00", instructions = "À midi")
        )
        val incoming = listOf(
            PrescriptionMedicationItem(id = "i1", name = "Doliprane", dosage = "1000 mg", form = "Comprimé", cisCode = "60234100", timesOfDay = "08:00,12:00,20:00", instructions = "En cas de douleur"),
            PrescriptionMedicationItem(id = "i2", name = "Amoxicilline", dosage = "500 mg", form = "Gélule", cisCode = "64728192", timesOfDay = "08:00,13:00,20:00", instructions = "Au début des repas"),
            PrescriptionMedicationItem(id = "i3", name = "Spasfon", dosage = "80 mg", form = "Comprimé", cisCode = "68230150", timesOfDay = "08:00,20:00", instructions = "Si spasmes")
        )

        val proposals = PrescriptionReconciler.buildProposals(incoming, existing)
        assertEquals(4, proposals.size)

        val doliprane = proposals.first { it.item.name == "Doliprane" }
        assertEquals(PrescriptionAction.UPDATE_EXISTING, doliprane.action)
        assertTrue(doliprane.selected)
        assertTrue(doliprane.diffLines.any { it.contains("Dosage") })
        assertTrue(doliprane.diffLines.any { it.contains("Horaires") })

        val amox = proposals.first { it.item.name == "Amoxicilline" }
        assertEquals(PrescriptionAction.UNCHANGED, amox.action)
        assertFalse(amox.selected)

        val spasfon = proposals.first { it.item.name == "Spasfon" }
        assertEquals(PrescriptionAction.ADD_NEW, spasfon.action)
        assertTrue(spasfon.selected)

        val kardegic = proposals.first { it.item.name == "Kardegic" }
        assertEquals(PrescriptionAction.SUGGEST_ARCHIVE, kardegic.action)
        assertFalse(kardegic.selected)
    }

    @Test
    fun `applyPrescriptionChanges updates pending logs, archives stopped meds, and preserves TAKEN history`() = runBlocking {
        val today = System.currentTimeMillis() / (1000 * 60 * 60 * 24)
        val doliId = db.medicationDao().insertMedication(
            Medication(name = "Doliprane", dosage = "500 mg", form = "Comprimé", timesOfDay = "08:00,16:00")
        ).toInt()
        val kardId = db.medicationDao().insertMedication(
            Medication(name = "Kardegic", dosage = "75 mg", form = "Sachet", timesOfDay = "12:00")
        ).toInt()

        // Existing logs: one TAKEN (must never be lost!), two PENDING
        db.medicationLogDao().insertLog(
            MedicationLog(medicationId = doliId, medicationName = "Doliprane", dosage = "500 mg", timeSlot = "08:00", scheduledDateEpochDay = today, scheduledTimeMs = 1L, status = "TAKEN", takenTimeMs = 2L)
        )
        db.medicationLogDao().insertLog(
            MedicationLog(medicationId = doliId, medicationName = "Doliprane", dosage = "500 mg", timeSlot = "16:00", scheduledDateEpochDay = today, scheduledTimeMs = 3L, status = "PENDING")
        )
        db.medicationLogDao().insertLog(
            MedicationLog(medicationId = kardId, medicationName = "Kardegic", dosage = "75 mg", timeSlot = "12:00", scheduledDateEpochDay = today, scheduledTimeMs = 4L, status = "PENDING")
        )

        val summary = repository.applyPrescriptionChanges(
            additions = listOf(Medication(name = "Spasfon", dosage = "80 mg", form = "Comprimé", timesOfDay = "20:00")),
            updates = listOf(Medication(id = doliId, name = "Doliprane", dosage = "1000 mg", form = "Comprimé", timesOfDay = "08:00,20:00")),
            archiveIds = listOf(kardId)
        )

        assertEquals(1, summary.addedCount)
        assertEquals(1, summary.updatedCount)
        assertEquals(1, summary.archivedCount)

        val activeMeds = db.medicationDao().getAllActiveList()
        assertEquals(2, activeMeds.size)
        assertTrue(activeMeds.any { it.name == "Doliprane" && it.dosage == "1000 mg" && it.timesOfDay == "08:00,20:00" })
        assertTrue(activeMeds.any { it.name == "Spasfon" })
        assertFalse(activeMeds.any { it.name == "Kardegic" })

        val todayLogs = db.medicationLogDao().getLogsForDay(today).first()
        // Doliprane 08:00 TAKEN preserved, 16:00 PENDING removed, 20:00 PENDING added; Kardegic 12:00 PENDING removed; Spasfon 20:00 PENDING added
        assertTrue(todayLogs.any { it.medicationId == doliId && it.timeSlot == "08:00" && it.status == "TAKEN" })
        assertFalse(todayLogs.any { it.medicationId == doliId && it.timeSlot == "16:00" })
        assertTrue(todayLogs.any { it.medicationId == doliId && it.timeSlot == "20:00" && it.dosage == "1000 mg" && it.status == "PENDING" })
        assertFalse(todayLogs.any { it.medicationId == kardId })
        assertTrue(todayLogs.any { it.medicationName == "Spasfon" && it.timeSlot == "20:00" && it.status == "PENDING" })
    }

    @Test
    fun `prescription scan mode demo reconciles meds and applies updates after confirmation`() {
        val existingMeds = listOf(
            Medication(id = 10, name = "Doliprane", dosage = "500 mg", form = "Comprimé", cisCode = "60234100", timesOfDay = "08:00,20:00"),
            Medication(id = 20, name = "Kardegic", dosage = "75 mg", form = "Sachet", cisCode = "66418912", timesOfDay = "12:00")
        )
        var capturedAdditions: List<Medication>? = null
        var capturedUpdates: List<Medication>? = null
        var capturedArchiveIds: List<Int>? = null

        composeTestRule.setContent {
            MyApplicationTheme {
                AiScanScreen(
                    onAddMedication = { _, _, _, _, _, _, _ -> },
                    existingMedications = existingMeds,
                    onApplyPrescriptionPlan = { additions, updates, archiveIds ->
                        capturedAdditions = additions
                        capturedUpdates = updates
                        capturedArchiveIds = archiveIds
                        PrescriptionApplySummary(additions.size, updates.size, archiveIds.size)
                    }
                )
            }
        }

        composeTestRule.onNodeWithTag("scan_mode_prescription").performClick()
        composeTestRule.onNodeWithTag("rx_demo_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("rx_result_header_card").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("rx_result_header_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("scan_list")
            .performScrollToNode(hasTestTag("rx_proposal_card_demo_doliprane"))
        composeTestRule.onNodeWithTag("rx_proposal_card_demo_doliprane").assertIsDisplayed()

        // Scroll to the apply button inside the LazyColumn and trigger confirmation
        composeTestRule.onNodeWithTag("scan_list")
            .performScrollToNode(hasTestTag("rx_apply_button"))
        composeTestRule.onNodeWithTag("rx_apply_button").performClick()
        composeTestRule.onNodeWithTag("rx_confirm_apply_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            capturedAdditions != null
        }

        assertNotNull(capturedUpdates)
        assertEquals(2, capturedAdditions!!.size) // Amoxicilline + Spasfon are new
        assertEquals(1, capturedUpdates!!.size) // Doliprane updated from 500mg to 1000mg
        assertEquals("1000 mg", capturedUpdates!![0].dosage)
        assertEquals(0, capturedArchiveIds!!.size) // Kardegic unchecked by default
    }
}
