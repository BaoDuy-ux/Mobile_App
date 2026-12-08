package com.example.agriculture_management.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.agriculture_management.data.local.entity.FarmEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FarmDao {
    @Query("SELECT * FROM farms WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): FarmEntity?

    @Query("SELECT * FROM farms WHERE ownerId = :ownerId ORDER BY createdAt ASC LIMIT 1")
    suspend fun findByOwnerId(ownerId: String): FarmEntity?

    @Query("SELECT * FROM farms WHERE ownerId = :ownerId ORDER BY createdAt ASC LIMIT 1")
    fun observeByOwnerId(ownerId: String): Flow<FarmEntity?>

    @Query("SELECT * FROM farms ORDER BY createdAt ASC")
    suspend fun listAll(): List<FarmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(farm: FarmEntity)

    @Update
    suspend fun update(farm: FarmEntity)
}
