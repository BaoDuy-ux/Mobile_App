package com.example.agriculture_management.data.local.dao

import androidx.room.*
import com.example.agriculture_management.data.local.entity.PlantingEntity
import com.example.agriculture_management.domain.model.PlantingSummary
import kotlinx.coroutines.flow.Flow

data class PlantingOrigin(
    val farm: String,
    val plot: String,
    val cropName: String,
    val plantedOn: String,
    val expectedHarvestOn: String,
    val areaM2x100: Long,
    val status: String,
    val careCount: Int,
    val harvestGrams: Long
)

@Dao
interface PlantingDao {
    @Query("""
        SELECT f.name AS farm, p.name AS plot, c.name AS cropName,
               v.plantedOn AS plantedOn, v.expectedHarvestOn AS expectedHarvestOn,
               v.areaM2x100 AS areaM2x100, v.status AS status,
               (SELECT COUNT(*) FROM activities a WHERE a.plantingId = v.id AND UPPER(a.type) != 'HARVEST') AS careCount,
               (SELECT COALESCE(SUM(h.quantityGrams), 0) FROM harvests h WHERE h.plantingId = v.id) AS harvestGrams
        FROM plantings v
        JOIN plots p ON p.id = v.plotId
        JOIN crops c ON c.id = v.cropId
        JOIN farms f ON f.id = p.farmId
        WHERE v.id = :plantingId AND p.farmId = :farmId
    """)
    suspend fun plantingOrigin(farmId: String, plantingId: String): PlantingOrigin?

    @Query("""
        SELECT v.id, v.plotId, v.cropId, c.name AS cropName, v.areaM2x100,
               v.plantedOn, v.expectedHarvestOn, v.status, v.endedOn
        FROM plantings v JOIN crops c ON c.id = v.cropId
        JOIN plots p ON p.id = v.plotId
        WHERE p.farmId = :farmId AND p.archived = 0
          AND v.status IN ('ACTIVE', 'PLANNED') AND v.endedOn IS NULL
        ORDER BY v.plantedOn DESC, v.createdAt DESC, v.id
    """)
    fun observeCurrent(farmId: String): Flow<List<PlantingSummary>>

    @Query("""
        SELECT v.id, v.plotId, v.cropId, c.name AS cropName, v.areaM2x100,
               v.plantedOn, v.expectedHarvestOn, v.status, v.endedOn
        FROM plantings v JOIN crops c ON c.id = v.cropId
        JOIN plots p ON p.id = v.plotId
        WHERE p.farmId = :farmId AND p.archived = 0
          AND (v.status IN ('COMPLETED', 'CANCELLED') OR v.endedOn IS NOT NULL)
        ORDER BY COALESCE(v.endedOn, v.plantedOn) DESC, v.updatedAt DESC, v.id
    """)
    fun observeHistory(farmId: String): Flow<List<PlantingSummary>>

    @Query("SELECT * FROM plantings WHERE id = :plantingId LIMIT 1")
    suspend fun findById(plantingId: String): PlantingEntity?

    // Both current and planned plantings reserve space until explicitly ended.
    @Query("""SELECT COALESCE(SUM(areaM2x100), 0) FROM plantings
        WHERE plotId = :plotId AND status IN ('ACTIVE', 'PLANNED') AND endedOn IS NULL""")
    suspend fun occupiedArea(plotId: String): Long

    @Query("""SELECT COUNT(*) FROM plantings
        WHERE plotId = :plotId AND status IN ('ACTIVE', 'PLANNED') AND endedOn IS NULL""")
    suspend fun countActiveForPlot(plotId: String): Int

    @Query("SELECT COUNT(*) FROM harvests WHERE plantingId = :plantingId")
    suspend fun countHarvestsForPlanting(plantingId: String): Int

    @Query("""
        UPDATE plantings
        SET status = :status, endedOn = :endedOn, updatedAt = :updatedAt
        WHERE id = :plantingId
    """)
    suspend fun updateLifecycleStatus(plantingId: String, status: String, endedOn: String, updatedAt: Long)

    @Query("""
        UPDATE plantings
        SET status = :status, updatedAt = :updatedAt
        WHERE id = :plantingId
    """)
    suspend fun activate(plantingId: String, status: String = "ACTIVE", updatedAt: Long)

    @Query("SELECT * FROM plantings ORDER BY createdAt ASC")
    suspend fun listAll(): List<PlantingEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(planting: PlantingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(planting: PlantingEntity)
}
