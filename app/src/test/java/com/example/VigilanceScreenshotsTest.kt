package com.example

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MedicationsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.vigilance.data.BundledVigilanceData
import com.example.vigilance.data.VigilanceSettingsState
import com.example.vigilance.model.AlertPriority
import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.VigilanceAlertMatchEntity
import com.example.vigilance.model.VigilanceSourceType
import com.example.vigilance.ui.AlertDetailScreen
import com.example.vigilance.ui.VigilanceDashboardSummary
import com.example.vigilance.ui.VigilanceFilterState
import com.example.vigilance.ui.VigilanceScreen
import com.example.vigilance.ui.VigilanceTab
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class VigilanceScreenshotsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val appContext: Context
        get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun captureCatalogListScreenshot() {
        val loaded = BundledVigilanceData.loadCatalogFromAssets(appContext)
        val meds = listOf(
            Medication(id = 1, name = "Motilium", dosage = "10 mg", form = "Comprimé", cisCode = "62441715", activeIngredient = "Dompéridone")
        )
        val domperidone = loaded.alerts.first { it.activeIngredients.any { d -> d.contains("Domp", ignoreCase = true) } }
        val match = VigilanceAlertMatchEntity(
            matchKey = "1_${domperidone.alertId}",
            medicationId = 1,
            medicationName = "Motilium",
            alertId = domperidone.alertId,
            matchLevel = MatchLevel.CONFIRMED_MATCH.name,
            matchCriteria = "CIS",
            matchReason = "Correspondance CIS 62441715"
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    VigilanceScreen(
                        summary = VigilanceDashboardSummary(
                            trackedMedsCount = 3,
                            matchedAlertsCount = 1,
                            unreadAlertsCount = 1,
                            confirmedMedicationsCount = 1,
                            lastSyncAtMs = 1_770_000_000_000L
                        ),
                        alerts = listOf(domperidone) + loaded.alerts.filter { it.alertId != domperidone.alertId }.take(6),
                        allAlerts = loaded.alerts,
                        matches = listOf(match),
                        medications = meds,
                        filters = VigilanceFilterState(selectedTab = VigilanceTab.PRESCRIRE_AVOID),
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
        }
        composeTestRule.onNodeWithTag("vigilance_screen")
            .performScrollToNode(hasTestTag("vigilance_alert_card_${domperidone.alertId}"))
        composeTestRule.onRoot().captureRoboImage("screenshots/vigilance/catalog_list.png")
    }

    @Test
    fun captureAlertDetailScreenshot() {
        val loaded = BundledVigilanceData.loadCatalogFromAssets(appContext)
        val alert = loaded.alerts.first { it.sourceType == VigilanceSourceType.PRESCRIRE.name && it.isActive }
        val match = VigilanceAlertMatchEntity(
            matchKey = "1_${alert.alertId}",
            medicationId = 1,
            medicationName = alert.medicationNames.firstOrNull() ?: alert.title,
            alertId = alert.alertId,
            matchLevel = MatchLevel.CONFIRMED_MATCH.name,
            matchCriteria = "CIS",
            matchReason = "Correspondance identifiant BDPM confirmée"
        )
        composeTestRule.setContent {
            MyApplicationTheme {
                AlertDetailScreen(
                    alert = alert,
                    matches = listOf(match),
                    onBack = {},
                    onMarkRead = {},
                    onDismissAlert = {},
                    onConfirmBatchNumber = { _, _ -> },
                    relatedAlerts = loaded.alerts.filter { it.alertId != alert.alertId }.take(1),
                    onOpenRelatedAlert = {}
                )
            }
        }
        composeTestRule.onRoot().captureRoboImage("screenshots/vigilance/alert_detail.png")
    }

    @Test
    fun captureVigilanceHubScreenshot() {
        val loaded = BundledVigilanceData.loadCatalogFromAssets(appContext)
        val meds = listOf(
            Medication(id = 1, name = "Motilium", dosage = "10 mg", form = "Comprimé", cisCode = "62441715", activeIngredient = "Dompéridone"),
            Medication(id = 2, name = "Amoxicilline", dosage = "500 mg", form = "Gélule", cisCode = "60000002", activeIngredient = "Amoxicilline"),
            Medication(id = 3, name = "Doliprane", dosage = "1000 mg", form = "Comprimé", cisCode = "60234100", activeIngredient = "Paracétamol")
        )
        val domperidone = loaded.alerts.first { it.activeIngredients.any { d -> d.contains("Domp", ignoreCase = true) } }
        val pholcodine = loaded.alerts.first { it.priorityEnum == AlertPriority.CRITICAL }
        val matches = listOf(
            VigilanceAlertMatchEntity("1_${domperidone.alertId}", 1, "Motilium", domperidone.alertId, MatchLevel.CONFIRMED_MATCH.name, "CIS", "Correspondance CIS 62441715"),
            VigilanceAlertMatchEntity("2_${pholcodine.alertId}", 2, "Amoxicilline", pholcodine.alertId, MatchLevel.POSSIBLE_MATCH.name, "DCI", "Correspondance possible à vérifier")
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    VigilanceScreen(
                        summary = VigilanceDashboardSummary(
                            trackedMedsCount = 3,
                            matchedAlertsCount = 2,
                            unreadAlertsCount = 2,
                            criticalMatchedCount = 1,
                            confirmedMedicationsCount = 1,
                            possibleMedicationsCount = 1,
                            matchedMedicationsCount = 2,
                            lastSyncAtMs = 1_770_000_000_000L
                        ),
                        alerts = listOf(domperidone) + loaded.alerts.filter { it.alertId != domperidone.alertId }.take(6),
                        allAlerts = loaded.alerts,
                        matches = matches,
                        medications = meds,
                        filters = VigilanceFilterState(selectedTab = VigilanceTab.PRESCRIRE_AVOID),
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
        }
        composeTestRule.onRoot().captureRoboImage("screenshots/vigilance/vigilance_hub.png")
    }

    @Test
    fun captureAnsmCriticalDetailScreenshot() {
        val loaded = BundledVigilanceData.loadCatalogFromAssets(appContext)
        val criticalAlert = loaded.alerts.first { it.priorityEnum == AlertPriority.CRITICAL }
        val match = VigilanceAlertMatchEntity(
            matchKey = "1_${criticalAlert.alertId}",
            medicationId = 1,
            medicationName = criticalAlert.medicationNames.firstOrNull() ?: "Spécialité à vérifier",
            alertId = criticalAlert.alertId,
            matchLevel = MatchLevel.CONFIRMED_MATCH.name,
            matchCriteria = "CIS",
            matchReason = "Correspondance officielle ANSM / BDPM confirmée"
        )
        composeTestRule.setContent {
            MyApplicationTheme {
                AlertDetailScreen(
                    alert = criticalAlert,
                    matches = listOf(match),
                    onBack = {},
                    onMarkRead = {},
                    onDismissAlert = {},
                    onConfirmBatchNumber = { _, _ -> },
                    relatedAlerts = loaded.alerts.filter { it.alertId != criticalAlert.alertId }.take(1),
                    onOpenRelatedAlert = {}
                )
            }
        }
        composeTestRule.onRoot().captureRoboImage("screenshots/vigilance/ansm_critical_detail.png")
    }

    @Test
    fun captureVigilanceDarkModeScreenshot() {
        val loaded = BundledVigilanceData.loadCatalogFromAssets(appContext)
        val meds = listOf(
            Medication(id = 1, name = "Motilium", dosage = "10 mg", form = "Comprimé", cisCode = "62441715", activeIngredient = "Dompéridone")
        )
        val domperidone = loaded.alerts.first { it.activeIngredients.any { d -> d.contains("Domp", ignoreCase = true) } }
        val match = VigilanceAlertMatchEntity(
            matchKey = "1_${domperidone.alertId}",
            medicationId = 1,
            medicationName = "Motilium",
            alertId = domperidone.alertId,
            matchLevel = MatchLevel.CONFIRMED_MATCH.name,
            matchCriteria = "CIS",
            matchReason = "Correspondance CIS 62441715"
        )
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    VigilanceScreen(
                        summary = VigilanceDashboardSummary(
                            trackedMedsCount = 3,
                            matchedAlertsCount = 1,
                            unreadAlertsCount = 1,
                            confirmedMedicationsCount = 1,
                            lastSyncAtMs = 1_770_000_000_000L
                        ),
                        alerts = listOf(domperidone) + loaded.alerts.filter { it.alertId != domperidone.alertId }.take(6),
                        allAlerts = loaded.alerts,
                        matches = listOf(match),
                        medications = meds,
                        filters = VigilanceFilterState(selectedTab = VigilanceTab.PRESCRIRE_AVOID),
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
        }
        composeTestRule.onNodeWithTag("vigilance_screen")
            .performScrollToNode(hasTestTag("vigilance_alert_card_${domperidone.alertId}"))
        composeTestRule.onRoot().captureRoboImage("screenshots/vigilance/vigilance_dark_mode.png")
    }

    @Test
    fun captureDashboardBadgesScreenshot() {
        val loaded = BundledVigilanceData.loadCatalogFromAssets(appContext)
        val prescrireAlert = loaded.alerts.first { it.sourceType == VigilanceSourceType.PRESCRIRE.name }
        val criticalRecall = loaded.alerts.first { it.priorityEnum == AlertPriority.CRITICAL }

        val meds = listOf(
            Medication(id = 1, name = "Motilium", dosage = "10 mg", form = "Comprimé", cisCode = "62441715", activeIngredient = "Dompéridone", colorHex = "#EA580C"),
            Medication(id = 2, name = "Amoxicilline", dosage = "500 mg", form = "Gélule", cisCode = "60000002", activeIngredient = "Amoxicilline", colorHex = "#0F62FE"),
            Medication(id = 3, name = "Doliprane", dosage = "1000 mg", form = "Comprimé", cisCode = "60234100", activeIngredient = "Paracétamol", colorHex = "#10B981")
        )
        val logs = listOf(
            MedicationLog(id = 1L, medicationId = 1, medicationName = "Motilium", dosage = "10 mg", timeSlot = "08:00", scheduledDateEpochDay = 20_500L, scheduledTimeMs = 1L, status = "PENDING"),
            MedicationLog(id = 2L, medicationId = 2, medicationName = "Amoxicilline", dosage = "500 mg", timeSlot = "12:00", scheduledDateEpochDay = 20_500L, scheduledTimeMs = 2L, status = "PENDING"),
            MedicationLog(id = 3L, medicationId = 3, medicationName = "Doliprane", dosage = "1000 mg", timeSlot = "20:00", scheduledDateEpochDay = 20_500L, scheduledTimeMs = 3L, status = "TAKEN")
        )
        val matches = listOf(
            VigilanceAlertMatchEntity("1_${prescrireAlert.alertId}", 1, "Motilium", prescrireAlert.alertId, MatchLevel.CONFIRMED_MATCH.name, "CIS", "CIS concordant"),
            VigilanceAlertMatchEntity("2_${criticalRecall.alertId}", 2, "Amoxicilline", criticalRecall.alertId, MatchLevel.POSSIBLE_MATCH.name, "DCI", "Vérifier le lot")
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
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
                        vigilanceAlerts = listOf(prescrireAlert, criticalRecall),
                        vigilanceMatches = matches
                    )
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage("screenshots/vigilance/dashboard_badges.png")
    }

    @Test
    fun captureMedicationsBadgesScreenshot() {
        val loaded = BundledVigilanceData.loadCatalogFromAssets(appContext)
        val prescrireAlert = loaded.alerts.first { it.sourceType == VigilanceSourceType.PRESCRIRE.name }
        val criticalRecall = loaded.alerts.first { it.priorityEnum == AlertPriority.CRITICAL }

        val meds = listOf(
            Medication(id = 1, name = "Motilium", dosage = "10 mg", form = "Comprimé", cisCode = "62441715", activeIngredient = "Dompéridone", colorHex = "#EA580C"),
            Medication(id = 2, name = "Amoxicilline", dosage = "500 mg", form = "Gélule", cisCode = "60000002", activeIngredient = "Amoxicilline", colorHex = "#0F62FE"),
            Medication(id = 3, name = "Doliprane", dosage = "1000 mg", form = "Comprimé", cisCode = "60234100", activeIngredient = "Paracétamol", colorHex = "#10B981")
        )
        val matches = listOf(
            VigilanceAlertMatchEntity("1_${prescrireAlert.alertId}", 1, "Motilium", prescrireAlert.alertId, MatchLevel.CONFIRMED_MATCH.name, "CIS", "CIS concordant"),
            VigilanceAlertMatchEntity("2_${criticalRecall.alertId}", 2, "Amoxicilline", criticalRecall.alertId, MatchLevel.POSSIBLE_MATCH.name, "DCI", "Vérifier le lot")
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    MedicationsScreen(
                        medications = meds,
                        matches = matches,
                        onAddClick = {},
                        onDeleteClick = {},
                        onAddStock = { _, _ -> },
                        alerts = listOf(prescrireAlert, criticalRecall),
                        lastSyncAtMs = 1_770_000_000_000L
                    )
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage("screenshots/vigilance/medications_badges.png")
    }
}
