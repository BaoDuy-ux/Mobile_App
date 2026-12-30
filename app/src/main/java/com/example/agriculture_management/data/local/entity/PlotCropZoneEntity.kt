package com.example.agriculture_management.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

// One row per plot: which crop is planted in each zone of the survey grid.
@Entity(
    tableName = "plot_crop_zones",
    foreignKeys = [
        ForeignKey(entity = LandPlotEntity::class, parentColumns = ["id"], childColumns = ["plotId"], onDelete = ForeignKey.CASCADE)
    ]
)
data class PlotCropZoneEntity(
    @PrimaryKey val plotId: String,
    val gridRows: Int,
    val gridCols: Int,
    val cells: String,
    val updatedAt: Long
) {
    fun normalizedRows(): Int = gridRows.coerceIn(2, 6)
    fun normalizedCols(): Int = gridCols.coerceIn(2, 6)
    fun zoneCount(): Int = normalizedRows() * normalizedCols()
    fun cropIds(): List<String?> {
        val parsed = cells.split(',').map { it.trim().ifEmpty { null } }
        return List(zoneCount()) { index -> parsed.getOrNull(index) }
    }

    companion object {
        fun encode(rows: Int, cols: Int, cells: List<String?>): String {
            val count = rows.coerceIn(2, 6) * cols.coerceIn(2, 6)
            return List(count) { index -> cells.getOrNull(index)?.trim().orEmpty() }.joinToString(",")
        }
    }
}
