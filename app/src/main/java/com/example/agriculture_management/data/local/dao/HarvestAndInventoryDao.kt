package com.example.agriculture_management.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.agriculture_management.data.local.entity.HarvestEntity
import com.example.agriculture_management.data.local.entity.StockLotEntity
import com.example.agriculture_management.data.local.entity.StockMovementEntity
import kotlinx.coroutines.flow.Flow

data class HarvestRecordRow(
    val id: String,
    val plantingId: String,
    val plotId: String,
    val plotName: String,
    val cropId: String,
    val cropName: String,
    val quantityGrams: Long,
    val harvestedAt: Long,
    val note: String,
    val photoUri: String? = null
)

data class CropInventoryBalanceRow(
    val cropId: String,
    val cropName: String,
    val cropPhotoUri: String? = null,
    val totalGrams: Long
) {
    val totalKg: Int get() = (totalGrams / 1000L).toInt()
}

data class AvailableLotRow(
    val lotId: String,
    val lotCode: String,
    val cropId: String,
    val cropName: String,
    val receivedAt: Long,
    val availableGrams: Long
)

data class StockLotDetailRow(
    val lotId: String,
    val lotCode: String,
    val cropId: String,
    val cropName: String,
    val receivedAt: Long,
    val expiresOn: String?,
    val availableGrams: Long
) {
    val availableKg: Int get() = (availableGrams / 1000L).toInt()
}

@Dao
interface HarvestAndInventoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHarvest(harvest: HarvestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockLot(lot: StockLotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockMovement(movement: StockMovementEntity)

    @Query(
        """
        SELECT c.id AS cropId,
               c.name AS cropName,
               c.photoUri AS cropPhotoUri,
               COALESCE(SUM(sm.quantityDeltaGrams), 0) AS totalGrams
        FROM crops c
        LEFT JOIN stock_lots sl ON sl.cropId = c.id AND sl.farmId = :farmId
        LEFT JOIN stock_movements sm ON sm.lotId = sl.id
        WHERE c.farmId = :farmId AND c.archived = 0
        GROUP BY c.id, c.name, c.photoUri
        ORDER BY c.name ASC
        """
    )
    fun observeInventoryByCrop(farmId: String): Flow<List<CropInventoryBalanceRow>>

    @Query(
        """
        SELECT sl.id AS lotId,
               sl.lotCode AS lotCode,
               sl.cropId AS cropId,
               c.name AS cropName,
               sl.receivedAt AS receivedAt,
               COALESCE(SUM(sm.quantityDeltaGrams), 0) AS availableGrams
        FROM stock_lots sl
        INNER JOIN crops c ON c.id = sl.cropId
        LEFT JOIN stock_movements sm ON sm.lotId = sl.id
        WHERE sl.farmId = :farmId AND c.name = :cropName
        GROUP BY sl.id, sl.lotCode, sl.cropId, c.name, sl.receivedAt
        HAVING COALESCE(SUM(sm.quantityDeltaGrams), 0) > 0
        ORDER BY sl.receivedAt ASC
        """
    )
    suspend fun findAvailableLotsFifo(farmId: String, cropName: String): List<AvailableLotRow>

    @Query(
        """
        SELECT h.id AS id,
               h.plantingId AS plantingId,
               p.plotId AS plotId,
               pl.name AS plotName,
               p.cropId AS cropId,
               c.name AS cropName,
               h.quantityGrams AS quantityGrams,
               h.harvestedAt AS harvestedAt,
               h.note AS note,
               h.photoUri AS photoUri
        FROM harvests h
        INNER JOIN plantings p ON p.id = h.plantingId
        INNER JOIN plots pl ON pl.id = p.plotId
        INNER JOIN crops c ON c.id = p.cropId
        WHERE pl.farmId = :farmId
        ORDER BY h.harvestedAt DESC
        """
    )
    fun observeHarvests(farmId: String): Flow<List<HarvestRecordRow>>

    @Query(
        """
        SELECT sl.id AS lotId,
               sl.lotCode AS lotCode,
               sl.cropId AS cropId,
               c.name AS cropName,
               sl.receivedAt AS receivedAt,
               COALESCE(SUM(sm.quantityDeltaGrams), 0) AS availableGrams
        FROM stock_lots sl
        INNER JOIN crops c ON c.id = sl.cropId
        LEFT JOIN stock_movements sm ON sm.lotId = sl.id
        WHERE sl.farmId = :farmId AND sl.cropId = :cropId
        GROUP BY sl.id, sl.lotCode, sl.cropId, c.name, sl.receivedAt
        HAVING COALESCE(SUM(sm.quantityDeltaGrams), 0) > 0
        ORDER BY sl.receivedAt ASC
        """
    )
    suspend fun findAvailableLotsByCropId(farmId: String, cropId: String): List<AvailableLotRow>

    @Query(
        """
        SELECT COALESCE(SUM(sm.quantityDeltaGrams), 0)
        FROM stock_lots sl
        LEFT JOIN stock_movements sm ON sm.lotId = sl.id
        WHERE sl.farmId = :farmId AND sl.cropId = :cropId
        """
    )
    suspend fun getCropAvailableGrams(farmId: String, cropId: String): Long

    @Query(
        """
        SELECT sl.id AS lotId,
               sl.lotCode AS lotCode,
               sl.cropId AS cropId,
               c.name AS cropName,
               sl.receivedAt AS receivedAt,
               sl.expiresOn AS expiresOn,
               COALESCE(SUM(sm.quantityDeltaGrams), 0) AS availableGrams
        FROM stock_lots sl
        INNER JOIN crops c ON c.id = sl.cropId
        LEFT JOIN stock_movements sm ON sm.lotId = sl.id
        WHERE sl.farmId = :farmId
        GROUP BY sl.id, sl.lotCode, sl.cropId, c.name, sl.receivedAt, sl.expiresOn
        ORDER BY sl.receivedAt DESC
        """
    )
    fun observeStockLots(farmId: String): Flow<List<StockLotDetailRow>>

    @Query("SELECT * FROM harvests ORDER BY harvestedAt DESC")
    suspend fun listAllHarvests(): List<HarvestEntity>

    @Query("SELECT * FROM stock_lots ORDER BY receivedAt DESC")
    suspend fun listAllStockLots(): List<StockLotEntity>

    @Query("SELECT * FROM stock_movements ORDER BY occurredAt DESC")
    suspend fun listAllStockMovements(): List<StockMovementEntity>
}
