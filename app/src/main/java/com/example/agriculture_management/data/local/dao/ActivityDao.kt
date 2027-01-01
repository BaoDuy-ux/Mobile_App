package com.example.agriculture_management.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.agriculture_management.data.local.entity.ActivityEntity
import kotlinx.coroutines.flow.Flow

data class ActivityRecordRow(
    val id: String,
    val plantingId: String,
    val plotId: String,
    val plantingName: String,
    val plotName: String,
    val cropName: String,
    val type: String,
    val title: String,
    val performedAt: Long,
    val note: String,
    val photoUri: String? = null,
    val irrigationMinutes: Int? = null,
    val isolationDays: Int? = null
)

@Dao
interface ActivityDao {
    @Query(
        """
        SELECT a.id AS id,
               a.plantingId AS plantingId,
               p.plotId AS plotId,
               p.name AS plantingName,
               pl.name AS plotName,
               c.name AS cropName,
               a.type AS type,
               a.title AS title,
               a.performedAt AS performedAt,
               a.note AS note,
               a.photoUri AS photoUri,
               a.irrigationMinutes AS irrigationMinutes,
               a.isolationDays AS isolationDays
        FROM activities a
        INNER JOIN plantings p ON p.id = a.plantingId
        INNER JOIN plots pl ON pl.id = p.plotId
        INNER JOIN crops c ON c.id = p.cropId
        WHERE pl.farmId = :farmId
        ORDER BY a.performedAt DESC
        """
    )
    fun observeActivities(farmId: String): Flow<List<ActivityRecordRow>>

    @Query(
        """
        SELECT * FROM activities
        WHERE plantingId = :plantingId AND UPPER(type) = 'SPRAY'
          AND isolationDays IS NOT NULL AND isolationDays > 0
          AND performedAt <= :at
        ORDER BY performedAt DESC
        LIMIT 1
        """
    )
    suspend fun latestSprayWithIsolation(plantingId: String, at: Long): ActivityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(activity: ActivityEntity)

    @Query("SELECT * FROM activities WHERE id = :activityId LIMIT 1")
    suspend fun findById(activityId: String): ActivityEntity?

    @Query(
        """
        UPDATE activities
        SET type = :type, title = :title, note = :note, performedAt = :performedAt,
            irrigationMinutes = :irrigationMinutes, isolationDays = :isolationDays
        WHERE id = :activityId
        """
    )
    suspend fun updateActivity(
        activityId: String,
        type: String,
        title: String,
        note: String,
        performedAt: Long,
        irrigationMinutes: Int?,
        isolationDays: Int?
    )

    @Query("DELETE FROM activities WHERE id = :activityId")
    suspend fun deleteById(activityId: String)

    @Query("SELECT * FROM activities ORDER BY performedAt DESC")
    suspend fun listAll(): List<ActivityEntity>
}
