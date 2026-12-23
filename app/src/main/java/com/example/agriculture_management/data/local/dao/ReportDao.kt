package com.example.agriculture_management.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class CategoryExpenseTotal(
    val category: String,
    val totalVnd: Long
)

data class CropHarvestTotal(
    val cropName: String,
    val totalGrams: Long
)

data class CropRevenueTotal(
    val cropName: String,
    val totalVnd: Long
)

data class MonthlyFinanceRow(
    val yearMonth: String,
    val totalVnd: Long
)

data class MonthlyHarvestRow(
    val yearMonth: String,
    val totalGrams: Long
)

data class MonthlyStockChange(val yearMonth: String, val deltaGrams: Long)

data class FarmReportSummary(
    val totalRevenueVnd: Long = 0L,
    val totalExpenseVnd: Long = 0L,
    val totalHarvestGrams: Long = 0L,
    val expenseByCategory: List<CategoryExpenseTotal> = emptyList(),
    val harvestByCrop: List<CropHarvestTotal> = emptyList(),
    val revenueByCrop: List<CropRevenueTotal> = emptyList(),
    val monthlyRevenue: List<MonthlyFinanceRow> = emptyList(),
    val monthlyExpense: List<MonthlyFinanceRow> = emptyList(),
    val monthlyHarvest: List<MonthlyHarvestRow> = emptyList(),
    val monthlyStockChanges: List<MonthlyStockChange> = emptyList()
) {
    val netProfitVnd: Long get() = totalRevenueVnd - totalExpenseVnd
    val totalHarvestKg: Double get() = totalHarvestGrams / 1000.0
}

@Dao
interface ReportDao {
    @Query("SELECT COALESCE(SUM(totalVnd), 0) FROM sales WHERE farmId = :farmId AND status = 'POSTED'")
    fun observeTotalRevenue(farmId: String): Flow<Long>

    @Query("SELECT COALESCE(SUM(amountVnd), 0) FROM expenses WHERE farmId = :farmId AND status = 'POSTED'")
    fun observeTotalExpense(farmId: String): Flow<Long>

    @Query(
        """
        SELECT COALESCE(SUM(h.quantityGrams), 0)
        FROM harvests h
        INNER JOIN plantings p ON p.id = h.plantingId
        INNER JOIN plots pl ON pl.id = p.plotId
        WHERE pl.farmId = :farmId
        """
    )
    fun observeTotalHarvestGrams(farmId: String): Flow<Long>

    @Query(
        """
        SELECT category, COALESCE(SUM(amountVnd), 0) AS totalVnd
        FROM expenses
        WHERE farmId = :farmId AND status = 'POSTED'
        GROUP BY category
        ORDER BY totalVnd DESC
        """
    )
    fun observeExpenseByCategory(farmId: String): Flow<List<CategoryExpenseTotal>>

    @Query(
        """
        SELECT c.name AS cropName, COALESCE(SUM(h.quantityGrams), 0) AS totalGrams
        FROM harvests h
        INNER JOIN plantings p ON p.id = h.plantingId
        INNER JOIN plots pl ON pl.id = p.plotId
        INNER JOIN crops c ON c.id = p.cropId
        WHERE pl.farmId = :farmId
        GROUP BY c.id, c.name
        ORDER BY totalGrams DESC
        """
    )
    fun observeHarvestByCrop(farmId: String): Flow<List<CropHarvestTotal>>

    @Query(
        """
        SELECT COALESCE(strftime('%Y-%m', soldAt / 1000, 'unixepoch', 'localtime'), '') AS yearMonth,
               COALESCE(SUM(totalVnd), 0) AS totalVnd
        FROM sales
        WHERE farmId = :farmId AND status = 'POSTED'
        GROUP BY yearMonth
        ORDER BY yearMonth DESC
        LIMIT 6
        """
    )
    fun observeMonthlyRevenue(farmId: String): Flow<List<MonthlyFinanceRow>>

    @Query(
        """
        SELECT COALESCE(strftime('%Y-%m', paidAt / 1000, 'unixepoch', 'localtime'), '') AS yearMonth,
               COALESCE(SUM(amountVnd), 0) AS totalVnd
        FROM expenses
        WHERE farmId = :farmId AND status = 'POSTED'
        GROUP BY yearMonth
        ORDER BY yearMonth DESC
        LIMIT 6
        """
    )
    fun observeMonthlyExpense(farmId: String): Flow<List<MonthlyFinanceRow>>

    @Query(
        """
        SELECT c.name AS cropName,
               COALESCE(SUM(si.lineTotalVnd), 0) AS totalVnd
        FROM sale_items si
        INNER JOIN sales s ON s.id = si.saleId
        INNER JOIN stock_lots sl ON sl.id = si.lotId
        INNER JOIN crops c ON c.id = sl.cropId
        WHERE s.farmId = :farmId AND s.status = 'POSTED'
        GROUP BY c.id, c.name
        ORDER BY totalVnd DESC
        """
    )
    fun observeRevenueByCrop(farmId: String): Flow<List<CropRevenueTotal>>

    @Query(
        """
        SELECT COALESCE(strftime('%Y-%m', h.harvestedAt / 1000, 'unixepoch', 'localtime'), '') AS yearMonth,
               COALESCE(SUM(h.quantityGrams), 0) AS totalGrams
        FROM harvests h
        INNER JOIN plantings p ON p.id = h.plantingId
        INNER JOIN plots pl ON pl.id = p.plotId
        WHERE pl.farmId = :farmId
        GROUP BY yearMonth
        ORDER BY yearMonth DESC
        LIMIT 6
        """
    )
    fun observeMonthlyHarvest(farmId: String): Flow<List<MonthlyHarvestRow>>
    @Query(
        """
        SELECT strftime('%Y-%m', sm.occurredAt / 1000, 'unixepoch', 'localtime') AS yearMonth,
               SUM(sm.quantityDeltaGrams) AS deltaGrams
        FROM stock_movements sm
        INNER JOIN stock_lots sl ON sl.id = sm.lotId
        INNER JOIN crops c ON c.id = sl.cropId
        WHERE sl.farmId = :farmId AND c.archived = 0
        GROUP BY yearMonth
        ORDER BY yearMonth ASC
        """
    )
    fun observeMonthlyStockChanges(farmId: String): Flow<List<MonthlyStockChange>>

}
