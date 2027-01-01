package com.example.agriculture_management.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.agriculture_management.data.local.entity.PlotCropZoneEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlotCropZoneDao {
    @Query("""
        SELECT z.* FROM plot_crop_zones z
        JOIN plots p ON p.id = z.plotId
        WHERE p.farmId = :farmId AND p.archived = 0
        ORDER BY z.plotId
    """)
    fun observeForFarm(farmId: String): Flow<List<PlotCropZoneEntity>>

    @Query("SELECT * FROM plot_crop_zones ORDER BY plotId")
    suspend fun listAll(): List<PlotCropZoneEntity>

    @Query("SELECT * FROM plot_crop_zones WHERE plotId = :plotId LIMIT 1")
    suspend fun find(plotId: String): PlotCropZoneEntity?

    @Upsert
    suspend fun upsert(row: PlotCropZoneEntity)

    @Query("DELETE FROM plot_crop_zones WHERE plotId = :plotId")
    suspend fun delete(plotId: String)
}
