package com.example.vigilance.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.model.Medication
import com.example.vigilance.auth.GoogleAuthHelper
import com.example.vigilance.auth.authStateFlow
import com.example.vigilance.data.CatalogSnapshotMetadata
import com.example.vigilance.data.VigilancePreferences
import com.example.vigilance.data.VigilanceRepository
import com.example.vigilance.data.VigilanceSettingsState
import com.example.vigilance.data.remote.VigilanceRemoteDataSource
import com.example.vigilance.matching.MedicationIdentifier
import com.example.vigilance.model.AlertCategory
import com.example.vigilance.model.AlertPriority
import com.example.vigilance.model.FirestoreReviewQueueItemDto
import com.example.vigilance.model.FirestoreSyncLogDto
import com.example.vigilance.model.FirestoreVigilanceConfigDto
import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.SourceHealthStatus
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceAlertMatchEntity
import com.example.vigilance.model.VigilanceSourceEntity
import com.example.vigilance.model.VigilanceSourceType
import com.example.vigilance.notification.VigilanceNotificationManager
import com.example.vigilance.worker.VigilanceSyncWorker
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class VigilanceTab(val label: String) {
    MY_ALERTS("Mes alertes"),
    ALL_ALERTS("Toutes"),
    PRESCRIRE_AVOID("À écarter"),
    RECALLS("Rappels"),
    SHORTAGES("Ruptures"),
    SCIENTIFIC_NEWS("Actualités")
}

data class VigilanceFilterState(
    val selectedTab: VigilanceTab = VigilanceTab.MY_ALERTS,
    val searchQuery: String = "",
    val selectedMedicationId: Int? = null,
    val selectedSubstance: String? = null,
    val selectedPriority: AlertPriority? = null,
    val selectedCategory: AlertCategory? = null,
    val selectedSourceType: VigilanceSourceType? = null,
    val maxAgeDays: Int? = null,
    val unreadOnly: Boolean = false,
    val matchedOnly: Boolean = false,
    val confirmedMedsOnly: Boolean = false,
    val possibleMedsOnly: Boolean = false,
    val includeWithdrawnHistory: Boolean = false,
    val prescrireDomain: String? = null
)

data class VigilanceDashboardSummary(
    val autoWatchEnabled: Boolean = true,
    val lastSyncAtMs: Long = 0L,
    val trackedMedsCount: Int = 0,
    val matchedAlertsCount: Int = 0,
    val unreadAlertsCount: Int = 0,
    val criticalMatchedCount: Int = 0,
    val confirmedMedicationsCount: Int = 0,
    val possibleMedicationsCount: Int = 0,
    val matchedMedicationsCount: Int = 0,
    val unavailableSourcesCount: Int = 0,
    val isRefreshing: Boolean = false
)

data class AdminConsoleState(
    val isAdmin: Boolean = false,
    val isLoading: Boolean = false,
    val reviewQueue: List<FirestoreReviewQueueItemDto> = emptyList(),
    val syncLogs: List<FirestoreSyncLogDto> = emptyList(),
    val globalConfig: FirestoreVigilanceConfigDto? = null,
    val adminMessage: String? = null
)

class VigilanceViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val prefs = VigilancePreferences(application)
    private val remoteDataSource = VigilanceRemoteDataSource(application)
    val repository = VigilanceRepository(
        medicationDao = db.medicationDao(),
        vigilanceDao = db.vigilanceDao(),
        drugReferenceDao = db.drugReferenceDao(),
        prefs = prefs,
        remoteDataSource = remoteDataSource,
        appContext = application
    )

    val settings: StateFlow<VigilanceSettingsState> = prefs.state
    val medications: StateFlow<List<Medication>> = db.medicationDao().getAllActiveMedications()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allAlerts: StateFlow<List<VigilanceAlertEntity>> = repository.activeAlerts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allAlertsWithHistory: StateFlow<List<VigilanceAlertEntity>> = repository.allAlertsWithHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val catalogMetadata: StateFlow<CatalogSnapshotMetadata> = repository.catalogMetadata
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CatalogSnapshotMetadata())
    val allMatches: StateFlow<List<VigilanceAlertMatchEntity>> = repository.matches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sources: StateFlow<List<VigilanceSourceEntity>> = repository.sources
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val currentUser: StateFlow<FirebaseUser?> = Firebase.auth.authStateFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Firebase.auth.currentUser)

    private val _filters = MutableStateFlow(VigilanceFilterState())
    val filters: StateFlow<VigilanceFilterState> = _filters.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _adminState = MutableStateFlow(AdminConsoleState(isAdmin = remoteDataSource.isVerifiedAdmin()))
    val adminState: StateFlow<AdminConsoleState> = _adminState.asStateFlow()

    val dashboardSummary: StateFlow<VigilanceDashboardSummary> = combine(
        settings,
        medications,
        allAlerts,
        allMatches,
        sources,
        _isRefreshing
    ) { values ->
        val s = values[0] as VigilanceSettingsState
        @Suppress("UNCHECKED_CAST")
        val meds = values[1] as List<Medication>
        @Suppress("UNCHECKED_CAST")
        val alerts = values[2] as List<VigilanceAlertEntity>
        @Suppress("UNCHECKED_CAST")
        val matches = values[3] as List<VigilanceAlertMatchEntity>
        @Suppress("UNCHECKED_CAST")
        val src = values[4] as List<VigilanceSourceEntity>
        val refreshing = values[5] as Boolean

        val activeAlertIds = alerts.map { it.alertId }.toSet()
        val relevantMatches = matches.filter {
            it.alertId in activeAlertIds &&
                (it.levelEnum == MatchLevel.CONFIRMED_MATCH ||
                    it.levelEnum == MatchLevel.POSSIBLE_MATCH ||
                    it.levelEnum == MatchLevel.INSUFFICIENT_DATA)
        }
        val matchedAlertIds = relevantMatches.map { it.alertId }.toSet()
        val matchedAlerts = alerts.filter { it.alertId in matchedAlertIds }
        val confirmedMedIds = relevantMatches
            .filter { it.levelEnum == MatchLevel.CONFIRMED_MATCH }
            .map { it.medicationId }
            .toSet()
        val possibleOnlyMedIds = relevantMatches
            .filter { it.levelEnum == MatchLevel.POSSIBLE_MATCH || it.levelEnum == MatchLevel.INSUFFICIENT_DATA }
            .map { it.medicationId }
            .filter { it !in confirmedMedIds }
            .toSet()

        val unavailableCount = src.count {
            it.enabled && (it.status == SourceHealthStatus.UNAVAILABLE.name || it.status == SourceHealthStatus.DEGRADED.name)
        }

        VigilanceDashboardSummary(
            autoWatchEnabled = s.globalWatchEnabled,
            lastSyncAtMs = maxOf(s.lastLocalSyncAtMs, s.lastCloudSyncAtMs),
            trackedMedsCount = meds.size,
            matchedAlertsCount = matchedAlerts.size,
            unreadAlertsCount = matchedAlerts.count { !it.isRead },
            criticalMatchedCount = matchedAlerts.count { it.priorityEnum == AlertPriority.CRITICAL },
            confirmedMedicationsCount = confirmedMedIds.size,
            possibleMedicationsCount = possibleOnlyMedIds.size,
            matchedMedicationsCount = confirmedMedIds.size + possibleOnlyMedIds.size,
            unavailableSourcesCount = unavailableCount,
            isRefreshing = refreshing
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VigilanceDashboardSummary())

    val filteredAlerts: StateFlow<List<VigilanceAlertEntity>> = combine(
        allAlertsWithHistory,
        allMatches,
        medications,
        _filters,
        settings
    ) { alerts, matches, meds, f, s ->
        val matchesByAlert = matches.groupBy { it.alertId }
        val activeProfileMeds = if (s.activeFamilyProfileFilter == "Tous") meds
        else meds.filter { it.familyProfileName.equals(s.activeFamilyProfileFilter, ignoreCase = true) }
        val profileMedIds = activeProfileMeds.map { it.id }.toSet()

        val now = System.currentTimeMillis()
        val trimmedQuery = f.searchQuery.trim()
        val normQuery = MedicationIdentifier.normalizeText(trimmedQuery)

        alerts.filter { alert ->
            val activeOrHistoryOk = f.includeWithdrawnHistory || alert.isActive
            val alertMatches = matchesByAlert[alert.alertId].orEmpty()
                .filter { it.medicationId in profileMedIds }

            val matchesTab = when (f.selectedTab) {
                VigilanceTab.MY_ALERTS -> alertMatches.isNotEmpty()
                VigilanceTab.ALL_ALERTS -> true
                VigilanceTab.PRESCRIRE_AVOID -> alert.categoryEnum == AlertCategory.DRUG_AVOID ||
                    alert.sourceType == VigilanceSourceType.PRESCRIRE.name
                VigilanceTab.RECALLS -> alert.categoryEnum == AlertCategory.OFFICIAL_RECALL ||
                    alert.categoryEnum == AlertCategory.WITHDRAWAL_SUSPENSION
                VigilanceTab.SHORTAGES -> alert.categoryEnum == AlertCategory.STOCK_SHORTAGE ||
                    alert.categoryEnum == AlertCategory.SUPPLY_TENSION
                VigilanceTab.SCIENTIFIC_NEWS -> alert.categoryEnum == AlertCategory.SCIENTIFIC_PUBLICATION ||
                    alert.categoryEnum == AlertCategory.PHARMACOVIGILANCE_SIGNAL ||
                    alert.categoryEnum == AlertCategory.RECOMMENDATION_UPDATE ||
                    alert.sourceType == VigilanceSourceType.PUBMED.name ||
                    alert.sourceType == VigilanceSourceType.HAS.name
            }

            val queryOk = trimmedQuery.isBlank() || listOf(
                alert.title,
                alert.summary,
                alert.medicationNamesPipe,
                alert.activeIngredientsPipe,
                alert.cisCodesPipe,
                alert.cip13CodesPipe,
                alert.therapeuticDomain,
                alert.geographicScope,
                alert.sourceName
            ).any { field ->
                field.contains(trimmedQuery, ignoreCase = true) ||
                    (normQuery.isNotBlank() && MedicationIdentifier.normalizeText(field).contains(normQuery))
            }

            val medFilterOk = f.selectedMedicationId == null ||
                alertMatches.any { it.medicationId == f.selectedMedicationId }

            val substanceOk = f.selectedSubstance.isNullOrBlank() ||
                alert.activeIngredients.any {
                    it.contains(f.selectedSubstance, ignoreCase = true) ||
                        MedicationIdentifier.normalizeText(it).contains(MedicationIdentifier.normalizeText(f.selectedSubstance))
                }

            val priorityOk = f.selectedPriority == null || alert.priorityEnum == f.selectedPriority
            val categoryOk = f.selectedCategory == null || alert.categoryEnum == f.selectedCategory
            val sourceOk = f.selectedSourceType == null ||
                alert.sourceType.equals(f.selectedSourceType.name, ignoreCase = true)

            val dateOk = f.maxAgeDays == null ||
                (now - alert.sourcePublicationDate) <= f.maxAgeDays * 86_400_000L

            val unreadOk = !f.unreadOnly || !alert.isRead
            val matchedOnlyOk = (!f.matchedOnly && !s.onlyMyMedications) || alertMatches.isNotEmpty()
            val confirmedOk = !f.confirmedMedsOnly || alertMatches.any { it.levelEnum == MatchLevel.CONFIRMED_MATCH }
            val possibleOk = !f.possibleMedsOnly || alertMatches.any {
                it.levelEnum == MatchLevel.POSSIBLE_MATCH || it.levelEnum == MatchLevel.INSUFFICIENT_DATA
            }
            val domainOk = f.prescrireDomain.isNullOrBlank() ||
                alert.therapeuticDomain.equals(f.prescrireDomain, ignoreCase = true)

            activeOrHistoryOk && matchesTab && queryOk && medFilterOk && substanceOk && priorityOk &&
                categoryOk && sourceOk && dateOk && unreadOk && matchedOnlyOk && confirmedOk && possibleOk && domainOk
        }.sortedWith(compareBy<VigilanceAlertEntity> { !it.isActive }
            .thenBy { it.priorityEnum.sortOrder }
            .thenByDescending { it.sourcePublicationDate })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.ensureBundledSeeded()
            repository.runFullSyncAndMatch(syncCloud = true)
        }
        viewModelScope.launch {
            medications
                .map { list ->
                    list.map { "${it.id}|${it.name}|${it.dosage}|${it.cisCode}|${it.cip13Code}|${it.activeIngredient}|${it.batchNumber}|${it.archived}" }
                }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    repository.runFullSyncAndMatch(syncCloud = false)
                }
        }
        viewModelScope.launch {
            currentUser.collect { user ->
                val isAdmin = user != null &&
                    user.isEmailVerified &&
                    user.email.equals(VigilanceRemoteDataSource.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
                _adminState.value = _adminState.value.copy(isAdmin = isAdmin)
                if (user != null) {
                    refreshVigilance(silent = true)
                }
            }
        }
    }

    fun updateFilters(transform: (VigilanceFilterState) -> VigilanceFilterState) {
        _filters.value = transform(_filters.value)
    }

    fun openMyConcernedMedications() {
        _filters.value = _filters.value.copy(
            selectedTab = VigilanceTab.MY_ALERTS,
            confirmedMedsOnly = false,
            possibleMedsOnly = false
        )
    }

    fun clearFilters() {
        _filters.value = VigilanceFilterState(selectedTab = _filters.value.selectedTab)
    }

    fun refreshVigilance(silent: Boolean = false) {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                val summary = repository.runFullSyncAndMatch(syncCloud = true)
                val currentSettings = prefs.current()
                for ((alert, match) in summary.newlyMatchedAlerts) {
                    if (VigilanceNotificationManager.dispatchAlertNotification(getApplication(), alert, match, currentSettings)) {
                        repository.markMatchAsNotified(match.matchKey)
                    }
                }
                if (!silent) {
                    _statusBanner.value = if (summary.syncedFromCloud) {
                        "Vérification terminée : ${summary.totalAlerts} fiches actives, ${summary.matchedCount} correspondance(s) locale(s)."
                    } else {
                        "Vérification locale terminée (${summary.matchedCount} correspondance(s)). Connectez Google pour la sync cloud."
                    }
                }
            } catch (e: Exception) {
                if (!silent) {
                    _statusBanner.value = "Erreur de vérification : ${e.localizedMessage}"
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun markAlertRead(alertId: String) {
        viewModelScope.launch { repository.markAlertRead(alertId) }
    }

    fun dismissAlert(alertId: String) {
        viewModelScope.launch { repository.dismissAlert(alertId) }
    }

    fun confirmBatchNumber(medicationId: Int, batchNumber: String) {
        viewModelScope.launch {
            repository.updateMedicationBatchAndReMatch(medicationId, batchNumber)
            _statusBanner.value = "Numéro de lot mis à jour et vérifié localement."
        }
    }

    fun updateSettings(transform: (VigilanceSettingsState) -> VigilanceSettingsState) {
        prefs.update(transform)
        VigilanceSyncWorker.schedulePeriodic(getApplication())
    }

    fun signInWithGoogle(context: Context) {
        GoogleAuthHelper.launchInteractiveSignIn(
            context = context,
            scope = viewModelScope,
            onSuccess = {
                _statusBanner.value = "Connecté avec Google — synchronisation Vigilance activée."
                refreshVigilance()
                loadAdminData()
            },
            onCancelled = {
                _statusBanner.value = "Connexion Google annulée."
            },
            onError = { msg ->
                _statusBanner.value = msg
            }
        )
    }

    fun signOutGoogle(context: Context) {
        GoogleAuthHelper.signOut(
            context = context,
            scope = viewModelScope,
            onComplete = {
                _statusBanner.value = "Déconnecté du compte Google (mode local préservé)."
            }
        )
    }

    // --- Admin Console ---

    fun loadAdminData() {
        if (!remoteDataSource.isVerifiedAdmin()) return
        viewModelScope.launch {
            _adminState.value = _adminState.value.copy(isLoading = true, adminMessage = null)
            val revRes = remoteDataSource.fetchReviewQueue()
            val logRes = remoteDataSource.fetchSyncLogs()
            val cfgRes = remoteDataSource.fetchGlobalConfig()
            _adminState.value = _adminState.value.copy(
                isLoading = false,
                reviewQueue = revRes.getOrDefault(emptyList()),
                syncLogs = logRes.getOrDefault(emptyList()),
                globalConfig = cfgRes.getOrNull(),
                adminMessage = revRes.exceptionOrNull()?.localizedMessage
            )
        }
    }

    fun toggleRemoteSource(sourceId: String, enabled: Boolean, frequencyHours: Int) {
        viewModelScope.launch {
            remoteDataSource.updateSourceSettings(sourceId, enabled, frequencyHours)
                .onSuccess {
                    _adminState.value = _adminState.value.copy(adminMessage = "Source $sourceId mise à jour.")
                    refreshVigilance(silent = true)
                }
                .onFailure { err ->
                    _adminState.value = _adminState.value.copy(adminMessage = err.localizedMessage)
                }
        }
    }

    fun resolveReviewItem(
        item: FirestoreReviewQueueItemDto,
        newStatus: String,
        cisCsv: String,
        cipCsv: String,
        priority: AlertPriority,
        note: String
    ) {
        viewModelScope.launch {
            val cis = cisCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val cip = cipCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            remoteDataSource.resolveReviewQueueItem(
                reviewId = item.reviewId,
                alertId = item.alertId,
                newStatus = newStatus,
                cisCodes = cis,
                cip13Codes = cip,
                priority = priority.name,
                reviewNote = note
            ).onSuccess {
                _adminState.value = _adminState.value.copy(
                    adminMessage = "Alerte ${item.alertId} mise à jour ($newStatus)."
                )
                loadAdminData()
                refreshVigilance(silent = true)
            }.onFailure { err ->
                _adminState.value = _adminState.value.copy(adminMessage = err.localizedMessage)
            }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }
}
