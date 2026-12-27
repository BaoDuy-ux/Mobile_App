package com.example.agriculture_management.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "supply_moves")
data class SupplyMove(
    @PrimaryKey val id: String,
    val farmId: String,
    val name: String,
    val unit: String,
    val milli: Long,
    val occurredAt: Long
)
