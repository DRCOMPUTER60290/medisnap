package com.example.vigilance.data.remote

import android.content.Context
import com.example.R
import com.example.vigilance.model.DrugReferenceEntity
import com.example.vigilance.model.FirestoreReviewQueueItemDto
import com.example.vigilance.model.FirestoreSyncLogDto
import com.example.vigilance.model.FirestoreVigilanceAlertDto
import com.example.vigilance.model.FirestoreVigilanceConfigDto
import com.example.vigilance.model.FirestoreVigilanceSourceDto
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceSourceEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

class VigilanceRemoteDataSource(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    fun isUserSignedIn(): Boolean = auth.currentUser != null

    fun isVerifiedAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
    }

    suspend fun fetchActiveAlerts(existingLocalById: Map<String, VigilanceAlertEntity>): Result<List<VigilanceAlertEntity>> {
        if (auth.currentUser == null) {
            return Result.success(emptyList())
        }
        val path = "vigilance_alerts"
        return try {
            val snap = db.collection(path)
                .whereEqualTo("isActive", true)
                .limit(200)
                .get()
                .await()
            val dtos = snap.toObjects(
                FirestoreVigilanceAlertDto::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(dtos.filter { it.alertId.isNotBlank() }.map { it.toEntity(existingLocalById[it.alertId]) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchEnabledSources(): Result<List<VigilanceSourceEntity>> {
        if (auth.currentUser == null) {
            return Result.success(emptyList())
        }
        val path = "vigilance_sources"
        return try {
            val query = if (isVerifiedAdmin()) {
                db.collection(path).limit(50)
            } else {
                db.collection(path).whereEqualTo("enabled", true).limit(50)
            }
            val snap = query.get().await()
            val dtos = snap.toObjects(
                FirestoreVigilanceSourceDto::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(dtos.filter { it.sourceId.isNotBlank() }.map { it.toEntity() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchPublicDrugReferences(): Result<List<DrugReferenceEntity>> {
        if (auth.currentUser == null) {
            return Result.success(emptyList())
        }
        val path = "drug_reference"
        return try {
            val snap = db.collection(path)
                .whereEqualTo("isActive", true)
                .limit(300)
                .get()
                .await()
            val items = snap.documents.mapNotNull { doc ->
                val cis = doc.getString("cisCode") ?: return@mapNotNull null
                DrugReferenceEntity(
                    cisCode = cis,
                    commercialName = doc.getString("commercialName").orEmpty(),
                    activeIngredient = doc.getString("activeIngredient").orEmpty(),
                    substanceId = (doc.get("substanceIds") as? List<*>)?.firstOrNull()?.toString().orEmpty(),
                    dosage = "",
                    unit = "",
                    pharmaceuticalForm = doc.getString("pharmaceuticalForm").orEmpty(),
                    administrationRoute = doc.getString("administrationRoute").orEmpty(),
                    laboratory = doc.getString("laboratory").orEmpty(),
                    commercializationStatus = doc.getString("commercializationStatus").orEmpty(),
                    ammStatus = doc.getString("ammStatus").orEmpty(),
                    genericGroup = doc.getString("genericGroup").orEmpty(),
                    noticeUrl = doc.getString("noticeUrl").orEmpty(),
                    rcpUrl = doc.getString("rcpUrl").orEmpty(),
                    versionTag = doc.getString("versionTag").orEmpty().ifBlank { "BDPM-CLOUD" },
                    updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.toDate()?.time ?: System.currentTimeMillis()
                )
            }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    // --- Admin Supervision Methods ---

    suspend fun fetchReviewQueue(): Result<List<FirestoreReviewQueueItemDto>> {
        if (!isVerifiedAdmin()) return Result.failure(IllegalStateException("Droits administrateur requis."))
        val path = "vigilance_review_queue"
        return try {
            val snap = db.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .get()
                .await()
            Result.success(
                snap.toObjects(
                    FirestoreReviewQueueItemDto::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchSyncLogs(): Result<List<FirestoreSyncLogDto>> {
        if (!isVerifiedAdmin()) return Result.failure(IllegalStateException("Droits administrateur requis."))
        val path = "vigilance_sync_logs"
        return try {
            val snap = db.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .get()
                .await()
            Result.success(
                snap.toObjects(
                    FirestoreSyncLogDto::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchGlobalConfig(): Result<FirestoreVigilanceConfigDto?> {
        if (!isVerifiedAdmin()) return Result.failure(IllegalStateException("Droits administrateur requis."))
        val path = "vigilance_configuration/global"
        return try {
            val doc = db.document(path).get().await()
            if (!doc.exists()) {
                Result.success(null)
            } else {
                Result.success(
                    doc.toObject(
                        FirestoreVigilanceConfigDto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun updateSourceSettings(sourceId: String, enabled: Boolean, frequencyHours: Int): Result<Unit> {
        if (!isVerifiedAdmin()) return Result.failure(IllegalStateException("Droits administrateur requis."))
        val path = "vigilance_sources/$sourceId"
        return try {
            db.document(path).update(
                mapOf(
                    "enabled" to enabled,
                    "frequencyHours" to frequencyHours.coerceIn(1, 720),
                    "status" to if (enabled) "HEALTHY" else "PAUSED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveReviewQueueItem(
        reviewId: String,
        alertId: String,
        newStatus: String,
        cisCodes: List<String>,
        cip13Codes: List<String>,
        priority: String,
        reviewNote: String
    ): Result<Unit> {
        if (!isVerifiedAdmin()) return Result.failure(IllegalStateException("Droits administrateur requis."))
        val reviewer = auth.currentUser?.email ?: "admin"
        val revPath = "vigilance_review_queue/$reviewId"
        val alertPath = "vigilance_alerts/$alertId"
        return try {
            db.document(revPath).update(
                mapOf(
                    "status" to newStatus,
                    "cisCodes" to cisCodes,
                    "cip13Codes" to cip13Codes,
                    "priority" to priority,
                    "reviewedBy" to reviewer,
                    "reviewNote" to reviewNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val isApproved = newStatus == "APPROVED" || newStatus == "MODIFIED"
            db.document(alertPath).update(
                mapOf(
                    "cisCodes" to cisCodes,
                    "cip13Codes" to cip13Codes,
                    "priority" to priority,
                    "verificationStatus" to if (isApproved) "HUMAN_REVIEWED" else "REJECTED",
                    "reviewedBy" to reviewer,
                    "reviewedAtMs" to System.currentTimeMillis(),
                    "isActive" to isApproved,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, revPath)
            Result.failure(e)
        }
    }

    companion object {
        const val BOOTSTRAP_ADMIN_EMAIL = "drcomputer60290@gmail.com"
    }
}
