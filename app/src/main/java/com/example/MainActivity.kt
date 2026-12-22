package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.security.BiometricAuthManager
import com.example.security.configureAppCheck
import com.example.ui.components.AdMobBannerFooter
import com.example.ui.components.AdMobConfig
import com.example.ui.components.QuickAddSheet
import com.example.ui.screens.AdherenceReportScreen
import com.example.ui.screens.AiScanScreen
import com.example.ui.screens.BiometricLockScreen
import com.example.ui.screens.CloudSyncScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MedicationsScreen
import com.example.ui.screens.PharmacistAssistantScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.MediSnapViewModel
import com.example.vigilance.matching.MedicationIdentifier
import com.example.vigilance.ui.AlertDetailScreen
import com.example.vigilance.ui.VigilanceAdminScreen
import com.example.vigilance.ui.VigilanceScreen
import com.example.vigilance.ui.VigilanceSettingsScreen
import com.example.vigilance.ui.VigilanceTab
import com.example.vigilance.ui.VigilanceViewModel
import kotlinx.coroutines.delay

class MainActivity : FragmentActivity() {

    private val viewModel: MediSnapViewModel by viewModels()
    private val vigilanceViewModel: VigilanceViewModel by viewModels()
    private val pendingDeepLinkAlertId = mutableStateOf<String?>(null)

    private fun handleVigilanceDeepLink(incomingIntent: Intent?) {
        val data = incomingIntent?.data ?: return
        if (data.scheme == "medisnap" && data.host == "vigilance") {
            val segments = data.pathSegments
            if (segments.size >= 2 && segments[0] == "alert") {
                pendingDeepLinkAlertId.value = segments[1]
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleVigilanceDeepLink(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        AdMobConfig.initialize(this)
        handleVigilanceDeepLink(intent)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                val isBiometricLockEnabled by viewModel.isBiometricLockEnabled.collectAsStateWithLifecycle()
                val isAppUnlocked by viewModel.isAppUnlocked.collectAsStateWithLifecycle()
                val autoLockTimeoutSeconds by viewModel.autoLockTimeoutSeconds.collectAsStateWithLifecycle()
                val requireBiometricForSensitiveActions by viewModel.requireBiometricForSensitiveActions.collectAsStateWithLifecycle()
                val hideAppPreviewInRecents by viewModel.hideAppPreviewInRecents.collectAsStateWithLifecycle()
                val isAuthenticating by viewModel.isAuthenticating.collectAsStateWithLifecycle()
                val authErrorMessage by viewModel.authErrorMessage.collectAsStateWithLifecycle()

                // Hide sensitive medication screens from Recents switcher on Android 13+ without blocking emulator streaming
                LaunchedEffect(isBiometricLockEnabled) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        setRecentsScreenshotEnabled(!isBiometricLockEnabled)
                    }
                }

                // Opt-in FLAG_SECURE (blocks all screenshots & virtual display streaming when enabled by user)
                LaunchedEffect(hideAppPreviewInRecents) {
                    if (hideAppPreviewInRecents) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                // Observe lifecycle to re-lock automatically when returning from background
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                            Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                val promptTitle = stringResource(R.string.biometric_prompt_title)
                val promptSubtitle = stringResource(R.string.biometric_prompt_subtitle)

                fun launchBiometricUnlock() {
                    if (isAuthenticating) return
                    if (!BiometricAuthManager.isAvailable(this@MainActivity)) {
                        viewModel.onAuthError(BiometricAuthManager.getStatusDescription(this@MainActivity))
                        return
                    }
                    viewModel.clearAuthError()
                    viewModel.setAuthenticating(true)
                    BiometricAuthManager.authenticate(
                        activity = this@MainActivity,
                        title = promptTitle,
                        subtitle = promptSubtitle,
                        confirmationRequired = false,
                        onSuccess = { viewModel.onUnlockSucceeded() },
                        onError = { _, msg -> viewModel.onAuthError(msg) },
                        onFailedAttempt = { viewModel.onAuthFailedAttempt() }
                    )
                }

                val isLocked = isBiometricLockEnabled && !isAppUnlocked
                var autoPromptedForCurrentLock by remember { mutableStateOf(false) }

                LaunchedEffect(isLocked) {
                    if (isLocked) {
                        if (!autoPromptedForCurrentLock && BiometricAuthManager.isAvailable(this@MainActivity)) {
                            autoPromptedForCurrentLock = true
                            lifecycleOwner.lifecycle.withResumed {
                                // Short settle delay so the window has focus before BiometricPrompt attaches
                            }
                            delay(250)
                            if (isLocked && !isAuthenticating) {
                                launchBiometricUnlock()
                            }
                        }
                    } else {
                        autoPromptedForCurrentLock = false
                    }
                }

                if (isLocked) {
                    val biometricAvailable = BiometricAuthManager.isAvailable(this@MainActivity)
                    val statusDescription = BiometricAuthManager.getStatusDescription(this@MainActivity)

                    BiometricLockScreen(
                        isBiometricAvailable = biometricAvailable,
                        statusDescription = statusDescription,
                        errorMessage = authErrorMessage,
                        isAuthenticating = isAuthenticating,
                        onTriggerBiometric = { launchBiometricUnlock() },
                        onOpenSecuritySettings = {
                            viewModel.markExternalActivityLaunched()
                            runCatching {
                                startActivity(BiometricAuthManager.createEnrollIntent())
                            }
                        },
                        onContinueUnconfigured = {
                            if (!biometricAvailable) {
                                viewModel.unlockWhenDeviceUnconfigured()
                            }
                        }
                    )
                } else {
                    val navController = rememberNavController()
                    var showQuickAddSheet by remember { mutableStateOf(false) }

                    val medications by viewModel.medications.collectAsStateWithLifecycle()
                    val todayLogs by viewModel.todayLogs.collectAsStateWithLifecycle()
                    val allLogs by viewModel.allLogs.collectAsStateWithLifecycle()
                    val syncPayload by viewModel.syncPayload.collectAsStateWithLifecycle()
                    val serializedArchive by viewModel.serializedArchive.collectAsStateWithLifecycle()
                    val syncMessage by viewModel.syncMessage.collectAsStateWithLifecycle()
                    val backupBusy by viewModel.backupBusy.collectAsStateWithLifecycle()
                    val pendingRestorePreview by viewModel.pendingRestorePreview.collectAsStateWithLifecycle()
                    val isMasterKeyVaultEnabled by viewModel.isMasterKeyVaultEnabled.collectAsStateWithLifecycle()
                    val vaultUnlockedPassphrase by viewModel.vaultUnlockedPassphrase.collectAsStateWithLifecycle()
                    val rgpdConsentAcceptedAtMs by viewModel.rgpdConsentAcceptedAtMs.collectAsStateWithLifecycle()
                    val lastLocalBackupMs by viewModel.lastLocalBackupMs.collectAsStateWithLifecycle()
                    val lastSovereignSyncMs by viewModel.lastSovereignSyncMs.collectAsStateWithLifecycle()
                    val sovereignWebDavUrl by viewModel.sovereignWebDavUrl.collectAsStateWithLifecycle()
                    val sovereignWebDavUsername by viewModel.sovereignWebDavUsername.collectAsStateWithLifecycle()

                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = navBackStackEntry?.destination?.route ?: "dashboard"

                    val vigilanceSummary by vigilanceViewModel.dashboardSummary.collectAsStateWithLifecycle()
                    val filteredVigilanceAlerts by vigilanceViewModel.filteredAlerts.collectAsStateWithLifecycle()
                    val allVigilanceAlerts by vigilanceViewModel.allAlerts.collectAsStateWithLifecycle()
                    val allVigilanceAlertsWithHistory by vigilanceViewModel.allAlertsWithHistory.collectAsStateWithLifecycle()
                    val vigilanceCatalogMetadata by vigilanceViewModel.catalogMetadata.collectAsStateWithLifecycle()
                    val vigilanceMatches by vigilanceViewModel.allMatches.collectAsStateWithLifecycle()
                    val vigilanceSources by vigilanceViewModel.sources.collectAsStateWithLifecycle()
                    val vigilanceFilters by vigilanceViewModel.filters.collectAsStateWithLifecycle()
                    val vigilanceSettings by vigilanceViewModel.settings.collectAsStateWithLifecycle()
                    val vigilanceUser by vigilanceViewModel.currentUser.collectAsStateWithLifecycle()
                    val vigilanceAdminState by vigilanceViewModel.adminState.collectAsStateWithLifecycle()
                    val vigilanceBanner by vigilanceViewModel.statusBanner.collectAsStateWithLifecycle()

                    val deepLinkTarget by pendingDeepLinkAlertId
                    LaunchedEffect(deepLinkTarget) {
                        val targetId = deepLinkTarget
                        if (!targetId.isNullOrBlank()) {
                            pendingDeepLinkAlertId.value = null
                            navController.navigate("vigilance_detail/$targetId") {
                                launchSingleTop = true
                            }
                        }
                    }

                    val phoneNavItems = listOf(
                        Triple("dashboard", "Accueil", Icons.Default.Home),
                        Triple("vigilance", "Vigilance", Icons.Default.Shield),
                        Triple("scan", "Scan IA", Icons.Default.AutoAwesome),
                        Triple("assistant", "Assistant", Icons.Default.MedicalServices),
                        Triple("medications", "Traitements", Icons.Default.Medication),
                        Triple("sync", "Sécurité", Icons.Default.Security)
                    )

                    val tabletNavItems = listOf(
                        Triple("dashboard", "Aujourd'hui", Icons.Default.Home),
                        Triple("vigilance", "Vigilance", Icons.Default.Shield),
                        Triple("scan", "Scan IA", Icons.Default.AutoAwesome),
                        Triple("assistant", "Assistant", Icons.Default.MedicalServices),
                        Triple("medications", "Traitement", Icons.Default.Medication),
                        Triple("adherence", "Observance", Icons.Default.Assessment),
                        Triple("sync", "Sécurité", Icons.Default.Security)
                    )

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isTabletLayout = maxWidth >= 600.dp

                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            bottomBar = {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(WindowInsets.navigationBars)
                                ) {
                                    if (!isTabletLayout) {
                                        NavigationBar(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            tonalElevation = 6.dp
                                        ) {
                                            phoneNavItems.forEach { (route, label, icon) ->
                                                val isSelected = currentRoute == route ||
                                                    (route == "vigilance" && currentRoute.startsWith("vigilance"))
                                                NavigationBarItem(
                                                    selected = isSelected,
                                                    onClick = { navController.navigate(route) { launchSingleTop = true } },
                                                    icon = {
                                                        if (route == "vigilance" && vigilanceSummary.unreadAlertsCount > 0) {
                                                            BadgedBox(
                                                                badge = {
                                                                    Badge {
                                                                        Text(vigilanceSummary.unreadAlertsCount.coerceAtMost(99).toString())
                                                                    }
                                                                }
                                                            ) {
                                                                Icon(icon, contentDescription = label)
                                                            }
                                                        } else {
                                                            Icon(icon, contentDescription = label)
                                                        }
                                                    },
                                                    label = {
                                                        Text(
                                                            text = label,
                                                            fontSize = 10.sp,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    colors = NavigationBarItemDefaults.colors(
                                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                                    )
                                                )
                                            }
                                        }
                                    }
                                    AdMobBannerFooter()
                                }
                            }
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (isTabletLayout) {
                                    NavigationRail(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxHeight()
                                    ) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        tabletNavItems.forEach { (route, label, icon) ->
                                            val isSelected = currentRoute == route ||
                                                (route == "vigilance" && currentRoute.startsWith("vigilance"))
                                            NavigationRailItem(
                                                selected = isSelected,
                                                onClick = { navController.navigate(route) { launchSingleTop = true } },
                                                icon = {
                                                    if (route == "vigilance" && vigilanceSummary.unreadAlertsCount > 0) {
                                                        BadgedBox(
                                                            badge = {
                                                                Badge {
                                                                    Text(vigilanceSummary.unreadAlertsCount.coerceAtMost(99).toString())
                                                                }
                                                            }
                                                        ) {
                                                            Icon(icon, contentDescription = label)
                                                        }
                                                    } else {
                                                        Icon(icon, contentDescription = label)
                                                    }
                                                },
                                                label = { Text(label, maxLines = 1, softWrap = false) },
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
                                    contentAlignment = androidx.compose.ui.Alignment.TopCenter
                                ) {
                                    NavHost(
                                        navController = navController,
                                        startDestination = "dashboard",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(
                                                if (isTabletLayout) Modifier.widthIn(max = 920.dp) else Modifier
                                            )
                                    ) {
                            composable("dashboard") {
                                DashboardScreen(
                                    medications = medications,
                                    todayLogs = todayLogs,
                                    isBiometricLockEnabled = isBiometricLockEnabled,
                                    vigilanceSummary = vigilanceSummary,
                                    onMarkTaken = { viewModel.markTaken(it) },
                                    onMarkSkipped = { viewModel.markSkipped(it) },
                                    onNavigateToAdd = { showQuickAddSheet = true },
                                    onNavigateToSync = { navController.navigate("sync") },
                                    onNavigateToVigilance = { navController.navigate("vigilance") { launchSingleTop = true } },
                                    onNavigateToAdherence = { navController.navigate("adherence") { launchSingleTop = true } },
                                    onLockApp = { viewModel.lockApp() },
                                    vigilanceAlerts = allVigilanceAlerts,
                                    vigilanceMatches = vigilanceMatches,
                                    lastSyncError = vigilanceSettings.lastSyncError,
                                    onOpenVigilanceAlert = { alertId ->
                                        navController.navigate("vigilance_detail/$alertId")
                                    },
                                    onNavigateToConcernedMeds = {
                                        vigilanceViewModel.openMyConcernedMedications()
                                        navController.navigate("vigilance") { launchSingleTop = true }
                                    }
                                )
                            }

                            composable("vigilance") {
                                VigilanceScreen(
                                    summary = vigilanceSummary,
                                    alerts = filteredVigilanceAlerts,
                                    allAlerts = allVigilanceAlertsWithHistory,
                                    matches = vigilanceMatches,
                                    medications = medications,
                                    filters = vigilanceFilters,
                                    settings = vigilanceSettings,
                                    currentUser = vigilanceUser,
                                    isAdmin = vigilanceAdminState.isAdmin,
                                    statusBanner = vigilanceBanner,
                                    onUpdateFilters = { vigilanceViewModel.updateFilters(it) },
                                    onClearFilters = { vigilanceViewModel.clearFilters() },
                                    onRefresh = { vigilanceViewModel.refreshVigilance() },
                                    onToggleAutoWatch = { enabled ->
                                        vigilanceViewModel.updateSettings { it.copy(globalWatchEnabled = enabled) }
                                    },
                                    onSelectFamilyProfile = { profile ->
                                        vigilanceViewModel.updateSettings { it.copy(activeFamilyProfileFilter = profile) }
                                    },
                                    onAlertClick = { alertId ->
                                        navController.navigate("vigilance_detail/$alertId")
                                    },
                                    onMarkAlertRead = { vigilanceViewModel.markAlertRead(it) },
                                    onDismissAlert = { vigilanceViewModel.dismissAlert(it) },
                                    onOpenSettings = { navController.navigate("vigilance_settings") },
                                    onOpenAdmin = { navController.navigate("vigilance_admin") },
                                    onSignInGoogle = {
                                        viewModel.markExternalActivityLaunched()
                                        vigilanceViewModel.signInWithGoogle(this@MainActivity)
                                    },
                                    onSignOutGoogle = { vigilanceViewModel.signOutGoogle(this@MainActivity) },
                                    onDismissBanner = { vigilanceViewModel.clearBanner() },
                                    catalogMetadata = vigilanceCatalogMetadata
                                )
                            }

                            composable(
                                route = "vigilance_detail/{alertId}",
                                arguments = listOf(navArgument("alertId") { type = NavType.StringType })
                            ) { backStackEntry ->
                                val alertId = backStackEntry.arguments?.getString("alertId").orEmpty()
                                val detailAlert by vigilanceViewModel.repository.observeAlert(alertId)
                                    .collectAsStateWithLifecycle(initialValue = allVigilanceAlertsWithHistory.firstOrNull { it.alertId == alertId })
                                val detailMatches by vigilanceViewModel.repository.observeMatchesForAlert(alertId)
                                    .collectAsStateWithLifecycle(initialValue = vigilanceMatches.filter { it.alertId == alertId })
                                val relatedAlerts = remember(detailAlert, allVigilanceAlertsWithHistory) {
                                    val target = detailAlert ?: return@remember emptyList()
                                    val keys = (target.substanceIds + target.activeIngredients)
                                        .map { MedicationIdentifier.normalizeText(it) }
                                        .filter { it.isNotBlank() }
                                        .toSet()
                                    if (keys.isEmpty()) emptyList()
                                    else allVigilanceAlertsWithHistory.filter { other ->
                                        other.alertId != target.alertId &&
                                            (other.substanceIds + other.activeIngredients)
                                                .map { MedicationIdentifier.normalizeText(it) }
                                                .any { it in keys }
                                    }
                                }
                                AlertDetailScreen(
                                    alert = detailAlert,
                                    matches = detailMatches,
                                    onBack = { navController.popBackStack() },
                                    onMarkRead = { vigilanceViewModel.markAlertRead(it) },
                                    onDismissAlert = { vigilanceViewModel.dismissAlert(it) },
                                    onConfirmBatchNumber = { medId, batch ->
                                        vigilanceViewModel.confirmBatchNumber(medId, batch)
                                    },
                                    relatedAlerts = relatedAlerts,
                                    onOpenRelatedAlert = { targetId ->
                                        navController.navigate("vigilance_detail/$targetId")
                                    }
                                )
                            }

                            composable("vigilance_settings") {
                                VigilanceSettingsScreen(
                                    settings = vigilanceSettings,
                                    currentUser = vigilanceUser,
                                    isAdmin = vigilanceAdminState.isAdmin,
                                    isRefreshing = vigilanceSummary.isRefreshing,
                                    onUpdateSettings = { vigilanceViewModel.updateSettings(it) },
                                    onSyncNow = { vigilanceViewModel.refreshVigilance() },
                                    onSignInGoogle = {
                                        viewModel.markExternalActivityLaunched()
                                        vigilanceViewModel.signInWithGoogle(this@MainActivity)
                                    },
                                    onSignOutGoogle = { vigilanceViewModel.signOutGoogle(this@MainActivity) },
                                    onOpenAdminConsole = { navController.navigate("vigilance_admin") },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable("vigilance_admin") {
                                VigilanceAdminScreen(
                                    adminState = vigilanceAdminState,
                                    sources = vigilanceSources,
                                    currentUser = vigilanceUser,
                                    onLoadAdminData = { vigilanceViewModel.loadAdminData() },
                                    onToggleSource = { sourceId, enabled, freq ->
                                        vigilanceViewModel.toggleRemoteSource(sourceId, enabled, freq)
                                    },
                                    onResolveReview = { item, status, cis, cip, prio, note ->
                                        vigilanceViewModel.resolveReviewItem(item, status, cis, cip, prio, note)
                                    },
                                    onSignInGoogle = {
                                        viewModel.markExternalActivityLaunched()
                                        vigilanceViewModel.signInWithGoogle(this@MainActivity)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable("scan") {
                                AiScanScreen(
                                    onAddMedication = { name, dosage, form, colorHex, instructions, times, stock ->
                                        viewModel.addMedication(name, dosage, form, colorHex, instructions, times, stock)
                                    },
                                    onExternalPickerLaunched = { viewModel.markExternalActivityLaunched() },
                                    onEvaluatePreviewVigilance = { draft ->
                                        vigilanceViewModel.repository.evaluateAlertsForPreviewMedication(draft)
                                    },
                                    onOpenVigilanceAlert = { alertId ->
                                        navController.navigate("vigilance_detail/$alertId")
                                    },
                                    onAddMedicationDetailed = { name, dosage, form, colorHex, instructions, times, stock, cis, cip13, dci, route, batch, expiry ->
                                        viewModel.addMedicationWithVigilance(
                                            name = name,
                                            dosage = dosage,
                                            form = form,
                                            colorHex = colorHex,
                                            instructions = instructions,
                                            timesOfDay = times,
                                            stockQuantity = stock,
                                            cisCode = cis,
                                            cip13Code = cip13,
                                            activeIngredient = dci,
                                            administrationRoute = route,
                                            batchNumber = batch,
                                            expiryDate = expiry
                                        )
                                    },
                                    existingMedications = medications,
                                    onApplyPrescriptionPlan = { additions, updates, archiveIds ->
                                        viewModel.applyPrescriptionPlan(additions, updates, archiveIds)
                                    },
                                    onNavigateToDashboard = {
                                        navController.navigate("dashboard") { launchSingleTop = true }
                                    },
                                    onNavigateToMedications = {
                                        navController.navigate("medications") { launchSingleTop = true }
                                    }
                                )
                            }

                            composable("assistant") {
                                PharmacistAssistantScreen(
                                    medications = medications,
                                    onAddMedication = { name, dosage, form, colorHex, instructions, times, stock ->
                                        viewModel.addMedication(name, dosage, form, colorHex, instructions, times, stock)
                                    }
                                )
                            }

                            composable("medications") {
                                MedicationsScreen(
                                    medications = medications,
                                    matches = vigilanceMatches,
                                    onAddClick = { showQuickAddSheet = true },
                                    onDeleteClick = { viewModel.deleteMedication(it) },
                                    onAddStock = { id, amount -> viewModel.addStock(id, amount) },
                                    onOpenVigilanceForMedication = { medId ->
                                        vigilanceViewModel.updateFilters {
                                            it.copy(
                                                selectedTab = VigilanceTab.MY_ALERTS,
                                                selectedMedicationId = medId
                                            )
                                        }
                                        navController.navigate("vigilance") { launchSingleTop = true }
                                    },
                                    alerts = allVigilanceAlerts,
                                    lastSyncAtMs = maxOf(
                                        vigilanceSettings.lastLocalSyncAtMs,
                                        vigilanceSettings.lastCloudSyncAtMs
                                    ),
                                    lastSyncError = vigilanceSettings.lastSyncError,
                                    onOpenVigilanceAlert = { alertId ->
                                        navController.navigate("vigilance_detail/$alertId")
                                    }
                                )
                            }

                            composable("adherence") {
                                AdherenceReportScreen(
                                    allLogs = allLogs,
                                    requireBiometricForExport = requireBiometricForSensitiveActions,
                                    onSetAuthenticating = { viewModel.setAuthenticating(it) },
                                    onExternalPickerLaunched = { viewModel.markExternalActivityLaunched() }
                                )
                            }

                            composable("sync") {
                                CloudSyncScreen(
                                    syncPayload = syncPayload,
                                    serializedArchive = serializedArchive,
                                    syncMessage = syncMessage,
                                    backupBusy = backupBusy,
                                    pendingRestorePreview = pendingRestorePreview,
                                    isBiometricLockEnabled = isBiometricLockEnabled,
                                    autoLockTimeoutSeconds = autoLockTimeoutSeconds,
                                    requireBiometricForSensitiveActions = requireBiometricForSensitiveActions,
                                    hideAppPreviewInRecents = hideAppPreviewInRecents,
                                    isMasterKeyVaultEnabled = isMasterKeyVaultEnabled,
                                    vaultUnlockedPassphrase = vaultUnlockedPassphrase,
                                    rgpdConsentAcceptedAtMs = rgpdConsentAcceptedAtMs,
                                    lastLocalBackupMs = lastLocalBackupMs,
                                    lastSovereignSyncMs = lastSovereignSyncMs,
                                    sovereignWebDavUrl = sovereignWebDavUrl,
                                    sovereignWebDavUsername = sovereignWebDavUsername,
                                    onSetBiometricLockEnabled = { viewModel.setBiometricLockEnabled(it) },
                                    onSetAutoLockTimeoutSeconds = { viewModel.setAutoLockTimeoutSeconds(it) },
                                    onSetRequireBiometricForSensitiveActions = {
                                        viewModel.setRequireBiometricForSensitiveActions(it)
                                    },
                                    onSetHideAppPreviewInRecents = { viewModel.setHideAppPreviewInRecents(it) },
                                    onLockAppNow = { viewModel.lockApp() },
                                    onSavePassphraseToVault = { viewModel.savePassphraseToVault(it) },
                                    onUnlockPassphraseFromVault = { viewModel.unsealVaultIfAvailable() },
                                    onClearVault = { viewModel.clearPassphraseVault() },
                                    onGenerateBackup = { viewModel.generateE2EEBackup(it) },
                                    onExportLocalUri = { pass, uri ->
                                        viewModel.exportEncryptedArchiveToUri(pass, uri)
                                    },
                                    onInspectLocalUri = { pass, uri ->
                                        viewModel.inspectAndDecryptLocalUri(pass, uri)
                                    },
                                    onInspectRawArchive = { pass, raw ->
                                        viewModel.inspectAndDecryptRawArchive(pass, raw)
                                    },
                                    onConfirmRestore = { replace -> viewModel.confirmRestore(replace) },
                                    onDismissRestorePreview = { viewModel.dismissRestorePreview() },
                                    onUploadWebDav = { pass, url, user, pwd ->
                                        viewModel.uploadToSovereignWebDav(pass, url, user, pwd)
                                    },
                                    onDownloadWebDav = { pass, url, user, pwd ->
                                        viewModel.downloadFromSovereignWebDav(pass, url, user, pwd)
                                    },
                                    onAcceptRgpdConsent = { viewModel.acceptRgpdConsent() },
                                    onEraseAllHealthData = { viewModel.eraseAllHealthData() },
                                    onExternalPickerLaunched = { viewModel.markExternalActivityLaunched() },
                                    onSetAuthenticating = { viewModel.setAuthenticating(it) },
                                    onClearMessage = { viewModel.clearSyncMessage() }
                                )
                                }
                            }
                        }
                        }

                        if (showQuickAddSheet) {
                            QuickAddSheet(
                                onDismiss = { showQuickAddSheet = false },
                                onAdd = { name, dosage, form, colorHex, instructions, times, stock ->
                                    viewModel.addMedication(name, dosage, form, colorHex, instructions, times, stock)
                                }
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}
