package com.example.agriculture_management.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlin.math.roundToInt

@Entity(
    tableName = "field_surveys",
    foreignKeys = [
        ForeignKey(entity = LandPlotEntity::class, parentColumns = ["id"], childColumns = ["plotId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index(value = ["plotId", "observedAt"])]
)
data class FieldSurveyEntity(
    @PrimaryKey val id: String,
    val plotId: String,
    val zones: String,
    val note: String,
    val estimatedKg: Long?,
    val observedAt: Long,
    val moistureZones: String? = null,
    val cropId: String? = null,
    @ColumnInfo(defaultValue = "3") val gridRows: Int = 3,
    @ColumnInfo(defaultValue = "3") val gridCols: Int = 3
) {
    fun normalizedRows(): Int = gridRows.coerceIn(2, 6)
    fun normalizedCols(): Int = gridCols.coerceIn(2, 6)
    fun zoneCount(): Int = normalizedRows() * normalizedCols()
    fun scores(): List<Int?> {
        val count = zoneCount()
        val parsed = zones.split(',').map { it.trim().toIntOrNull()?.takeIf { score -> score in 0..100 } }
        return List(count) { index -> parsed.getOrNull(index) }
    }
    fun moisture(): List<Double?> {
        val count = zoneCount()
        val raw = moistureZones.orEmpty()
        if (raw.isEmpty()) return List(count) { null }
        val parsed = raw.split(',').map { it.trim().toDoubleOrNull()?.takeIf { value -> value in 0.0..100.0 } }
        return List(count) { index -> parsed.getOrNull(index) }
    }
    fun health(): Int? = scores().filterNotNull().takeIf { it.isNotEmpty() }?.average()?.roundToInt()
}
