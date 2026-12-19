package com.example.vigilance.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreVigilanceAlertDto(
    @DocumentId val alertId: String = "",
    val sourceId: String = "",
    val sourceName: String = "",
    val sourceType: String = "ANSM",
    val sourceUrl: String = "",
    val sourceDocumentId: String = "",
    val sourcePublicationDate: Long = 0L,
    val sourceUpdateDate: Long = 0L,
    val fetchedAt: Long = 0L,
    val title: String = "",
    val originalTitle: String = "",
    val summary: String = "",
    val evidenceReferences: List<String> = emptyList(),
    val category: String = AlertCategory.GENERAL_INFORMATION.name,
    val priority: String = AlertPriority.INFORMATION.name,
    val regulatoryStatus: String = "OFFICIAL_DECISION",
    val medicationNames: List<String> = emptyList(),
    val activeIngredients: List<String> = emptyList(),
    val substanceIds: List<String> = emptyList(),
    val cisCodes: List<String> = emptyList(),
    val cip13Codes: List<String> = emptyList(),
    val strengths: List<String> = emptyList(),
    val pharmaceuticalForms: List<String> = emptyList(),
    val administrationRoutes: List<String> = emptyList(),
    val affectedBatchNumbers: List<String> = emptyList(),
    val affectedExpiryDates: List<String> = emptyList(),
    val affectedPopulations: List<String> = emptyList(),
    val reportedRisks: String = "",
    val officialInstructions: String = "",
    val geographicScope: String = "France",
    val verificationStatus: String = VerificationStatus.OFFICIAL_VERIFIED.name,
    val reviewedBy: String = "",
    val reviewedAtMs: Long = 0L,
    val contentHash: String = "",
    val revisionNumber: Long = 1L,
    @get:PropertyName("isActive")
    @PropertyName("isActive")
    val isActive: Boolean = true,
    val therapeuticDomain: String = "",
    val prescrireYear: Long = 0L,
    val prescrireStatusChange: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(existingLocal: VigilanceAlertEntity? = null): VigilanceAlertEntity {
        val createdMs = createdAt?.toDate()?.time ?: existingLocal?.createdAt ?: System.currentTimeMillis()
        val updatedMs = updatedAt?.toDate()?.time ?: existingLocal?.updatedAt ?: createdMs
        return VigilanceAlertEntity(
            alertId = alertId,
            sourceId = sourceId,
            sourceName = sourceName,
            sourceType = sourceType,
            sourceUrl = sourceUrl,
            sourceDocumentId = sourceDocumentId,
            sourcePublicationDate = if (sourcePublicationDate > 0) sourcePublicationDate else createdMs,
            sourceUpdateDate = if (sourceUpdateDate > 0) sourceUpdateDate else updatedMs,
            fetchedAt = if (fetchedAt > 0) fetchedAt else System.currentTimeMillis(),
            title = title,
            originalTitle = originalTitle.ifBlank { title },
            summary = summary,
            evidenceReferencesPipe = evidenceReferences.toPipeString(),
            category = AlertCategory.fromRaw(category).name,
            priority = AlertPriority.fromRaw(priority).name,
            regulatoryStatus = regulatoryStatus,
            medicationNamesPipe = medicationNames.toPipeString(),
            activeIngredientsPipe = activeIngredients.toPipeString(),
            substanceIdsPipe = substanceIds.toPipeString(),
            cisCodesPipe = cisCodes.toPipeString(),
            cip13CodesPipe = cip13Codes.toPipeString(),
            strengthsPipe = strengths.toPipeString(),
            pharmaceuticalFormsPipe = pharmaceuticalForms.toPipeString(),
            administrationRoutesPipe = administrationRoutes.toPipeString(),
            affectedBatchNumbersPipe = affectedBatchNumbers.toPipeString(),
            affectedExpiryDatesPipe = affectedExpiryDates.toPipeString(),
            affectedPopulationsPipe = affectedPopulations.toPipeString(),
            reportedRisks = reportedRisks,
            officialInstructions = officialInstructions,
            geographicScope = geographicScope,
            verificationStatus = VerificationStatus.fromRaw(verificationStatus).name,
            reviewedBy = reviewedBy,
            reviewedAtMs = reviewedAtMs,
            contentHash = contentHash.ifBlank { alertId },
            revisionNumber = revisionNumber.toInt().coerceAtLeast(1),
            createdAt = createdMs,
            updatedAt = updatedMs,
            isActive = isActive,
            isRead = existingLocal?.isRead ?: false,
            isDismissed = existingLocal?.isDismissed ?: false,
            therapeuticDomain = therapeuticDomain,
            prescrireYear = prescrireYear.toInt(),
            prescrireStatusChange = prescrireStatusChange
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreVigilanceSourceDto(
    @DocumentId val sourceId: String = "",
    val name: String = "",
    val sourceType: String = "ANSM",
    val officialUrl: String = "",
    val enabled: Boolean = true,
    val frequencyHours: Long = 24L,
    val status: String = "HEALTHY",
    val consecutiveFailures: Long = 0L,
    val lastSuccessAtMs: Long = 0L,
    val lastErrorAtMs: Long = 0L,
    val lastErrorMessage: String = "",
    val etag: String = "",
    val lastModified: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): VigilanceSourceEntity = VigilanceSourceEntity(
        sourceId = sourceId,
        name = name,
        sourceType = sourceType,
        officialUrl = officialUrl,
        enabled = enabled,
        frequencyHours = frequencyHours.toInt().coerceAtLeast(1),
        status = SourceHealthStatus.fromRaw(status).name,
        consecutiveFailures = consecutiveFailures.toInt().coerceAtLeast(0),
        lastSuccessAtMs = lastSuccessAtMs,
        lastErrorAtMs = lastErrorAtMs,
        lastErrorMessage = lastErrorMessage,
        etag = etag,
        lastModified = lastModified
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreReviewQueueItemDto(
    @DocumentId val reviewId: String = "",
    val alertId: String = "",
    val sourceId: String = "",
    val title: String = "",
    val summary: String = "",
    val category: String = AlertCategory.PHARMACOVIGILANCE_SIGNAL.name,
    val priority: String = AlertPriority.WARNING.name,
    val cisCodes: List<String> = emptyList(),
    val cip13Codes: List<String> = emptyList(),
    val activeIngredients: List<String> = emptyList(),
    val status: String = "PENDING_REVIEW",
    val reason: String = "",
    val reviewedBy: String = "",
    val reviewNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreSyncLogDto(
    @DocumentId val logId: String = "",
    val sourceId: String = "",
    val level: String = "INFO",
    val message: String = "",
    val httpStatus: Long = 0L,
    val durationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreVigilanceConfigDto(
    @DocumentId val configId: String = "global",
    val geminiDailyTokenBudget: Long = 200_000L,
    val geminiTokensUsedToday: Long = 0L,
    val circuitBreakerOpen: Boolean = false,
    val defaultBackoffMinutes: Long = 5L,
    val adminAlertEmail: String = "drcomputer60290@gmail.com",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
