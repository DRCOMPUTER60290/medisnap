package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.vigilance.data.local.DrugReferenceDao
import com.example.vigilance.data.local.VigilanceDao
import com.example.vigilance.model.DrugReferenceEntity
import com.example.vigilance.model.DrugReferenceVersionEntity
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceAlertMatchEntity
import com.example.vigilance.model.VigilanceSourceEntity

@Database(
    entities = [
        Medication::class,
        MedicationLog::class,
        DrugReferenceEntity::class,
        DrugReferenceVersionEntity::class,
        VigilanceSourceEntity::class,
        VigilanceAlertEntity::class,
        VigilanceAlertMatchEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun medicationDao(): MedicationDao
    abstract fun medicationLogDao(): MedicationLogDao
    abstract fun drugReferenceDao(): DrugReferenceDao
    abstract fun vigilanceDao(): VigilanceDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Préservation stricte des médicaments existants lors du passage en v2
                db.execSQL("ALTER TABLE medications ADD COLUMN cisCode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medications ADD COLUMN cip7Code TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medications ADD COLUMN cip13Code TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medications ADD COLUMN activeIngredient TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medications ADD COLUMN substanceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medications ADD COLUMN administrationRoute TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medications ADD COLUMN laboratory TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medications ADD COLUMN genericGroup TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medications ADD COLUMN batchNumber TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medications ADD COLUMN expiryDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medications ADD COLUMN familyProfileName TEXT NOT NULL DEFAULT 'Moi'")
                db.execSQL("ALTER TABLE medications ADD COLUMN matchConfidence TEXT NOT NULL DEFAULT 'UNLINKED'")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS drug_reference (
                        cisCode TEXT NOT NULL PRIMARY KEY,
                        commercialName TEXT NOT NULL,
                        activeIngredient TEXT NOT NULL,
                        substanceId TEXT NOT NULL,
                        dosage TEXT NOT NULL,
                        unit TEXT NOT NULL,
                        pharmaceuticalForm TEXT NOT NULL,
                        administrationRoute TEXT NOT NULL,
                        laboratory TEXT NOT NULL,
                        commercializationStatus TEXT NOT NULL,
                        ammStatus TEXT NOT NULL,
                        genericGroup TEXT NOT NULL,
                        cip7Code TEXT NOT NULL,
                        cip13Code TEXT NOT NULL,
                        noticeUrl TEXT NOT NULL,
                        rcpUrl TEXT NOT NULL,
                        versionTag TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS drug_reference_versions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        cisCode TEXT NOT NULL,
                        versionTag TEXT NOT NULL,
                        changeSummary TEXT NOT NULL,
                        recordedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS vigilance_sources (
                        sourceId TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        sourceType TEXT NOT NULL,
                        officialUrl TEXT NOT NULL,
                        enabled INTEGER NOT NULL,
                        frequencyHours INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        consecutiveFailures INTEGER NOT NULL,
                        lastSuccessAtMs INTEGER NOT NULL,
                        lastErrorAtMs INTEGER NOT NULL,
                        lastErrorMessage TEXT NOT NULL,
                        etag TEXT NOT NULL,
                        lastModified TEXT NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS vigilance_alerts (
                        alertId TEXT NOT NULL PRIMARY KEY,
                        sourceId TEXT NOT NULL,
                        sourceName TEXT NOT NULL,
                        sourceType TEXT NOT NULL,
                        sourceUrl TEXT NOT NULL,
                        sourceDocumentId TEXT NOT NULL,
                        sourcePublicationDate INTEGER NOT NULL,
                        sourceUpdateDate INTEGER NOT NULL,
                        fetchedAt INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        originalTitle TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        evidenceReferencesPipe TEXT NOT NULL,
                        category TEXT NOT NULL,
                        priority TEXT NOT NULL,
                        regulatoryStatus TEXT NOT NULL,
                        medicationNamesPipe TEXT NOT NULL,
                        activeIngredientsPipe TEXT NOT NULL,
                        substanceIdsPipe TEXT NOT NULL,
                        cisCodesPipe TEXT NOT NULL,
                        cip13CodesPipe TEXT NOT NULL,
                        strengthsPipe TEXT NOT NULL,
                        pharmaceuticalFormsPipe TEXT NOT NULL,
                        administrationRoutesPipe TEXT NOT NULL,
                        affectedBatchNumbersPipe TEXT NOT NULL,
                        affectedExpiryDatesPipe TEXT NOT NULL,
                        affectedPopulationsPipe TEXT NOT NULL,
                        reportedRisks TEXT NOT NULL,
                        officialInstructions TEXT NOT NULL,
                        geographicScope TEXT NOT NULL,
                        verificationStatus TEXT NOT NULL,
                        reviewedBy TEXT NOT NULL,
                        reviewedAtMs INTEGER NOT NULL,
                        contentHash TEXT NOT NULL,
                        revisionNumber INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        isActive INTEGER NOT NULL,
                        isRead INTEGER NOT NULL,
                        isDismissed INTEGER NOT NULL,
                        therapeuticDomain TEXT NOT NULL,
                        prescrireYear INTEGER NOT NULL,
                        prescrireStatusChange TEXT NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS vigilance_alert_matches (
                        matchKey TEXT NOT NULL PRIMARY KEY,
                        medicationId INTEGER NOT NULL,
                        medicationName TEXT NOT NULL,
                        alertId TEXT NOT NULL,
                        matchLevel TEXT NOT NULL,
                        matchCriteria TEXT NOT NULL,
                        matchReason TEXT NOT NULL,
                        requiresBatchVerification INTEGER NOT NULL,
                        requiresRouteVerification INTEGER NOT NULL,
                        notified INTEGER NOT NULL,
                        matchedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "medisnap_database"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
