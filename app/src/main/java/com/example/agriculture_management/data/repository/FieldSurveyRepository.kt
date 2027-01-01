package com.example.agriculture_management.data.repository

import androidx.room.withTransaction
import com.example.agriculture_management.core.EntityId
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.data.local.entity.FieldSurveyEntity
import com.example.agriculture_management.platform.clock.AppClock
import com.example.agriculture_management.platform.clock.SystemAppClock

class FieldSurveyRepository(
    private val database: FarmDatabase,
    private val clock: AppClock = SystemAppClock
) {
    fun observe(farmId: String) = database.fieldSurveyDao().observe(farmId)

    suspend fun delete(farmId: String, id: String) = database.fieldSurveyDao().delete(farmId, id)

    suspend fun record(
        farmId: String,
        plotId: String,
        scores: List<Int?>,
        note: String,
        estimatedKg: Long?,
        moisture: List<Double?> = List(scores.size) { null },
        cropId: String? = null,
        gridRows: Int = 3,
        gridCols: Int = gridRows
    ): Outcome<Unit> {
        val count = gridRows * gridCols
        if (gridRows !in SUPPORTED_GRID_RANGE ||
            gridCols !in SUPPORTED_GRID_RANGE ||
            scores.size != count || moisture.size != count ||
            scores.any { it != null && it !in 0..100 } ||
            moisture.any { it != null && it !in 0.0..100.0 } ||
            (scores.all { it == null } && moisture.all { it == null })
        ) {
            return Outcome.Rejected(listOf("Nhập ít nhất một điểm sức khỏe hoặc số đo độ ẩm hợp lệ từ 0 đến 100."))
        }
        if (estimatedKg != null && estimatedKg <= 0L) {
            return Outcome.Rejected(listOf("Sản lượng dự kiến phải lớn hơn 0 kg."))
        }
        val cleanCropId = cropId?.trim()?.ifBlank { null }
        return database.withTransaction {
            val plot = database.plotDao().findById(plotId)
            if (plot == null || plot.farmId != farmId) {
                return@withTransaction Outcome.Rejected(listOf("Thửa đất không còn khả dụng."))
            }
            FarmZoningPolicy.gridError(plot.areaM2, gridRows, gridCols)?.let { problem ->
                return@withTransaction Outcome.Rejected(listOf(problem))
            }
            if (cleanCropId != null) {
                val crop = database.cropDao().findAnyById(cleanCropId)
                if (crop == null || crop.farmId != farmId) {
                    return@withTransaction Outcome.Rejected(listOf("Loại cây trồng không thuộc nông trại hiện tại."))
                }
            }
            database.fieldSurveyDao().upsert(
                FieldSurveyEntity(
                    id = EntityId.new("survey").value,
                    plotId = plotId,
                    zones = scores.joinToString(",") { it?.toString().orEmpty() },
                    note = note.trim(),
                    estimatedKg = estimatedKg,
                    observedAt = clock.nowEpochMs(),
                    moistureZones = moisture.takeIf { samples -> samples.any { it != null } }
                        ?.joinToString(",") { it?.toString().orEmpty() },
                    cropId = cleanCropId,
                    gridRows = gridRows,
                    gridCols = gridCols
                )
            )
            Outcome.Ok(Unit)
        }
    }

    companion object {
        val SUPPORTED_GRID_RANGE = FarmZoningPolicy.SUPPORTED_GRID_RANGE
    }
}
