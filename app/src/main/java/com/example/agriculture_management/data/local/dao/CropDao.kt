package com.example.agriculture_management.data.local.dao

import androidx.room.*
import com.example.agriculture_management.data.local.entity.CropEntity
import com.example.agriculture_management.domain.model.CropOption
import kotlinx.coroutines.flow.Flow

@Dao
interface CropDao {
    @Query("""
        SELECT id, farmId, name, COALESCE(variety, '') AS variety, growthDays, note, photoUri
        FROM crops
        WHERE farmId = :farmId AND archived = 0
        ORDER BY name
    """)
    fun observeCrops(farmId: String): Flow<List<CropOption>>

    @Query("""
        SELECT id, farmId, name, COALESCE(variety, '') AS variety, growthDays, note, photoUri
        FROM crops
        WHERE farmId = :farmId AND archived = 1
        ORDER BY updatedAt DESC, name
    """)
    fun observeArchivedCrops(farmId: String): Flow<List<CropOption>>

    @Query("SELECT * FROM crops WHERE id = :id AND archived = 0 LIMIT 1")
    suspend fun findById(id: String): CropEntity?

    @Query("SELECT * FROM crops WHERE id = :id LIMIT 1")
    suspend fun findAnyById(id: String): CropEntity?

    @Query("SELECT * FROM crops WHERE farmId = :farmId AND LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun findByName(farmId: String, name: String): CropEntity?

    @Query("SELECT * FROM crops WHERE farmId = :farmId AND LOWER(TRIM(name)) = LOWER(TRIM(:name)) AND archived = 0 LIMIT 1")
    suspend fun findActiveByName(farmId: String, name: String): CropEntity?

    @Query("SELECT * FROM crops ORDER BY createdAt ASC")
    suspend fun listAll(): List<CropEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(crop: CropEntity)

    @Update
    suspend fun update(crop: CropEntity)

    @Query("UPDATE crops SET archived = 1, updatedAt = :updatedAt WHERE id = :cropId")
    suspend fun archive(cropId: String, updatedAt: Long)

    @Query("UPDATE crops SET archived = 0, updatedAt = :updatedAt WHERE id = :cropId")
    suspend fun unarchive(cropId: String, updatedAt: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDefaults(crops: List<CropEntity>)

    @Query(
        """
        DELETE FROM crops
        WHERE id = :legacyCropId
          AND farmId = :farmId
          AND LOWER(TRIM(name)) = 'khác'
          AND NOT EXISTS (SELECT 1 FROM plantings WHERE cropId = crops.id)
          AND NOT EXISTS (SELECT 1 FROM stock_lots WHERE cropId = crops.id)
        """
    )
    suspend fun deleteUnusedLegacyDefaultCrop(farmId: String, legacyCropId: String)
}
