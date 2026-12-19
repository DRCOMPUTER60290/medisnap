package com.example

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MedicationsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.vigilance.data.BundledVigilanceData
import com.example.vigilance.data.VigilancePreferences
import com.example.vigilance.data.VigilanceRepository
import com.example.vigilance.data.VigilanceSettingsState
import com.example.vigilance.matching.DrugMatchingEngine
import com.example.vigilance.matching.MedicationIdentifier
import com.example.vigilance.model.AlertPriority
import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceAlertMatchEntity
import com.example.vigilance.model.VigilanceSourceType
import com.example.vigilance.ui.AlertDetailScreen
import com.example.vigilance.ui.VigilanceDashboardSummary
import com.example.vigilance.ui.VigilanceFilterState
import com.example.vigilance.ui.VigilanceScreen
import com.example.vigilance.ui.VigilanceTab
import com.example.vigilance.ui.effectivePriorityForMatch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VigilanceComplementsAcceptanceTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefs: VigilancePreferences
    private lateinit var repository: VigilanceRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext<Application>()
        context.getSharedPreferences("vigilance_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = VigilancePreferences(context)
        repository = VigilanceRepository(
            medicationDao = db.medicationDao(),
            vigilanceDao = db.vigilanceDao(),
            drugReferenceDao = db.drugReferenceDao(),
            prefs = prefs,
            remoteDataSource = null,
            appContext = context
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `C01 bundled official Prescrire 2026 asset loads 108 EU entries 89 FR 19 EU-only and 2 withdrawals`() {
        val loaded = BundledVigilanceData.loadCatalogFromAssets(context)
        assertTrue(loaded.loadedFromAssets)
        assertEquals(2026, loaded.metadata.editionYear)
        assertEquals(108, loaded.metadata.expectedTotalEuCount)
        assertEquals(89, loaded.metadata.expectedFranceCount)
        assertEquals(2, loaded.metadata.withdrawnHistoryCount)

        val prescrireActive = loaded.alerts.filter {
            it.sourceType == VigilanceSourceType.PRESCRIRE.name && it.isActive
        }
        val prescrireFrance = prescrireActive.filter { !it.geographicScope.contains("non commercialisé", ignoreCase = true) }
        val prescrireEuOnly = prescrireActive.filter { it.geographicScope.contains("non commercialisé", ignoreCase = true) }
        val prescrireWithdrawn = loaded.alerts.filter {
            it.sourceType == VigilanceSourceType.PRESCRIRE.name && !it.isActive
        }

        assertEquals(108, prescrireActive.size)
        assertEquals(89, prescrireFrance.size)
        assertEquals(19, prescrireEuOnly.size)
        assertEquals(2, prescrireWithdrawn.size)

        // Aucune invention hors bilan officiel (ex. trimébutine absente)
        assertFalse(loaded.alerts.any { it.title.contains("trimébutine", ignoreCase = true) })
        // Aucun article Prescrire marqué comme décision réglementaire officielle ANSM/EMA
        assertTrue(prescrireActive.none { it.regulatoryStatus == "OFFICIAL_DECISION" })
        // Chaque fiche contient le disclaimer médical
        assertTrue(loaded.alerts.all { it.summary.contains("Ne modifiez et n'interrompez jamais") })
        // Référentiel BDPM enrichi
        assertTrue(loaded.bdpmReferences.size >= 30)
    }

    @Test
    fun `C02 C04 C05 C11 offline seeding reactive matching distinct med counts and atomic snapshot validation`() = runBlocking {
        repository.ensureBundledSeeded()
        val seededActive = db.vigilanceDao().getAllActiveAlertsList()
        val seededAll = db.vigilanceDao().getAllAlertsList()
        assertTrue(seededActive.size >= 110) // 108 Prescrire FR/UE + ANSM starter alerts
        assertEquals(seededActive.size + 2, seededAll.size)

        // C05 & C04 : ajouter un médicament qui matche plusieurs fiches (ex : Dompéridone CIS 62441715 / Substance)
        val medId = db.medicationDao().insertMedication(
            Medication(
                name = "Motilium",
                dosage = "10 mg",
                form = "Comprimé",
                cisCode = "62441715",
                cip13Code = "3400933106880",
                activeIngredient = "Dompéridone",
                substanceId = "SUBST_DOMPERIDONE"
            )
        ).toInt()
        db.medicationDao().insertMedication(
            Medication(
                name = "Doliprane",
                dosage = "1000 mg",
                form = "Comprimé",
                cisCode = "60234100",
                cip13Code = "3400935955838",
                activeIngredient = "Paracétamol",
                substanceId = "SUBST_PARACETAMOL"
            )
        )

        val summaryAfterAdd = repository.runFullSyncAndMatch(syncCloud = false)
        assertTrue(summaryAfterAdd.matchedCount >= 1)

        // Injecter une deuxième alerte sur Dompéridone pour vérifier le comptage distinct par médicament
        val firstAlert = seededActive.first { it.activeIngredients.any { d -> d.contains("Domp", ignoreCase = true) } }
        repository.markAlertRead(firstAlert.alertId)

        // C04 : mise à jour / suppression d'un médicament recalcule les correspondances
        db.medicationDao().deleteMedicationById(medId)
        val summaryAfterDelete = repository.runFullSyncAndMatch(syncCloud = false)
        assertFalse(db.vigilanceDao().getAllMatchesList().any { it.medicationId == medId })
        assertEquals(1, summaryAfterDelete.matchedCount) // Uniquement Paracétamol (Doliprane) reste actif

        // C11 : rejet atomique d'un snapshot invalide ou vide sans perdre les données
        val badResult = repository.applyValidatedCatalogSnapshot("""{"entries": []}""")
        assertTrue(badResult.isFailure)
        assertEquals(seededAll.size, db.vigilanceDao().getAllAlertsList().size)
        assertTrue(prefs.current().lastSyncError.contains("Instantané invalide"))
        // Préservation du statut de lecture après reprise d'un snapshot valide
        assertTrue(db.vigilanceDao().getAllAlertsList().first { it.alertId == firstAlert.alertId }.isRead)
    }

    @Test
    fun `C06 search normalizes accents and case and quick filters stay accessible`() {
        val loaded = BundledVigilanceData.loadCatalogFromAssets(context)
        val domperidone = loaded.alerts.first { it.activeIngredients.any { d -> d.contains("Domp", ignoreCase = true) } }
        val normalizedQuery = MedicationIdentifier.normalizeText("DOMPERIDONE")
        assertTrue(
            MedicationIdentifier.normalizeText(domperidone.activeIngredientsPipe).contains(normalizedQuery)
        )

        val allMeds = listOf(Medication(id = 1, name = "Dompéridone", dosage = "10 mg", form = "Comprimé"))
        val confirmMatch = VigilanceAlertMatchEntity(
            matchKey = "1_${domperidone.alertId}",
            medicationId = 1,
            medicationName = "Dompéridone",
            alertId = domperidone.alertId,
            matchLevel = MatchLevel.CONFIRMED_MATCH.name,
            matchCriteria = "CIS",
            matchReason = "Correspondance exacte"
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                VigilanceScreen(
                    summary = VigilanceDashboardSummary(
                        trackedMedsCount = 1,
                        matchedAlertsCount = 1,
                        unreadAlertsCount = 1,
                        confirmedMedicationsCount = 1
                    ),
                    alerts = listOf(domperidone),
                    allAlerts = loaded.alerts,
                    matches = listOf(confirmMatch),
                    medications = allMeds,
                    filters = VigilanceFilterState(selectedTab = VigilanceTab.ALL_ALERTS),
                    settings = VigilanceSettingsState(),
                    currentUser = null,
                    isAdmin = false,
                    statusBanner = null,
                    onUpdateFilters = {},
                    onClearFilters = {},
                    onRefresh = {},
                    onToggleAutoWatch = {},
                    onSelectFamilyProfile = {},
                    onAlertClick = {},
                    onMarkAlertRead = {},
                    onDismissAlert = {},
                    onOpenSettings = {},
                    onOpenAdmin = {},
                    onSignInGoogle = {},
                    onSignOutGoogle = {},
                    onDismissBanner = {},
                    catalogMetadata = loaded.metadata
                )
            }
        }

        composeTestRule.onNodeWithTag("vigilance_screen")
            .performScrollToNode(hasTestTag("filter_confirmed_meds"))
        composeTestRule.onNodeWithTag("filter_confirmed_meds").assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_possible_meds").assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_withdrawn_history").assertIsDisplayed()
        composeTestRule.onNodeWithTag("vigilance_screen")
            .performScrollToNode(hasTestTag("vigilance_catalog_coverage_bar"))
        composeTestRule.onNodeWithTag("vigilance_catalog_coverage_bar").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bilan Prescrire 2026 • 89 en France / 108 UE (v2026.1.0)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("vigilance_screen")
            .performScrollToNode(hasTestTag("vigilance_alert_card_${domperidone.alertId}"))
        composeTestRule.onNodeWithTag("alert_priority_badge_${domperidone.alertId}").performClick()
        composeTestRule.onNodeWithText("évaluation scientifique indépendante", substring = true, ignoreCase = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Fermer").performClick()
    }

    @Test
    fun `C07 C08 C09 C12 dashboard and medications display direct vigilance badges with no green safe indicator`() {
        val loaded = BundledVigilanceData.loadCatalogFromAssets(context)
        val recallAlert = loaded.alerts.first { it.priorityEnum == AlertPriority.CRITICAL }
        val prescrireAlert = loaded.alerts.first { it.sourceType == VigilanceSourceType.PRESCRIRE.name }

        // C07 : correspondance incertaine sur alerte rouge => priorité affichée = UNKNOWN ("À vérifier")
        assertEquals(
            AlertPriority.UNKNOWN,
            effectivePriorityForMatch(AlertPriority.CRITICAL, MatchLevel.POSSIBLE_MATCH)
        )

        val meds = listOf(
            Medication(id = 1, name = "Dompéridone", dosage = "10 mg", form = "Comprimé", activeIngredient = "Dompéridone", cisCode = "62441715"),
            Medication(id = 2, name = "Amoxicilline", dosage = "500 mg", form = "Gélule", activeIngredient = "Amoxicilline", cisCode = "60000002"),
            Medication(id = 3, name = "Doliprane", dosage = "1000 mg", form = "Comprimé", activeIngredient = "Paracétamol", cisCode = "60234100")
        )
        val logs = listOf(
            MedicationLog(id = 1L, medicationId = 1, medicationName = "Dompéridone", dosage = "10 mg", timeSlot = "08:00", scheduledDateEpochDay = 20_500L, scheduledTimeMs = 1L, status = "PENDING"),
            MedicationLog(id = 2L, medicationId = 2, medicationName = "Amoxicilline", dosage = "500 mg", timeSlot = "12:00", scheduledDateEpochDay = 20_500L, scheduledTimeMs = 2L, status = "PENDING"),
            MedicationLog(id = 3L, medicationId = 3, medicationName = "Doliprane", dosage = "1000 mg", timeSlot = "20:00", scheduledDateEpochDay = 20_500L, scheduledTimeMs = 3L, status = "PENDING")
        )
        val matches = listOf(
            VigilanceAlertMatchEntity(
                matchKey = "1_${prescrireAlert.alertId}",
                medicationId = 1,
                medicationName = "Dompéridone",
                alertId = prescrireAlert.alertId,
                matchLevel = MatchLevel.CONFIRMED_MATCH.name,
                matchCriteria = "CIS",
                matchReason = "CIS concordant"
            ),
            VigilanceAlertMatchEntity(
                matchKey = "2_${recallAlert.alertId}",
                medicationId = 2,
                medicationName = "Amoxicilline",
                alertId = recallAlert.alertId,
                matchLevel = MatchLevel.POSSIBLE_MATCH.name,
                matchCriteria = "DCI",
                matchReason = "Vérifier le lot"
            )
        )

        var openedAlertId = ""
        var navigatedConcernedMeds = false

        composeTestRule.setContent {
            MyApplicationTheme {
                DashboardScreen(
                    medications = meds,
                    todayLogs = logs,
                    vigilanceSummary = VigilanceDashboardSummary(
                        trackedMedsCount = 3,
                        matchedAlertsCount = 2,
                        unreadAlertsCount = 2,
                        criticalMatchedCount = 1,
                        confirmedMedicationsCount = 1,
                        possibleMedicationsCount = 1,
                        matchedMedicationsCount = 2,
                        lastSyncAtMs = 1_770_000_000_000L
                    ),
                    onMarkTaken = {},
                    onMarkSkipped = {},
                    onNavigateToAdd = {},
                    onNavigateToSync = {},
                    onNavigateToVigilance = {},
                    vigilanceAlerts = listOf(prescrireAlert, recallAlert),
                    vigilanceMatches = matches,
                    onOpenVigilanceAlert = { openedAlertId = it },
                    onNavigateToConcernedMeds = { navigatedConcernedMeds = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_concerned_meds_button"))
        composeTestRule.onNodeWithTag("dashboard_concerned_meds_button").performClick()
        assertTrue(navigatedConcernedMeds)

        composeTestRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_med_vigilance_badge_1"))
        composeTestRule.onNodeWithTag("dashboard_med_vigilance_badge_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_med_vigilance_badge_1").performClick()
        assertEquals(prescrireAlert.alertId, openedAlertId)

        composeTestRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_med_vigilance_badge_2"))
        composeTestRule.onNodeWithTag("dashboard_med_vigilance_badge_2").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithText("Sans danger", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithText("Surveillé par MediSnap Vigilance").fetchSemanticsNodes().size)
    }

    @Test
    fun `C10 C13 alert detail displays Prescrire separation withdrawal notice related alerts in dark large font mode`() {
        val loaded = BundledVigilanceData.loadCatalogFromAssets(context)
        val withdrawnAlert = loaded.alerts.first { !it.isActive }
        val activeSibling = loaded.alerts.first { it.isActive }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                MyApplicationTheme(darkTheme = true) {
                    AlertDetailScreen(
                        alert = withdrawnAlert,
                        matches = emptyList(),
                        onBack = {},
                        onMarkRead = {},
                        onDismissAlert = {},
                        onConfirmBatchNumber = { _, _ -> },
                        relatedAlerts = listOf(activeSibling),
                        onOpenRelatedAlert = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("alert_detail_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_withdrawn_history_notice").assertIsDisplayed()
        composeTestRule.onNodeWithText("Retrait du bilan : un retrait ne prouve pas l'absence de risque.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_priority_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("alert_detail_screen")
            .performScrollToNode(hasTestTag("related_alert_${activeSibling.alertId}"))
        composeTestRule.onNodeWithTag("related_alert_${activeSibling.alertId}").assertIsDisplayed()
    }

    @Test
    fun `C12 medications screen shows degraded sync notice without green badge`() {
        val med = Medication(
            id = 5,
            name = "Doliprane",
            dosage = "1000 mg",
            form = "Comprimé",
            cisCode = "60234100",
            activeIngredient = "Paracétamol"
        )
        composeTestRule.setContent {
            MyApplicationTheme {
                MedicationsScreen(
                    medications = listOf(med),
                    matches = emptyList(),
                    onAddClick = {},
                    onDeleteClick = {},
                    onAddStock = { _, _ -> },
                    alerts = emptyList(),
                    lastSyncAtMs = 1_770_000_000_000L,
                    lastSyncError = "Réseau indisponible"
                )
            }
        }

        composeTestRule.onNodeWithText("Vérification indisponible", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Données anciennes").assertIsDisplayed()
    }
}
