package com.example

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Medication
import com.example.vigilance.data.BundledVigilanceData
import com.example.vigilance.data.VigilanceSettingsState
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

@Composable
private fun CapturePlayConsoleVigilanceCatalog(
    appContext: Context,
    useTabletRail: Boolean
): String {
    val loaded = BundledVigilanceData.loadCatalogFromAssets(appContext)
    val meds = listOf(
        Medication(id = 1, name = "Motilium", dosage = "10 mg", form = "Comprimé", cisCode = "62441715", activeIngredient = "Dompéridone"),
        Medication(id = 2, name = "Doliprane", dosage = "1000 mg", form = "Comprimé", cisCode = "60234100", activeIngredient = "Paracétamol")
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

    PlayConsoleScreenshotShell(selectedIndex = 2, useTabletRail = useTabletRail) {
        Surface(color = MaterialTheme.colorScheme.background) {
            VigilanceScreen(
                summary = VigilanceDashboardSummary(
                    trackedMedsCount = 2,
                    matchedAlertsCount = 1,
                    unreadAlertsCount = 1,
                    confirmedMedicationsCount = 1,
                    lastSyncAtMs = 1_770_000_000_000L
                ),
                alerts = listOf(domperidone) + loaded.alerts.filter { it.alertId != domperidone.alertId }.take(8),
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
    return domperidone.alertId
}

@Composable
private fun CapturePlayConsoleVigilanceDetail(
    appContext: Context,
    useTabletRail: Boolean
) {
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
    PlayConsoleScreenshotShell(selectedIndex = 2, useTabletRail = useTabletRail) {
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

private fun ComposeContentTestRule.captureVigilanceCatalogForPlayConsole(
    appContext: Context,
    filePath: String,
    useTabletRail: Boolean
) {
    var targetAlertId = ""
    setContent {
        targetAlertId = CapturePlayConsoleVigilanceCatalog(appContext = appContext, useTabletRail = useTabletRail)
    }
    onNodeWithTag("vigilance_screen").performScrollToNode(hasTestTag("vigilance_alert_card_$targetAlertId"))
    onRoot().captureRoboImage(filePath = filePath)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-xxhdpi", sdk = [36])
class PhoneVigilancePlayConsoleScreenshotsTest {
    @get:Rule val composeTestRule = createComposeRule()
    private val appContext: Context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun phone_07_vigilance_catalogue() {
        composeTestRule.captureVigilanceCatalogForPlayConsole(
            appContext = appContext,
            filePath = "screenshots/play_console/phone/07_vigilance_catalogue.png",
            useTabletRail = false
        )
    }

    @Test
    fun phone_08_vigilance_detail() {
        composeTestRule.setContent { CapturePlayConsoleVigilanceDetail(appContext = appContext, useTabletRail = false) }
        composeTestRule.onRoot().captureRoboImage("screenshots/play_console/phone/08_vigilance_detail.png")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w600dp-h960dp-xhdpi", sdk = [36])
class Tablet7InchVigilancePlayConsoleScreenshotsTest {
    @get:Rule val composeTestRule = createComposeRule()
    private val appContext: Context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun tablet_7in_07_vigilance_catalogue() {
        composeTestRule.captureVigilanceCatalogForPlayConsole(
            appContext = appContext,
            filePath = "screenshots/play_console/tablet_7in/07_vigilance_catalogue.png",
            useTabletRail = true
        )
    }

    @Test
    fun tablet_7in_08_vigilance_detail() {
        composeTestRule.setContent { CapturePlayConsoleVigilanceDetail(appContext = appContext, useTabletRail = true) }
        composeTestRule.onRoot().captureRoboImage("screenshots/play_console/tablet_7in/08_vigilance_detail.png")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w800dp-h1280dp-xhdpi", sdk = [36])
class Tablet10InchPortraitVigilancePlayConsoleScreenshotsTest {
    @get:Rule val composeTestRule = createComposeRule()
    private val appContext: Context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun tablet_10in_portrait_07_vigilance_catalogue() {
        composeTestRule.captureVigilanceCatalogForPlayConsole(
            appContext = appContext,
            filePath = "screenshots/play_console/tablet_10in_portrait/07_vigilance_catalogue.png",
            useTabletRail = true
        )
    }

    @Test
    fun tablet_10in_portrait_08_vigilance_detail() {
        composeTestRule.setContent { CapturePlayConsoleVigilanceDetail(appContext = appContext, useTabletRail = true) }
        composeTestRule.onRoot().captureRoboImage("screenshots/play_console/tablet_10in_portrait/08_vigilance_detail.png")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-xhdpi", sdk = [36])
class Tablet10InchLandscapeVigilancePlayConsoleScreenshotsTest {
    @get:Rule val composeTestRule = createComposeRule()
    private val appContext: Context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun tablet_10in_landscape_04_vigilance_catalogue() {
        composeTestRule.captureVigilanceCatalogForPlayConsole(
            appContext = appContext,
            filePath = "screenshots/play_console/tablet_10in_landscape/04_vigilance_catalogue.png",
            useTabletRail = true
        )
    }

    @Test
    fun tablet_10in_landscape_05_vigilance_detail() {
        composeTestRule.setContent { CapturePlayConsoleVigilanceDetail(appContext = appContext, useTabletRail = true) }
        composeTestRule.onRoot().captureRoboImage("screenshots/play_console/tablet_10in_landscape/05_vigilance_detail.png")
    }
}
