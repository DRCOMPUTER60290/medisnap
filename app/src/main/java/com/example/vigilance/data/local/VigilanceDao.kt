package com.example.vigilance.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceAlertMatchEntity
import com.example.vigilance.model.VigilanceSourceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VigilanceDao {

    @Query("SELECT * FROM vigilance_alerts WHERE isActive = 1 AND isDismissed = 0 ORDER BY sourcePublicationDate DESC")
    fun observeActiveAlerts(): Flow<List<VigilanceAlertEntity>>

    @Query("SELECT * FROM vigilance_alerts WHERE isDismissed = 0 ORDER BY isActive DESC, sourcePublicationDate DESC")
    fun observeAllAlertsWithHistory(): Flow<List<VigilanceAlertEntity>>

    @Query("SELECT * FROM vigilance_alerts WHERE isActive = 1 ORDER BY sourcePublicationDate DESC")
    suspend fun getAllActiveAlertsList(): List<VigilanceAlertEntity>

    @Query("SELECT * FROM vigilance_alerts ORDER BY isActive DESC, sourcePublicationDate DESC")
    suspend fun getAllAlertsList(): List<VigilanceAlertEntity>

    @Query("DELETE FROM vigilance_alerts WHERE alertId = :alertId")
    suspend fun deleteAlertById(alertId: String)

    @Query("SELECT * FROM vigilance_alerts WHERE alertId = :alertId LIMIT 1")
    suspend fun getAlertById(alertId: String): VigilanceAlertEntity?

    @Query("SELECT * FROM vigilance_alerts WHERE alertId = :alertId LIMIT 1")
    fun observeAlertById(alertId: String): Flow<VigilanceAlertEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlerts(alerts: List<VigilanceAlertEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlert(alert: VigilanceAlertEntity)

    @Query("UPDATE vigilance_alerts SET isRead = 1 WHERE alertId = :alertId")
    suspend fun markAlertRead(alertId: String)

    @Query("UPDATE vigilance_alerts SET isDismissed = 1, isRead = 1 WHERE alertId = :alertId")
    suspend fun dismissAlert(alertId: String)

    @Query("SELECT * FROM vigilance_sources ORDER BY name ASC")
    fun observeSources(): Flow<List<VigilanceSourceEntity>>

    @Query("SELECT * FROM vigilance_sources ORDER BY name ASC")
    suspend fun getSourcesList(): List<VigilanceSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSources(sources: List<VigilanceSourceEntity>)

    @Query("SELECT * FROM vigilance_alert_matches ORDER BY matchedAtMs DESC")
    fun observeAllMatches(): Flow<List<VigilanceAlertMatchEntity>>

    @Query("SELECT * FROM vigilance_alert_matches WHERE alertId = :alertId")
    fun observeMatchesForAlert(alertId: String): Flow<List<VigilanceAlertMatchEntity>>

    @Query("SELECT * FROM vigilance_alert_matches")
    suspend fun getAllMatchesList(): List<VigilanceAlertMatchEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMatches(matches: List<VigilanceAlertMatchEntity>)

    @Query("DELETE FROM vigilance_alert_matches WHERE medicationId = :medicationId")
    suspend fun deleteMatchesForMedication(medicationId: Int)

    @Query("UPDATE vigilance_alert_matches SET notified = 1 WHERE matchKey = :matchKey")
    suspend fun markMatchNotified(matchKey: String)

    @Query("DELETE FROM vigilance_alert_matches")
    suspend fun deleteAllMatches()
}
