package com.example.agriculture_management.data.local.entity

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
    val moistureZones: String? = null
) {
    fun scores(): List<Int?> = zones.split(',').map { it.toIntOrNull()?.takeIf { score -> score in 0..100 } }
    fun moisture(): List<Double?> =
        moistureZones.orEmpty().split(',').map { it.toDoubleOrNull()?.takeIf { value -> value in 0.0..100.0 } }
    fun health(): Int? = scores().filterNotNull().takeIf { it.isNotEmpty() }?.average()?.roundToInt()
}
