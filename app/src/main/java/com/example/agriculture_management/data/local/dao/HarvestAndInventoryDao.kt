package com.example.agriculture_management.data.local.dao

import com.example.agriculture_management.data.local.entity.SupplyMove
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
    val photoUri: String? = null,
    val lotId: String? = null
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

data class Origin(
    val farm: String,
    val plot: String?,
    val planted: String?,
    val harvest: Long?,
    val careCount: Int,
    val cropName: String? = null,
    val lotCode: String? = null,
    val receivedAt: Long? = null,
    val expiresOn: String? = null
)

@Dao
interface HarvestAndInventoryDao {
    @Query("""SELECT f.name AS farm, p.name AS plot, v.plantedOn AS planted,
        h.harvestedAt AS harvest,
        (SELECT COUNT(*) FROM activities a WHERE a.plantingId=v.id AND a.type != 'HARVEST' AND a.performedAt<=h.harvestedAt) AS careCount,
        c.name AS cropName, l.lotCode AS lotCode, l.receivedAt AS receivedAt, l.expiresOn AS expiresOn
        FROM stock_lots l JOIN farms f ON f.id=l.farmId
        LEFT JOIN crops c ON c.id=l.cropId
        LEFT JOIN harvests h ON h.id=l.harvestId
        LEFT JOIN plantings v ON v.id=h.plantingId
        LEFT JOIN plots p ON p.id=v.plotId AND p.farmId=l.farmId
        WHERE l.id=:lotId AND l.farmId=:farmId""")
    suspend fun origin(farmId: String, lotId: String): Origin?

    @Query("SELECT * FROM supply_moves WHERE farmId=:farmId ORDER BY occurredAt DESC, rowid DESC")
    fun supplies(farmId: String): Flow<List<SupplyMove>>

    @Query("SELECT * FROM supply_moves")
    suspend fun allSupplies(): List<SupplyMove>

    @Query("SELECT COALESCE(SUM(milli),0) FROM supply_moves WHERE farmId=:farmId AND name=:name AND unit=:unit")
    suspend fun balance(farmId: String, name: String, unit: String): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSupply(move: SupplyMove)

    @Query("""SELECT COUNT(*) FROM stock_lots l
        WHERE l.farmId=:farmId AND l.expiresOn <= :until AND
        (SELECT SUM(quantityDeltaGrams) FROM stock_movements WHERE lotId=l.id)>0""")
    suspend fun nearExpiry(farmId: String, until: String): Int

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
        WHERE sl.farmId = :farmId AND c.name = :cropName AND (sl.expiresOn IS NULL OR sl.expiresOn >= :soldDay)
          AND sl.receivedAt < :soldDayEndMillis
        GROUP BY sl.id, sl.lotCode, sl.cropId, c.name, sl.receivedAt
        HAVING COALESCE(SUM(sm.quantityDeltaGrams), 0) > 0
        ORDER BY sl.expiresOn IS NULL, sl.expiresOn ASC, sl.receivedAt ASC
        """
    )
    suspend fun findAvailableLotsFifo(
        farmId: String,
        cropName: String,
        soldDay: String = java.time.LocalDate.now().toString(),
        soldDayEndMillis: Long = java.time.LocalDate.parse(soldDay).plusDays(1)
            .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    ): List<AvailableLotRow>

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
               h.photoUri AS photoUri,
               (SELECT sl.id FROM stock_lots sl WHERE sl.harvestId = h.id ORDER BY sl.createdAt ASC LIMIT 1) AS lotId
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
        ORDER BY sl.expiresOn IS NULL, sl.expiresOn ASC, sl.receivedAt ASC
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
