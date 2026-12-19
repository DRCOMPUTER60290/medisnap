package com.example.vigilance.data

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.MedicationDao
import com.example.data.model.Medication
import com.example.vigilance.data.local.DrugReferenceDao
import com.example.vigilance.data.local.VigilanceDao
import com.example.vigilance.data.remote.VigilanceRemoteDataSource
import com.example.vigilance.matching.DrugMatchingEngine
import com.example.vigilance.matching.MedicationIdentifier
import com.example.vigilance.matching.MedicationResolutionResult
import com.example.vigilance.model.DrugReferenceEntity
import com.example.vigilance.model.DrugReferenceVersionEntity
import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceAlertMatchEntity
import com.example.vigilance.model.VigilanceSourceEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SyncRunSummary(
    val syncedFromCloud: Boolean,
    val totalAlerts: Int,
    val matchedCount: Int,
    val newlyMatchedAlerts: List<Pair<VigilanceAlertEntity, VigilanceAlertMatchEntity>>,
    val errorMessage: String? = null
)

class VigilanceRepository(
    private val medicationDao: MedicationDao,
    private val vigilanceDao: VigilanceDao,
    private val drugReferenceDao: DrugReferenceDao,
    private val prefs: VigilancePreferences,
    private val remoteDataSource: VigilanceRemoteDataSource? = null,
    private val appContext: Context? = null
) {
    private val syncMutex = Mutex()

    constructor(context: Context) : this(
        medicationDao = AppDatabase.getDatabase(context).medicationDao(),
        vigilanceDao = AppDatabase.getDatabase(context).vigilanceDao(),
        drugReferenceDao = AppDatabase.getDatabase(context).drugReferenceDao(),
        prefs = VigilancePreferences(context),
        remoteDataSource = VigilanceRemoteDataSource(context),
        appContext = context.applicationContext
    )

    val activeAlerts: Flow<List<VigilanceAlertEntity>> = vigilanceDao.observeActiveAlerts()
    val allAlertsWithHistory: Flow<List<VigilanceAlertEntity>> = vigilanceDao.observeAllAlertsWithHistory()
    val sources: Flow<List<VigilanceSourceEntity>> = vigilanceDao.observeSources()
    val matches: Flow<List<VigilanceAlertMatchEntity>> = vigilanceDao.observeAllMatches()
    val references: Flow<List<DrugReferenceEntity>> = drugReferenceDao.observeAllReferences()
    val settings: Flow<VigilanceSettingsState> = prefs.state
    val catalogMetadata: Flow<CatalogSnapshotMetadata> = prefs.state.map { s ->
        CatalogSnapshotMetadata(
            snapshotVersion = s.bundledSnapshotVersion.ifBlank { BundledVigilanceData.BUNDLED_SNAPSHOT_VERSION },
            editionYear = s.catalogEditionYear,
            verifiedAtIso = s.catalogSnapshotVerifiedIso,
            expectedTotalEuCount = s.catalogTotalEuCount,
            expectedFranceCount = s.catalogFranceCount,
            withdrawnHistoryCount = s.catalogWithdrawnHistoryCount,
            coverageNote = s.catalogStatusNote
        )
    }

    fun observeAlert(alertId: String): Flow<VigilanceAlertEntity?> =
        vigilanceDao.observeAlertById(alertId)

    fun observeMatchesForAlert(alertId: String): Flow<List<VigilanceAlertMatchEntity>> =
        vigilanceDao.observeMatchesForAlert(alertId)

    suspend fun ensureBundledSeeded() {
        val loaded = BundledVigilanceData.loadCatalogFromAssets(appContext)
        val existingRefs = drugReferenceDao.getAllReferencesList()
        if (existingRefs.isEmpty() || (loaded.loadedFromAssets && prefs.current().bundledSnapshotVersion != loaded.metadata.snapshotVersion)) {
            drugReferenceDao.upsertReferences(loaded.bdpmReferences)
            drugReferenceDao.insertVersion(
                DrugReferenceVersionEntity(
                    cisCode = "ALL",
                    versionTag = "BDPM-2026.1-${loaded.metadata.snapshotVersion}",
                    changeSummary = "Synchronisation du référentiel BDPM et Prescrire ${loaded.metadata.editionYear}"
                )
            )
        }
        val existingSources = vigilanceDao.getSourcesList()
        if (existingSources.isEmpty()) {
            vigilanceDao.upsertSources(BundledVigilanceData.defaultSources)
        }
        val existingAll = vigilanceDao.getAllAlertsList()
        val needsUpgrade = existingAll.isEmpty() ||
            (loaded.loadedFromAssets && prefs.current().bundledSnapshotVersion != loaded.metadata.snapshotVersion)

        if (needsUpgrade) {
            val existingById = existingAll.associateBy { it.alertId }
            val merged = loaded.alerts.map { fresh ->
                val prev = existingById[fresh.alertId]
                if (prev != null) {
                    fresh.copy(
                        isRead = prev.isRead,
                        isDismissed = prev.isDismissed,
                        revisionNumber = maxOf(prev.revisionNumber, fresh.revisionNumber),
                        createdAt = prev.createdAt
                    )
                } else fresh
            }
            if (merged.isNotEmpty()) {
                vigilanceDao.upsertAlerts(merged)
                if (loaded.loadedFromAssets) {
                    vigilanceDao.deleteAlertById("prescrire_2026_trimebutine_note")
                }
            }
            prefs.update {
                it.copy(
                    bundledSnapshotVersion = loaded.metadata.snapshotVersion,
                    catalogEditionYear = loaded.metadata.editionYear,
                    catalogTotalEuCount = loaded.metadata.expectedTotalEuCount,
                    catalogFranceCount = loaded.metadata.expectedFranceCount,
                    catalogWithdrawnHistoryCount = loaded.metadata.withdrawnHistoryCount,
                    catalogSnapshotVerifiedIso = loaded.metadata.verifiedAtIso,
                    catalogStatusNote = loaded.metadata.coverageNote
                )
            }
        }
    }

    /**
     * Applique atomiquement un instantané distant uniquement s'il est valide et non vide ;
     * en cas d'instantané corrompu ou vide, conserve intact le dernier catalogue valide.
     */
    suspend fun applyValidatedCatalogSnapshot(rawJson: String): Result<CatalogSnapshotMetadata> {
        return runCatching {
            val parsed = BundledVigilanceData.parseSnapshotJson(rawJson)
            require(parsed.alerts.isNotEmpty()) { "Instantané vide rejeté." }
            val existingById = vigilanceDao.getAllAlertsList().associateBy { it.alertId }
            val merged = parsed.alerts.map { next ->
                val prev = existingById[next.alertId]
                if (prev != null) {
                    next.copy(
                        isRead = prev.isRead,
                        isDismissed = prev.isDismissed,
                        revisionNumber = if (prev.contentHash != next.contentHash) prev.revisionNumber + 1 else prev.revisionNumber,
                        createdAt = prev.createdAt
                    )
                } else next
            }
            vigilanceDao.upsertAlerts(merged)
            if (parsed.bdpmReferences.isNotEmpty()) {
                drugReferenceDao.upsertReferences(parsed.bdpmReferences)
            }
            prefs.update {
                it.copy(
                    bundledSnapshotVersion = parsed.metadata.snapshotVersion,
                    catalogEditionYear = parsed.metadata.editionYear,
                    catalogTotalEuCount = parsed.metadata.expectedTotalEuCount,
                    catalogFranceCount = parsed.metadata.expectedFranceCount,
                    catalogWithdrawnHistoryCount = parsed.metadata.withdrawnHistoryCount,
                    catalogSnapshotVerifiedIso = parsed.metadata.verifiedAtIso,
                    catalogStatusNote = parsed.metadata.coverageNote,
                    lastSyncError = ""
                )
            }
            runFullSyncAndMatch(syncCloud = false)
            parsed.metadata
        }.onFailure { err ->
            prefs.update {
                it.copy(lastSyncError = "Instantané invalide ignoré (${err.localizedMessage ?: "erreur"}) — cache conservé.")
            }
        }
    }

    /**
     * Enrichit les médicaments existants (avant v2) avec les identifiants BDPM lorsqu'une correspondance non ambiguë existe.
     */
    suspend fun migrateLegacyMedications(): List<Pair<Medication, MedicationResolutionResult>> {
        ensureBundledSeeded()
        val refs = drugReferenceDao.getAllReferencesList()
        val meds = medicationDao.getAllActiveList()
        val ambiguous = mutableListOf<Pair<Medication, MedicationResolutionResult>>()

        for (med in meds) {
            if (med.cisCode.isBlank() && med.cip13Code.isBlank() && med.matchConfidence == "UNLINKED") {
                val res = MedicationIdentifier.resolveMedication(med, refs)
                if (res.confidence == "AMBIGUOUS_NEEDS_USER") {
                    ambiguous.add(med to res)
                    medicationDao.updateMedication(res.resolvedMedication)
                } else if (res.matchedReference != null) {
                    medicationDao.updateMedication(res.resolvedMedication)
                }
            }
        }
        return ambiguous
    }

    suspend fun resolvePreviewForMedication(
        medication: Medication,
        scannedBarcodeRaw: String = ""
    ): MedicationResolutionResult {
        ensureBundledSeeded()
        val refs = drugReferenceDao.getAllReferencesList()
        return MedicationIdentifier.resolveMedication(medication, refs, scannedBarcodeRaw)
    }

    suspend fun evaluateAlertsForPreviewMedication(
        medication: Medication
    ): List<Pair<VigilanceAlertEntity, MatchLevel>> {
        ensureBundledSeeded()
        val alerts = vigilanceDao.getAllActiveAlertsList()
        return alerts.mapNotNull { alert ->
            val eval = DrugMatchingEngine.evaluateMatch(medication, alert)
            if (eval.level == MatchLevel.CONFIRMED_MATCH || eval.level == MatchLevel.POSSIBLE_MATCH) {
                alert to eval.level
            } else null
        }.sortedByDescending { it.second.rank }
    }

    suspend fun runFullSyncAndMatch(syncCloud: Boolean = true): SyncRunSummary = syncMutex.withLock {
        ensureBundledSeeded()
        migrateLegacyMedications()

        var cloudSynced = false
        var syncError: String? = null

        if (syncCloud && remoteDataSource != null && remoteDataSource.isUserSignedIn()) {
            val localMap = vigilanceDao.getAllAlertsList().associateBy { it.alertId }

            remoteDataSource.fetchEnabledSources().onSuccess { remoteSources ->
                if (remoteSources.isNotEmpty()) {
                    vigilanceDao.upsertSources(remoteSources)
                }
            }.onFailure { err ->
                syncError = err.localizedMessage
            }

            remoteDataSource.fetchPublicDrugReferences().onSuccess { remoteRefs ->
                if (remoteRefs.isNotEmpty()) {
                    drugReferenceDao.upsertReferences(remoteRefs)
                }
            }

            remoteDataSource.fetchActiveAlerts(localMap).onSuccess { remoteAlerts ->
                // Ne jamais écraser le catalogue embarqué par une collection cloud vide
                if (remoteAlerts.isNotEmpty()) {
                    vigilanceDao.upsertAlerts(remoteAlerts)
                    cloudSynced = true
                }
            }.onFailure { err ->
                syncError = err.localizedMessage
            }
        }

        val meds = medicationDao.getAllActiveList()
        val alerts = vigilanceDao.getAllActiveAlertsList()
        val previousMatches = vigilanceDao.getAllMatchesList().associateBy { it.matchKey }
        val freshMatches = DrugMatchingEngine.matchAll(meds, alerts).map { candidate ->
            val prev = previousMatches[candidate.matchKey]
            val prevAlert = prev?.let { alerts.firstOrNull { a -> a.alertId == it.alertId } }
            val stillSameRevision = prev != null && prev.notified && prevAlert != null && prev.matchLevel == candidate.matchLevel
            if (stillSameRevision) candidate.copy(notified = true) else candidate
        }

        vigilanceDao.deleteAllMatches()
        if (freshMatches.isNotEmpty()) {
            vigilanceDao.upsertMatches(freshMatches)
        }

        val alertsById = alerts.associateBy { it.alertId }
        val unnotifiedNew = freshMatches
            .filter { !it.notified && (it.levelEnum == MatchLevel.CONFIRMED_MATCH || it.levelEnum == MatchLevel.POSSIBLE_MATCH) }
            .mapNotNull { match ->
                alertsById[match.alertId]?.let { alert -> alert to match }
            }

        val now = System.currentTimeMillis()
        prefs.update {
            it.copy(
                lastLocalSyncAtMs = now,
                lastCloudSyncAtMs = if (cloudSynced) now else it.lastCloudSyncAtMs,
                lastSyncError = syncError.orEmpty()
            )
        }

        return SyncRunSummary(
            syncedFromCloud = cloudSynced,
            totalAlerts = alerts.size,
            matchedCount = freshMatches.count { it.levelEnum == MatchLevel.CONFIRMED_MATCH || it.levelEnum == MatchLevel.POSSIBLE_MATCH },
            newlyMatchedAlerts = unnotifiedNew,
            errorMessage = syncError
        )
    }

    suspend fun markMatchAsNotified(matchKey: String) {
        vigilanceDao.markMatchNotified(matchKey)
    }

    suspend fun markAlertRead(alertId: String) {
        vigilanceDao.markAlertRead(alertId)
    }

    suspend fun dismissAlert(alertId: String) {
        vigilanceDao.dismissAlert(alertId)
    }

    suspend fun updateMedicationBatchAndReMatch(medicationId: Int, batchNumber: String) {
        val meds = medicationDao.getAllActiveList()
        val target = meds.firstOrNull { it.id == medicationId } ?: return
        medicationDao.updateMedication(target.copy(batchNumber = batchNumber.trim()))
        runFullSyncAndMatch(syncCloud = false)
    }

    suspend fun linkMedicationToReference(medicationId: Int, reference: DrugReferenceEntity) {
        val meds = medicationDao.getAllActiveList()
        val target = meds.firstOrNull { it.id == medicationId } ?: return
        medicationDao.updateMedication(
            target.copy(
                cisCode = reference.cisCode,
                cip7Code = reference.cip7Code,
                cip13Code = reference.cip13Code,
                activeIngredient = reference.activeIngredient,
                substanceId = reference.substanceId,
                administrationRoute = reference.administrationRoute,
                laboratory = reference.laboratory,
                genericGroup = reference.genericGroup,
                matchConfidence = "CONFIRMED_USER"
            )
        )
        runFullSyncAndMatch(syncCloud = false)
    }
}
