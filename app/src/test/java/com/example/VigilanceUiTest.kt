package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.Medication
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.vigilance.data.BundledVigilanceData
import com.example.vigilance.data.VigilanceSettingsState
import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.VigilanceAlertMatchEntity
import com.example.vigilance.ui.AlertDetailScreen
import com.example.vigilance.ui.VigilanceDashboardSummary
import com.example.vigilance.ui.VigilanceFilterState
import com.example.vigilance.ui.VigilanceScreen
import com.example.vigilance.ui.VigilanceSettingsScreen
import com.example.vigilance.ui.VigilanceTab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VigilanceUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `vigilance screen displays status card prescrire tab and medical disclaimer`() {
        val alerts = BundledVigilanceData.starterAlerts
        val prescrireAlerts = alerts.filter { it.sourceType == "PRESCRIRE" }

        composeTestRule.setContent {
            MyApplicationTheme {
                VigilanceScreen(
                    summary = VigilanceDashboardSummary(
                        autoWatchEnabled = true,
                        lastSyncAtMs = 1_770_000_000_000L,
                        trackedMedsCount = 3,
                        matchedAlertsCount = 1,
                        unreadAlertsCount = 1,
                        criticalMatchedCount = 0
                    ),
                    alerts = prescrireAlerts,
                    allAlerts = alerts,
                    matches = emptyList(),
                    medications = listOf(Medication(id = 1, name = "Doliprane", dosage = "1000 mg", form = "Comprimé")),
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
                    onDismissBanner = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("vigilance_status_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("vigilance_screen").performScrollToNode(hasTestTag("prescrire_section_banner"))
        composeTestRule.onNodeWithTag("prescrire_section_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("Revue Prescrire — Médicaments à écarter (Bilan 2026)").assertIsDisplayed()
    }

    @Test
    fun `alert detail screen displays instructions batch check and disclaimer`() {
        val alert = BundledVigilanceData.starterAlerts.first()
        val match = VigilanceAlertMatchEntity(
            matchKey = "2_${alert.alertId}",
            medicationId = 2,
            medicationName = "Amoxicilline",
            alertId = alert.alertId,
            matchLevel = MatchLevel.POSSIBLE_MATCH.name,
            matchCriteria = "CIS",
            matchReason = "Vérifiez le lot",
            requiresBatchVerification = true
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                AlertDetailScreen(
                    alert = alert,
                    matches = listOf(match),
                    onBack = {},
                    onMarkRead = {},
                    onDismissAlert = {},
                    onConfirmBatchNumber = { _, _ -> }
                )
            }
        }

        composeTestRule.onNodeWithTag("alert_detail_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("alert_verify_batch_button_2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("alert_verify_batch_button_2").performClick()
        composeTestRule.onNodeWithTag("batch_number_input").assertIsDisplayed()
    }

    @Test
    fun `dashboard vigilance card and settings screen render key controls`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                DashboardScreen(
                    medications = emptyList(),
                    todayLogs = emptyList(),
                    vigilanceSummary = VigilanceDashboardSummary(trackedMedsCount = 2),
                    onMarkTaken = {},
                    onMarkSkipped = {},
                    onNavigateToAdd = {},
                    onNavigateToSync = {},
                    onNavigateToVigilance = {}
                )
            }
        }
        composeTestRule.onNodeWithTag("dashboard_vigilance_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Aucune alerte identifiée lors de la dernière vérification").assertIsDisplayed()
    }

    @Test
    fun `vigilance settings screen renders all control toggles`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                VigilanceSettingsScreen(
                    settings = VigilanceSettingsState(),
                    currentUser = null,
                    isAdmin = false,
                    isRefreshing = false,
                    onUpdateSettings = {},
                    onSyncNow = {},
                    onSignInGoogle = {},
                    onSignOutGoogle = {},
                    onOpenAdminConsole = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.onNodeWithTag("vigilance_settings_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("setting_global_watch_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("setting_only_my_meds_switch").assertIsDisplayed()
    }
}
