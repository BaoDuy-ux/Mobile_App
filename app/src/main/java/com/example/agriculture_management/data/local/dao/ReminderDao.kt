package com.example.agriculture_management.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.agriculture_management.data.local.entity.ReminderEntity
import kotlinx.coroutines.flow.Flow

data class ReminderRow(
    val id: String,
    val farmId: String,
    val plantingId: String?,
    val plotName: String?,
    val title: String,
    val dueAt: Long,
    val completedAt: Long?,
    val status: String
)

@Dao
interface ReminderDao {
    @Query(
        """
        SELECT r.id AS id,
               r.farmId AS farmId,
               r.plantingId AS plantingId,
               pl.name AS plotName,
               r.title AS title,
               r.dueAt AS dueAt,
               r.completedAt AS completedAt,
               r.status AS status
        FROM reminders r
        LEFT JOIN plantings p ON p.id = r.plantingId
        LEFT JOIN plots pl ON pl.id = p.plotId
        WHERE r.farmId = :farmId
        ORDER BY CASE WHEN r.status = 'DONE' THEN 1 ELSE 0 END ASC, r.dueAt ASC
        """
    )
    fun observeReminders(farmId: String): Flow<List<ReminderRow>>

    @Query(
        """
        SELECT * FROM reminders
        WHERE farmId = :farmId AND status IN ('PENDING', 'IN_PROGRESS', 'IN_REVIEW') AND dueAt <= :deadlineMillis
        ORDER BY dueAt ASC
        """
    )
    suspend fun findDueReminders(farmId: String, deadlineMillis: Long): List<ReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: ReminderEntity)

    @Query("SELECT * FROM reminders WHERE id = :reminderId LIMIT 1")
    suspend fun findById(reminderId: String): ReminderEntity?

    @Query(
        """
        UPDATE reminders
        SET plantingId = :plantingId,
            title = :title,
            dueAt = :dueAt,
            updatedAt = :updatedAt
        WHERE id = :reminderId
        """
    )
    suspend fun updateReminder(
        reminderId: String,
        plantingId: String?,
        title: String,
        dueAt: Long,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE reminders
        SET status = CASE WHEN :completed THEN 'DONE' ELSE 'PENDING' END,
            completedAt = :completedAt,
            updatedAt = :updatedAt
        WHERE id = :reminderId
        """
    )
    suspend fun setCompleted(
        reminderId: String,
        completed: Boolean,
        completedAt: Long?,
        updatedAt: Long
    )

    @Query("""
        UPDATE reminders SET status = :status,
          completedAt = CASE WHEN :status = 'DONE' THEN COALESCE(completedAt, :completedAt) ELSE NULL END,
          updatedAt = :updatedAt
        WHERE id = :reminderId AND farmId = :farmId AND status != 'CANCELLED'
    """)
    suspend fun moveTask(farmId: String, reminderId: String, status: String, completedAt: Long?, updatedAt: Long): Int

    @Query("""
        UPDATE reminders SET dueAt = MAX(dueAt, :now) + 3600000, updatedAt = :now
        WHERE id = :reminderId AND farmId = :farmId AND status IN ('PENDING', 'IN_PROGRESS', 'IN_REVIEW')
    """)
    suspend fun postponeOneHour(farmId: String, reminderId: String, now: Long): Int

    @Query("DELETE FROM reminders WHERE id = :reminderId")
    suspend fun deleteById(reminderId: String)

    @Query("SELECT * FROM reminders ORDER BY dueAt ASC")
    suspend fun listAll(): List<ReminderEntity>
}
