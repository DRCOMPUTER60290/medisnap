package com.example.vigilance.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "drug_reference")
data class DrugReferenceEntity(
    @PrimaryKey
    val cisCode: String,
    val commercialName: String,
    val activeIngredient: String,
    val substanceId: String,
    val dosage: String,
    val unit: String,
    val pharmaceuticalForm: String,
    val administrationRoute: String,
    val laboratory: String,
    val commercializationStatus: String,
    val ammStatus: String,
    val genericGroup: String,
    val cip7Code: String = "",
    val cip13Code: String = "",
    val noticeUrl: String = "",
    val rcpUrl: String = "",
    val versionTag: String = "BDPM-2026.1",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "drug_reference_versions")
data class DrugReferenceVersionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val cisCode: String,
    val versionTag: String,
    val changeSummary: String,
    val recordedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vigilance_sources")
data class VigilanceSourceEntity(
    @PrimaryKey
    val sourceId: String,
    val name: String,
    val sourceType: String,
    val officialUrl: String,
    val enabled: Boolean = true,
    val frequencyHours: Int = 24,
    val status: String = SourceHealthStatus.HEALTHY.name,
    val consecutiveFailures: Int = 0,
    val lastSuccessAtMs: Long = 0L,
    val lastErrorAtMs: Long = 0L,
    val lastErrorMessage: String = "",
    val etag: String = "",
    val lastModified: String = ""
)

@Entity(tableName = "vigilance_alerts")
data class VigilanceAlertEntity(
    @PrimaryKey
    val alertId: String,
    val sourceId: String,
    val sourceName: String,
    val sourceType: String,
    val sourceUrl: String,
    val sourceDocumentId: String,
    val sourcePublicationDate: Long,
    val sourceUpdateDate: Long,
    val fetchedAt: Long,
    val title: String,
    val originalTitle: String,
    val summary: String,
    val evidenceReferencesPipe: String = "",
    val category: String,
    val priority: String,
    val regulatoryStatus: String,
    val medicationNamesPipe: String = "",
    val activeIngredientsPipe: String = "",
    val substanceIdsPipe: String = "",
    val cisCodesPipe: String = "",
    val cip13CodesPipe: String = "",
    val strengthsPipe: String = "",
    val pharmaceuticalFormsPipe: String = "",
    val administrationRoutesPipe: String = "",
    val affectedBatchNumbersPipe: String = "",
    val affectedExpiryDatesPipe: String = "",
    val affectedPopulationsPipe: String = "",
    val reportedRisks: String = "",
    val officialInstructions: String = "",
    val geographicScope: String = "France",
    val verificationStatus: String = VerificationStatus.OFFICIAL_VERIFIED.name,
    val reviewedBy: String = "",
    val reviewedAtMs: Long = 0L,
    val contentHash: String,
    val revisionNumber: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isActive: Boolean = true,
    val isRead: Boolean = false,
    val isDismissed: Boolean = false,
    val therapeuticDomain: String = "",
    val prescrireYear: Int = 0,
    val prescrireStatusChange: String = ""
) {
    fun splitPipe(raw: String): List<String> =
        raw.split("|").map { it.trim() }.filter { it.isNotEmpty() }

    val evidenceReferences: List<String> get() = splitPipe(evidenceReferencesPipe)
    val medicationNames: List<String> get() = splitPipe(medicationNamesPipe)
    val activeIngredients: List<String> get() = splitPipe(activeIngredientsPipe)
    val substanceIds: List<String> get() = splitPipe(substanceIdsPipe)
    val cisCodes: List<String> get() = splitPipe(cisCodesPipe)
    val cip13Codes: List<String> get() = splitPipe(cip13CodesPipe)
    val strengths: List<String> get() = splitPipe(strengthsPipe)
    val pharmaceuticalForms: List<String> get() = splitPipe(pharmaceuticalFormsPipe)
    val administrationRoutes: List<String> get() = splitPipe(administrationRoutesPipe)
    val affectedBatchNumbers: List<String> get() = splitPipe(affectedBatchNumbersPipe)
    val affectedExpiryDates: List<String> get() = splitPipe(affectedExpiryDatesPipe)
    val affectedPopulations: List<String> get() = splitPipe(affectedPopulationsPipe)

    val categoryEnum: AlertCategory get() = AlertCategory.fromRaw(category)
    val priorityEnum: AlertPriority get() = AlertPriority.fromRaw(priority)
    val verificationEnum: VerificationStatus get() = VerificationStatus.fromRaw(verificationStatus)
}

@Entity(tableName = "vigilance_alert_matches")
data class VigilanceAlertMatchEntity(
    @PrimaryKey
    val matchKey: String,
    val medicationId: Int,
    val medicationName: String,
    val alertId: String,
    val matchLevel: String,
    val matchCriteria: String,
    val matchReason: String,
    val requiresBatchVerification: Boolean = false,
    val requiresRouteVerification: Boolean = false,
    val notified: Boolean = false,
    val matchedAtMs: Long = System.currentTimeMillis()
) {
    val levelEnum: MatchLevel get() = MatchLevel.fromRaw(matchLevel)
}

fun List<String>.toPipeString(): String =
    map { it.trim().replace("|", " ") }.filter { it.isNotEmpty() }.distinct().joinToString("|")
