package com.example.agriculture_management.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.agriculture_management.data.local.entity.FieldSurveyEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FieldSurveyDao {
    @Query("""
        SELECT field_surveys.* FROM field_surveys
        JOIN plots ON plots.id = field_surveys.plotId
        WHERE plots.farmId = :farmId AND plots.archived = 0
        ORDER BY field_surveys.observedAt DESC, field_surveys.id DESC
    """)
    fun observe(farmId: String): Flow<List<FieldSurveyEntity>>

    @Query("SELECT * FROM field_surveys ORDER BY observedAt, id")
    suspend fun listAll(): List<FieldSurveyEntity>

    @Upsert
    suspend fun upsert(survey: FieldSurveyEntity)

    @Query("""
        DELETE FROM field_surveys WHERE id = :id
        AND plotId IN (SELECT id FROM plots WHERE farmId = :farmId AND archived = 0)
    """)
    suspend fun delete(farmId: String, id: String)
}
