package com.example.vigilance.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.vigilance.model.DrugReferenceEntity
import com.example.vigilance.model.DrugReferenceVersionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DrugReferenceDao {

    @Query("SELECT * FROM drug_reference ORDER BY commercialName ASC")
    fun observeAllReferences(): Flow<List<DrugReferenceEntity>>

    @Query("SELECT * FROM drug_reference")
    suspend fun getAllReferencesList(): List<DrugReferenceEntity>

    @Query("SELECT * FROM drug_reference WHERE cisCode = :cisCode LIMIT 1")
    suspend fun findByCis(cisCode: String): DrugReferenceEntity?

    @Query("SELECT * FROM drug_reference WHERE cip13Code = :cip13 OR cip7Code = :cip13 LIMIT 1")
    suspend fun findByCip(cip13: String): DrugReferenceEntity?

    @Query("SELECT * FROM drug_reference WHERE LOWER(commercialName) LIKE '%' || LOWER(:query) || '%' OR LOWER(activeIngredient) LIKE '%' || LOWER(:query) || '%' LIMIT 25")
    suspend fun searchByNameOrDci(query: String): List<DrugReferenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReferences(refs: List<DrugReferenceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVersion(version: DrugReferenceVersionEntity)

    @Query("SELECT * FROM drug_reference_versions WHERE cisCode = :cisCode ORDER BY recordedAt DESC")
    suspend fun getVersionsForCis(cisCode: String): List<DrugReferenceVersionEntity>
}
