package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.ui.screens.AdherenceReportScreen
import com.example.ui.screens.AiScanScreen
import com.example.ui.screens.CloudSyncScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MedicationsScreen
import com.example.ui.screens.PharmacistAssistantScreen
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private object TabletScreenshotFixtures {
    const val FIXED_TIMESTAMP_MS = 1_763_380_800_000L

    val sampleMedications = listOf(
        Medication(
            id = 1,
            name = "Doliprane",
            dosage = "1000 mg",
            form = "Comprimé",
            colorHex = "#0F62FE",
            instructions = "Pendant le repas avec un grand verre d'eau",
            timesOfDay = "08:00,20:00",
            stockQuantity = 16,
            lowStockThreshold = 6,
            createdAt = FIXED_TIMESTAMP_MS
        ),
        Medication(
            id = 2,
            name = "Amoxicilline",
            dosage = "500 mg",
            form = "Gélule",
            colorHex = "#10B981",
            instructions = "À prendre au début du repas",
            timesOfDay = "08:00,13:00,20:00",
            stockQuantity = 12,
            lowStockThreshold = 5,
            createdAt = FIXED_TIMESTAMP_MS
        ),
        Medication(
            id = 3,
            name = "Kardegic",
            dosage = "75 mg",
            form = "Sachet",
            colorHex = "#F59E0B",
            instructions = "Diluer dans un demi-verre d'eau à midi",
            timesOfDay = "12:00",
            stockQuantity = 4,
            lowStockThreshold = 7,
            createdAt = FIXED_TIMESTAMP_MS
        )
    )

    val sampleTodayLogs = listOf(
        MedicationLog(
            id = 1L,
            medicationId = 1,
            medicationName = "Doliprane",
            dosage = "1000 mg",
            timeSlot = "08:00",
            scheduledDateEpochDay = 20_409L,
            scheduledTimeMs = FIXED_TIMESTAMP_MS - 14_400_000L,
            takenTimeMs = FIXED_TIMESTAMP_MS - 14_100_000L,
            status = "TAKEN"
        ),
        MedicationLog(
            id = 2L,
            medicationId = 2,
            medicationName = "Amoxicilline",
            dosage = "500 mg",
            timeSlot = "08:00",
            scheduledDateEpochDay = 20_409L,
            scheduledTimeMs = FIXED_TIMESTAMP_MS - 14_400_000L,
            takenTimeMs = FIXED_TIMESTAMP_MS - 14_000_000L,
            status = "TAKEN"
        ),
        MedicationLog(
            id = 3L,
            medicationId = 3,
            medicationName = "Kardegic",
            dosage = "75 mg",
            timeSlot = "12:00",
            scheduledDateEpochDay = 20_409L,
            scheduledTimeMs = FIXED_TIMESTAMP_MS,
            status = "PENDING"
        ),
        MedicationLog(
            id = 4L,
            medicationId = 1,
            medicationName = "Doliprane",
            dosage = "1000 mg",
            timeSlot = "20:00",
            scheduledDateEpochDay = 20_409L,
            scheduledTimeMs = FIXED_TIMESTAMP_MS + 28_800_000L,
            status = "PENDING"
        )
    )

    val sampleAllLogs = sampleTodayLogs + listOf(
        MedicationLog(
            id = 5L,
            medicationId = 1,
            medicationName = "Doliprane",
            dosage = "1000 mg",
            timeSlot = "20:00",
            scheduledDateEpochDay = 20_408L,
            scheduledTimeMs = FIXED_TIMESTAMP_MS - 86_400_000L,
            takenTimeMs = FIXED_TIMESTAMP_MS - 86_100_000L,
            status = "TAKEN"
        ),
        MedicationLog(
            id = 6L,
            medicationId = 2,
            medicationName = "Amoxicilline",
            dosage = "500 mg",
            timeSlot = "13:00",
            scheduledDateEpochDay = 20_408L,
            scheduledTimeMs = FIXED_TIMESTAMP_MS - 110_000_000L,
            status = "SKIPPED"
        )
    )
}

@Composable
internal fun PlayConsoleScreenshotShell(
    selectedIndex: Int,
    useTabletRail: Boolean,
    content: @Composable () -> Unit
) {
    val navItems = listOf(
        "Aujourd'hui" to Icons.Default.Home,
        "Scan IA" to Icons.Default.AutoAwesome,
        "Assistant" to Icons.Default.MedicalServices,
        "Traitement" to Icons.Default.Medication,
        "Observance" to Icons.Default.Assessment,
        "Sécurité" to Icons.Default.Security
    )

    MyApplicationTheme {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                if (!useTabletRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp
                    ) {
                        navItems.forEachIndexed { index, (label, icon) ->
                            NavigationBarItem(
                                selected = index == selectedIndex,
                                onClick = {},
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useTabletRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        navItems.forEachIndexed { index, (label, icon) ->
                            NavigationRailItem(
                                selected = index == selectedIndex,
                                onClick = {},
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (useTabletRail) Modifier.widthIn(max = 920.dp) else Modifier)
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptureDashboardScreen(useTabletRail: Boolean = true) {
    PlayConsoleScreenshotShell(selectedIndex = 0, useTabletRail = useTabletRail) {
        DashboardScreen(
            medications = TabletScreenshotFixtures.sampleMedications,
            todayLogs = TabletScreenshotFixtures.sampleTodayLogs,
            isBiometricLockEnabled = true,
            onMarkTaken = {},
            onMarkSkipped = {},
            onNavigateToAdd = {},
            onNavigateToSync = {}
        )
    }
}

@Composable
private fun CaptureAiScanScreen(useTabletRail: Boolean = true) {
    PlayConsoleScreenshotShell(selectedIndex = 1, useTabletRail = useTabletRail) {
        AiScanScreen(
            onAddMedication = { _, _, _, _, _, _, _ -> }
        )
    }
}

private fun ComposeContentTestRule.capturePopulatedAiScan(
    filePath: String,
    useTabletRail: Boolean = true
) {
    setContent { CaptureAiScanScreen(useTabletRail = useTabletRail) }
    onNodeWithTag("scan_demo_preset_doliprane_1g").performScrollTo().performClick()
    waitUntil(timeoutMillis = 5_000) {
        onAllNodesWithTag("scan_medication_summary_box").fetchSemanticsNodes().isNotEmpty()
    }
    waitForIdle()
    onRoot().captureRoboImage(filePath = filePath)
}

@Composable
private fun CaptureAssistantScreen(useTabletRail: Boolean = true) {
    PlayConsoleScreenshotShell(selectedIndex = 2, useTabletRail = useTabletRail) {
        PharmacistAssistantScreen(
            medications = TabletScreenshotFixtures.sampleMedications,
            onAddMedication = { _, _, _, _, _, _, _ -> }
        )
    }
}

@Composable
private fun CaptureMedicationsScreen(useTabletRail: Boolean = true) {
    PlayConsoleScreenshotShell(selectedIndex = 3, useTabletRail = useTabletRail) {
        MedicationsScreen(
            medications = TabletScreenshotFixtures.sampleMedications,
            onAddClick = {},
            onDeleteClick = {},
            onAddStock = { _, _ -> }
        )
    }
}

@Composable
private fun CaptureAdherenceScreen(useTabletRail: Boolean = true) {
    PlayConsoleScreenshotShell(selectedIndex = 4, useTabletRail = useTabletRail) {
        AdherenceReportScreen(
            allLogs = TabletScreenshotFixtures.sampleAllLogs,
            requireBiometricForExport = true
        )
    }
}

@Composable
private fun CaptureSecurityScreen(useTabletRail: Boolean = true) {
    PlayConsoleScreenshotShell(selectedIndex = 5, useTabletRail = useTabletRail) {
        CloudSyncScreen(
            syncPayload = null,
            serializedArchive = null,
            syncMessage = null,
            backupBusy = false,
            pendingRestorePreview = null,
            isBiometricLockEnabled = true,
            autoLockTimeoutSeconds = 0,
            requireBiometricForSensitiveActions = true,
            hideAppPreviewInRecents = false,
            isMasterKeyVaultEnabled = true,
            vaultUnlockedPassphrase = null,
            rgpdConsentAcceptedAtMs = TabletScreenshotFixtures.FIXED_TIMESTAMP_MS,
            lastLocalBackupMs = TabletScreenshotFixtures.FIXED_TIMESTAMP_MS,
            lastSovereignSyncMs = 0L,
            sovereignWebDavUrl = "",
            sovereignWebDavUsername = "",
            onSetBiometricLockEnabled = {},
            onSetAutoLockTimeoutSeconds = {},
            onSetRequireBiometricForSensitiveActions = {},
            onSetHideAppPreviewInRecents = {},
            onLockAppNow = {},
            onSavePassphraseToVault = {},
            onUnlockPassphraseFromVault = { null },
            onClearVault = {},
            onGenerateBackup = {},
            onExportLocalUri = { _, _ -> },
            onInspectLocalUri = { _, _ -> },
            onInspectRawArchive = { _, _ -> },
            onConfirmRestore = {},
            onDismissRestorePreview = {},
            onUploadWebDav = { _, _, _, _ -> },
            onDownloadWebDav = { _, _, _, _ -> },
            onAcceptRgpdConsent = {},
            onEraseAllHealthData = {},
            onExternalPickerLaunched = {},
            onSetAuthenticating = {},
            onClearMessage = {}
        )
    }
}

/**
 * Smartphone (1080 x 2400 px @ xxhdpi) — Play Console Phone screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-xxhdpi", sdk = [36])
class PhonePlayConsoleScreenshotsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun phone_01_aujourd_hui() {
        composeTestRule.setContent { CaptureDashboardScreen(useTabletRail = false) }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/phone/01_aujourd_hui.png"
        )
    }

    @Test
    fun phone_02_scan_ia() {
        composeTestRule.capturePopulatedAiScan(
            filePath = "screenshots/play_console/phone/02_scan_ia.png",
            useTabletRail = false
        )
    }

    @Test
    fun phone_03_assistant_pharmacien() {
        composeTestRule.setContent { CaptureAssistantScreen(useTabletRail = false) }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/phone/03_assistant_pharmacien.png"
        )
    }

    @Test
    fun phone_04_traitements() {
        composeTestRule.setContent { CaptureMedicationsScreen(useTabletRail = false) }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/phone/04_traitements.png"
        )
    }

    @Test
    fun phone_05_observance() {
        composeTestRule.setContent { CaptureAdherenceScreen(useTabletRail = false) }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/phone/05_observance.png"
        )
    }

    @Test
    fun phone_06_securite_rgpd() {
        composeTestRule.setContent { CaptureSecurityScreen(useTabletRail = false) }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/phone/06_securite_rgpd.png"
        )
    }
}

/**
 * Tablette 7 pouces (1200 x 1920 px @ xhdpi) — Play Console 7-inch Tablet screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w600dp-h960dp-xhdpi", sdk = [36])
class Tablet7InchPlayConsoleScreenshotsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tablet_7in_01_aujourd_hui() {
        composeTestRule.setContent { CaptureDashboardScreen() }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/tablet_7in/01_aujourd_hui.png"
        )
    }

    @Test
    fun tablet_7in_02_scan_ia() {
        composeTestRule.capturePopulatedAiScan(
            filePath = "screenshots/play_console/tablet_7in/02_scan_ia.png"
        )
    }

    @Test
    fun tablet_7in_03_assistant_pharmacien() {
        composeTestRule.setContent { CaptureAssistantScreen() }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/tablet_7in/03_assistant_pharmacien.png"
        )
    }

    @Test
    fun tablet_7in_04_traitements() {
        composeTestRule.setContent { CaptureMedicationsScreen() }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/tablet_7in/04_traitements.png"
        )
    }

    @Test
    fun tablet_7in_05_observance() {
        composeTestRule.setContent { CaptureAdherenceScreen() }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/tablet_7in/05_observance.png"
        )
    }

    @Test
    fun tablet_7in_06_securite_rgpd() {
        composeTestRule.setContent { CaptureSecurityScreen() }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/tablet_7in/06_securite_rgpd.png"
        )
    }
}

/**
 * Tablette 10 pouces Portrait (1600 x 2560 px @ xhdpi) — Play Console 10-inch Tablet screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w800dp-h1280dp-xhdpi", sdk = [36])
class Tablet10InchPortraitPlayConsoleScreenshotsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tablet_10in_portrait_01_aujourd_hui() {
        composeTestRule.setContent { CaptureDashboardScreen() }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/tablet_10in_portrait/01_aujourd_hui.png"
        )
    }

    @Test
    fun tablet_10in_portrait_02_scan_ia() {
        composeTestRule.capturePopulatedAiScan(
            filePath = "screenshots/play_console/tablet_10in_portrait/02_scan_ia.png"
        )
    }

    @Test
    fun tablet_10in_portrait_03_assistant_pharmacien() {
        composeTestRule.setContent { CaptureAssistantScreen() }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/tablet_10in_portrait/03_assistant_pharmacien.png"
        )
    }

    @Test
    fun tablet_10in_portrait_04_traitements() {
        composeTestRule.setContent { CaptureMedicationsScreen() }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/tablet_10in_portrait/04_traitements.png"
        )
    }

    @Test
    fun tablet_10in_portrait_05_observance() {
        composeTestRule.setContent { CaptureAdherenceScreen() }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/tablet_10in_portrait/05_observance.png"
        )
    }

    @Test
    fun tablet_10in_portrait_06_securite_rgpd() {
        composeTestRule.setContent { CaptureSecurityScreen() }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/tablet_10in_portrait/06_securite_rgpd.png"
        )
    }
}

/**
 * Tablette 10 pouces Paysage (2560 x 1600 px @ xhdpi) — Play Console 10-inch Tablet landscape screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-xhdpi", sdk = [36])
class Tablet10InchLandscapePlayConsoleScreenshotsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tablet_10in_landscape_01_aujourd_hui() {
        composeTestRule.setContent { CaptureDashboardScreen() }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/tablet_10in_landscape/01_aujourd_hui.png"
        )
    }

    @Test
    fun tablet_10in_landscape_02_scan_ia() {
        composeTestRule.capturePopulatedAiScan(
            filePath = "screenshots/play_console/tablet_10in_landscape/02_scan_ia.png"
        )
    }

    @Test
    fun tablet_10in_landscape_03_observance() {
        composeTestRule.setContent { CaptureAdherenceScreen() }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "screenshots/play_console/tablet_10in_landscape/03_observance.png"
        )
    }
}
