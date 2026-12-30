package com.example.agriculture_management.data.repository

import androidx.room.withTransaction
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.data.local.entity.PlotCropZoneEntity
import com.example.agriculture_management.platform.clock.AppClock
import com.example.agriculture_management.platform.clock.SystemAppClock
import kotlinx.coroutines.flow.Flow

class PlotCropZoneRepository(
    private val database: FarmDatabase,
    private val clock: AppClock = SystemAppClock
) {
    private val dao = database.plotCropZoneDao()

    fun observe(farmId: String): Flow<List<PlotCropZoneEntity>> = dao.observeForFarm(farmId)

    suspend fun save(
        farmId: String,
        plotId: String,
        rows: Int,
        cols: Int,
        cells: List<String?>
    ): Outcome<PlotCropZoneEntity> {
        if (rows !in SUPPORTED_GRID_RANGE || cols !in SUPPORTED_GRID_RANGE) {
            return Outcome.Rejected(listOf("Lưới gán cây phải từ ${FarmZoningPolicy.MIN_GRID_SIDE}×${FarmZoningPolicy.MIN_GRID_SIDE} đến ${FarmZoningPolicy.MAX_GRID_SIDE}×${FarmZoningPolicy.MAX_GRID_SIDE} ô."))
        }
        if (cells.size != rows * cols) {
            return Outcome.Rejected(listOf("Số ô gán cây không khớp lưới ${rows}×${cols}."))
        }
        val normalized = List(rows * cols) { index -> cells.getOrNull(index)?.trim()?.ifBlank { null } }
        return database.withTransaction {
            val plot = database.plotDao().findAnyById(plotId)
            if (plot == null || plot.farmId != farmId) {
                return@withTransaction Outcome.Rejected(listOf("Thửa đất không còn khả dụng."))
            }
            FarmZoningPolicy.gridError(plot.areaM2, rows, cols)?.let { problem ->
                return@withTransaction Outcome.Rejected(listOf(problem))
            }
            for (cropId in normalized.filterNotNull().distinct()) {
                val crop = database.cropDao().findAnyById(cropId)
                if (crop == null || crop.farmId != farmId) {
                    return@withTransaction Outcome.Rejected(listOf("Loại cây trồng không thuộc nông trại hiện tại."))
                }
            }
            val now = clock.nowEpochMs()
            if (normalized.all { it == null }) {
                dao.delete(plotId)
                return@withTransaction Outcome.Ok(PlotCropZoneEntity(plotId, rows, cols, PlotCropZoneEntity.encode(rows, cols, emptyList()), now))
            }
            val entity = PlotCropZoneEntity(
                plotId = plotId,
                gridRows = rows,
                gridCols = cols,
                cells = PlotCropZoneEntity.encode(rows, cols, normalized),
                updatedAt = now
            )
            dao.upsert(entity)
            Outcome.Ok(entity)
        }
    }

    companion object {
        val SUPPORTED_GRID_RANGE = FarmZoningPolicy.SUPPORTED_GRID_RANGE
    }
}
