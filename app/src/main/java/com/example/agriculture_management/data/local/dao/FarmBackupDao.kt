package com.example.agriculture_management.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.agriculture_management.data.local.entity.*

data class FarmRowKey(val sourceTable: String, val rowId: String)

@Dao
interface FarmBackupDao {
    @Query("SELECT t.* FROM plots t WHERE t.farmId = :farmId ORDER BY t.id")
    suspend fun plots(farmId: String): List<LandPlotEntity>

    @Upsert
    suspend fun savePlots(rows: List<LandPlotEntity>)

    @Query("SELECT t.* FROM crops t WHERE t.farmId = :farmId ORDER BY t.id")
    suspend fun crops(farmId: String): List<CropEntity>

    @Upsert
    suspend fun saveCrops(rows: List<CropEntity>)

    @Query("SELECT t.* FROM plantings t JOIN plots f ON f.id=t.plotId WHERE f.farmId = :farmId ORDER BY t.id")
    suspend fun plantings(farmId: String): List<PlantingEntity>

    @Upsert
    suspend fun savePlantings(rows: List<PlantingEntity>)

    @Query("SELECT t.* FROM activities t JOIN plantings p ON p.id=t.plantingId JOIN plots f ON f.id=p.plotId WHERE f.farmId = :farmId ORDER BY t.id")
    suspend fun activities(farmId: String): List<ActivityEntity>

    @Upsert
    suspend fun saveActivities(rows: List<ActivityEntity>)

    @Query("SELECT t.* FROM harvests t JOIN plantings p ON p.id=t.plantingId JOIN plots f ON f.id=p.plotId WHERE f.farmId = :farmId ORDER BY t.id")
    suspend fun harvests(farmId: String): List<HarvestEntity>

    @Upsert
    suspend fun saveHarvests(rows: List<HarvestEntity>)

    @Query("SELECT t.* FROM supply_moves t WHERE t.farmId = :farmId ORDER BY t.id")
    suspend fun supplies(farmId: String): List<SupplyMove>

    @Upsert
    suspend fun saveSupplies(rows: List<SupplyMove>)

    @Query("SELECT t.* FROM stock_lots t WHERE t.farmId = :farmId ORDER BY t.id")
    suspend fun stockLots(farmId: String): List<StockLotEntity>

    @Upsert
    suspend fun saveStockLots(rows: List<StockLotEntity>)

    @Query("SELECT t.* FROM sales t WHERE t.farmId = :farmId ORDER BY t.id")
    suspend fun sales(farmId: String): List<SaleEntity>

    @Upsert
    suspend fun saveSales(rows: List<SaleEntity>)

    @Query("SELECT t.* FROM sale_items t JOIN sales f ON f.id=t.saleId WHERE f.farmId = :farmId ORDER BY t.id")
    suspend fun saleItems(farmId: String): List<SaleItemEntity>

    @Upsert
    suspend fun saveSaleItems(rows: List<SaleItemEntity>)

    @Query("SELECT t.* FROM stock_movements t JOIN stock_lots f ON f.id=t.lotId WHERE f.farmId = :farmId ORDER BY t.id")
    suspend fun stockMovements(farmId: String): List<StockMovementEntity>

    @Upsert
    suspend fun saveStockMovements(rows: List<StockMovementEntity>)

    @Query("SELECT t.* FROM expenses t WHERE t.farmId = :farmId ORDER BY t.id")
    suspend fun expenses(farmId: String): List<ExpenseEntity>

    @Upsert
    suspend fun saveExpenses(rows: List<ExpenseEntity>)

    @Query("SELECT t.* FROM reminders t WHERE t.farmId = :farmId ORDER BY t.id")
    suspend fun reminders(farmId: String): List<ReminderEntity>

    @Upsert
    suspend fun saveReminders(rows: List<ReminderEntity>)

    @Query("SELECT t.* FROM field_surveys t JOIN plots f ON f.id=t.plotId WHERE f.farmId = :farmId ORDER BY t.id")
    suspend fun fieldSurveys(farmId: String): List<FieldSurveyEntity>

    @Upsert
    suspend fun saveFieldSurveys(rows: List<FieldSurveyEntity>)

    @Query("SELECT t.* FROM plot_crop_zones t JOIN plots f ON f.id=t.plotId WHERE f.farmId = :farmId ORDER BY t.plotId")
    suspend fun plotCropZones(farmId: String): List<PlotCropZoneEntity>

    @Upsert
    suspend fun savePlotCropZones(rows: List<PlotCropZoneEntity>)

    // Reject foreign primary keys before any upsert, including indirect children.
    @Query("""
        SELECT 'plots' AS sourceTable, t.id AS rowId FROM plots t WHERE t.farmId != :farmId
        UNION ALL
        SELECT 'crops' AS sourceTable, t.id AS rowId FROM crops t WHERE t.farmId != :farmId
        UNION ALL
        SELECT 'plantings' AS sourceTable, t.id AS rowId FROM plantings t JOIN plots f ON f.id=t.plotId WHERE f.farmId != :farmId
        UNION ALL
        SELECT 'activities' AS sourceTable, t.id AS rowId FROM activities t JOIN plantings p ON p.id=t.plantingId JOIN plots f ON f.id=p.plotId WHERE f.farmId != :farmId
        UNION ALL
        SELECT 'harvests' AS sourceTable, t.id AS rowId FROM harvests t JOIN plantings p ON p.id=t.plantingId JOIN plots f ON f.id=p.plotId WHERE f.farmId != :farmId
        UNION ALL
        SELECT 'supply_moves' AS sourceTable, t.id AS rowId FROM supply_moves t WHERE t.farmId != :farmId
        UNION ALL
        SELECT 'stock_lots' AS sourceTable, t.id AS rowId FROM stock_lots t WHERE t.farmId != :farmId
        UNION ALL
        SELECT 'sales' AS sourceTable, t.id AS rowId FROM sales t WHERE t.farmId != :farmId
        UNION ALL
        SELECT 'sale_items' AS sourceTable, t.id AS rowId FROM sale_items t JOIN sales f ON f.id=t.saleId WHERE f.farmId != :farmId
        UNION ALL
        SELECT 'stock_movements' AS sourceTable, t.id AS rowId FROM stock_movements t JOIN stock_lots f ON f.id=t.lotId WHERE f.farmId != :farmId
        UNION ALL
        SELECT 'expenses' AS sourceTable, t.id AS rowId FROM expenses t WHERE t.farmId != :farmId
        UNION ALL
        SELECT 'reminders' AS sourceTable, t.id AS rowId FROM reminders t WHERE t.farmId != :farmId
        UNION ALL
        SELECT 'field_surveys' AS sourceTable, t.id AS rowId FROM field_surveys t JOIN plots f ON f.id=t.plotId WHERE f.farmId != :farmId
        UNION ALL
        SELECT 'plot_crop_zones' AS sourceTable, t.plotId AS rowId FROM plot_crop_zones t JOIN plots f ON f.id=t.plotId WHERE f.farmId != :farmId
    """)
    suspend fun foreignKeys(farmId: String): List<FarmRowKey>
}
