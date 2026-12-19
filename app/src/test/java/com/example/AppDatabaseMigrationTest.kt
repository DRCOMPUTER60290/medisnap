package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppDatabaseMigrationTest {

    @Test
    fun `migration 1 to 2 preserves all existing medications and logs and creates vigilance tables`() {
        runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_${System.currentTimeMillis()}.db"
        context.deleteDatabase(dbName)

        // Create raw v1 SQLite schema matching pre-Vigilance AppDatabase v1
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS medications (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                name TEXT NOT NULL,
                                dosage TEXT NOT NULL,
                                form TEXT NOT NULL,
                                colorHex TEXT NOT NULL,
                                instructions TEXT NOT NULL,
                                timesOfDay TEXT NOT NULL,
                                stockQuantity INTEGER NOT NULL,
                                lowStockThreshold INTEGER NOT NULL,
                                archived INTEGER NOT NULL,
                                createdAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS medication_logs (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                medicationId INTEGER NOT NULL,
                                medicationName TEXT NOT NULL,
                                dosage TEXT NOT NULL,
                                timeSlot TEXT NOT NULL,
                                scheduledDateEpochDay INTEGER NOT NULL,
                                scheduledTimeMs INTEGER NOT NULL,
                                takenTimeMs INTEGER,
                                status TEXT NOT NULL,
                                notes TEXT
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO medications (id, name, dosage, form, colorHex, instructions, timesOfDay, stockQuantity, lowStockThreshold, archived, createdAt)
                            VALUES (42, 'Kardegic', '75 mg', 'Sachet', '#F59E0B', 'A midi', '12:00', 28, 7, 0, 1700000000000)
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO medication_logs (id, medicationId, medicationName, dosage, timeSlot, scheduledDateEpochDay, scheduledTimeMs, takenTimeMs, status, notes)
                            VALUES (100, 42, 'Kardegic', '75 mg', '12:00', 20100, 1700000000000, 1700000005000, 'TAKEN', 'Note historique')
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        // Reopen with Room v2 and MIGRATION_1_2
        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        val meds = roomDb.medicationDao().getAllActiveList()
        val logs = roomDb.medicationLogDao().getAllLogsList()

        assertEquals(1, meds.size)
        assertEquals(42, meds[0].id)
        assertEquals("Kardegic", meds[0].name)
        assertEquals("75 mg", meds[0].dosage)
        assertEquals("Moi", meds[0].familyProfileName)
        assertEquals("UNLINKED", meds[0].matchConfidence)

        assertEquals(1, logs.size)
        assertEquals(100L, logs[0].id)
        assertEquals("Note historique", logs[0].notes)

        assertTrue(roomDb.vigilanceDao().getSourcesList().isEmpty())
        assertTrue(roomDb.drugReferenceDao().getAllReferencesList().isEmpty())
        roomDb.close()
        context.deleteDatabase(dbName)
        }
    }
}
