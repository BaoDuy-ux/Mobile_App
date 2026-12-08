package com.example.agriculture_management.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.withTransaction
import com.example.agriculture_management.core.EntityId
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.data.local.entity.ActivityEntity
import com.example.agriculture_management.data.local.entity.CropEntity
import com.example.agriculture_management.data.local.entity.ExpenseEntity
import com.example.agriculture_management.data.local.entity.FarmEntity
import com.example.agriculture_management.data.local.entity.HarvestEntity
import com.example.agriculture_management.data.local.entity.LandPlotEntity
import com.example.agriculture_management.data.local.entity.PlantingEntity
import com.example.agriculture_management.data.local.entity.ReminderEntity
import com.example.agriculture_management.data.local.entity.SaleEntity
import com.example.agriculture_management.data.local.entity.SaleItemEntity
import com.example.agriculture_management.data.local.entity.StockLotEntity
import com.example.agriculture_management.data.local.entity.StockMovementEntity
import com.example.agriculture_management.data.local.entity.UserEntity
import com.example.agriculture_management.data.repository.LandPlotRepository
import com.example.agriculture_management.platform.clock.AppClock
import com.example.agriculture_management.platform.clock.SystemAppClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FarmRecordStatus {
    const val POSTED = "POSTED"
    const val VOID = "VOID"
    const val PENDING = "PENDING"
    const val DONE = "DONE"
    const val CANCELLED = "CANCELLED"

    fun normalizeFinancial(status: String?): String = when (status?.trim()?.uppercase()) {
        VOID, "VOIDED" -> VOID
        else -> POSTED
    }

    fun normalizeReminder(status: String?): String = when (status?.trim()?.uppercase()) {
        DONE, "COMPLETED" -> DONE
        CANCELLED -> CANCELLED
        else -> PENDING
    }
}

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
    val note: String
)

data class HarvestRecordRow(
    val id: String,
    val plantingId: String,
    val plotId: String,
    val plotName: String,
    val cropId: String,
    val cropName: String,
    val quantityGrams: Long,
    val harvestedAt: Long,
    val note: String
)

data class CropInventoryBalanceRow(
    val cropId: String,
    val cropName: String,
    val cropPhotoUri: String? = null,
    val totalGrams: Long
) {
    val totalKg: Int get() = (totalGrams / 1000L).toInt()
}

data class AvailableLotRow(
    val lotId: String,
    val lotCode: String,
    val cropId: String,
    val cropName: String,
    val receivedAt: Long,
    val availableGrams: Long
)

data class StockLotDetailRow(
    val lotId: String,
    val lotCode: String,
    val cropId: String,
    val cropName: String,
    val receivedAt: Long,
    val expiresOn: String?,
    val availableGrams: Long
) {
    val availableKg: Int get() = (availableGrams / 1000L).toInt()
}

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
               a.note AS note
        FROM activities a
        INNER JOIN plantings p ON p.id = a.plantingId
        INNER JOIN plots pl ON pl.id = p.plotId
        INNER JOIN crops c ON c.id = p.cropId
        WHERE pl.farmId = :farmId
        ORDER BY a.performedAt DESC
        """
    )
    fun observeActivities(farmId: String): Flow<List<ActivityRecordRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(activity: ActivityEntity)

    @Query("SELECT * FROM activities WHERE id = :activityId LIMIT 1")
    suspend fun findById(activityId: String): ActivityEntity?

    @Query(
        """
        UPDATE activities
        SET type = :type, title = :title, note = :note, performedAt = :performedAt
        WHERE id = :activityId
        """
    )
    suspend fun updateActivity(
        activityId: String,
        type: String,
        title: String,
        note: String,
        performedAt: Long
    )

    @Query("DELETE FROM activities WHERE id = :activityId")
    suspend fun deleteById(activityId: String)

    @Query("SELECT * FROM activities ORDER BY performedAt DESC")
    suspend fun listAll(): List<ActivityEntity>
}

@Dao
interface HarvestAndInventoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHarvest(harvest: HarvestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockLot(lot: StockLotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockMovement(movement: StockMovementEntity)

    @Query(
        """
        SELECT c.id AS cropId,
               c.name AS cropName,
               c.photoUri AS cropPhotoUri,
               COALESCE(SUM(sm.quantityDeltaGrams), 0) AS totalGrams
        FROM crops c
        LEFT JOIN stock_lots sl ON sl.cropId = c.id AND sl.farmId = :farmId
        LEFT JOIN stock_movements sm ON sm.lotId = sl.id
        WHERE c.farmId = :farmId AND c.archived = 0
        GROUP BY c.id, c.name, c.photoUri
        ORDER BY c.name ASC
        """
    )
    fun observeInventoryByCrop(farmId: String): Flow<List<CropInventoryBalanceRow>>

    @Query(
        """
        SELECT sl.id AS lotId,
               sl.lotCode AS lotCode,
               sl.cropId AS cropId,
               c.name AS cropName,
               sl.receivedAt AS receivedAt,
               COALESCE(SUM(sm.quantityDeltaGrams), 0) AS availableGrams
        FROM stock_lots sl
        INNER JOIN crops c ON c.id = sl.cropId
        LEFT JOIN stock_movements sm ON sm.lotId = sl.id
        WHERE sl.farmId = :farmId AND c.name = :cropName
        GROUP BY sl.id, sl.lotCode, sl.cropId, c.name, sl.receivedAt
        HAVING COALESCE(SUM(sm.quantityDeltaGrams), 0) > 0
        ORDER BY sl.receivedAt ASC
        """
    )
    suspend fun findAvailableLotsFifo(farmId: String, cropName: String): List<AvailableLotRow>

    @Query(
        """
        SELECT h.id AS id,
               h.plantingId AS plantingId,
               p.plotId AS plotId,
               pl.name AS plotName,
               p.cropId AS cropId,
               c.name AS cropName,
               h.quantityGrams AS quantityGrams,
               h.harvestedAt AS harvestedAt,
               h.note AS note
        FROM harvests h
        INNER JOIN plantings p ON p.id = h.plantingId
        INNER JOIN plots pl ON pl.id = p.plotId
        INNER JOIN crops c ON c.id = p.cropId
        WHERE pl.farmId = :farmId
        ORDER BY h.harvestedAt DESC
        """
    )
    fun observeHarvests(farmId: String): Flow<List<HarvestRecordRow>>

    @Query(
        """
        SELECT sl.id AS lotId,
               sl.lotCode AS lotCode,
               sl.cropId AS cropId,
               c.name AS cropName,
               sl.receivedAt AS receivedAt,
               COALESCE(SUM(sm.quantityDeltaGrams), 0) AS availableGrams
        FROM stock_lots sl
        INNER JOIN crops c ON c.id = sl.cropId
        LEFT JOIN stock_movements sm ON sm.lotId = sl.id
        WHERE sl.farmId = :farmId AND sl.cropId = :cropId
        GROUP BY sl.id, sl.lotCode, sl.cropId, c.name, sl.receivedAt
        HAVING COALESCE(SUM(sm.quantityDeltaGrams), 0) > 0
        ORDER BY sl.receivedAt ASC
        """
    )
    suspend fun findAvailableLotsByCropId(farmId: String, cropId: String): List<AvailableLotRow>

    @Query(
        """
        SELECT COALESCE(SUM(sm.quantityDeltaGrams), 0)
        FROM stock_lots sl
        LEFT JOIN stock_movements sm ON sm.lotId = sl.id
        WHERE sl.farmId = :farmId AND sl.cropId = :cropId
        """
    )
    suspend fun getCropAvailableGrams(farmId: String, cropId: String): Long

    @Query(
        """
        SELECT sl.id AS lotId,
               sl.lotCode AS lotCode,
               sl.cropId AS cropId,
               c.name AS cropName,
               sl.receivedAt AS receivedAt,
               sl.expiresOn AS expiresOn,
               COALESCE(SUM(sm.quantityDeltaGrams), 0) AS availableGrams
        FROM stock_lots sl
        INNER JOIN crops c ON c.id = sl.cropId
        LEFT JOIN stock_movements sm ON sm.lotId = sl.id
        WHERE sl.farmId = :farmId
        GROUP BY sl.id, sl.lotCode, sl.cropId, c.name, sl.receivedAt, sl.expiresOn
        ORDER BY sl.receivedAt DESC
        """
    )
    fun observeStockLots(farmId: String): Flow<List<StockLotDetailRow>>

    @Query("SELECT * FROM harvests ORDER BY harvestedAt DESC")
    suspend fun listAllHarvests(): List<HarvestEntity>

    @Query("SELECT * FROM stock_lots ORDER BY receivedAt DESC")
    suspend fun listAllStockLots(): List<StockLotEntity>

    @Query("SELECT * FROM stock_movements ORDER BY occurredAt DESC")
    suspend fun listAllStockMovements(): List<StockMovementEntity>
}

@Dao
interface FinanceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSale(sale: SaleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleItem(item: SaleItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Query("SELECT * FROM sales WHERE farmId = :farmId ORDER BY soldAt DESC")
    fun observeSales(farmId: String): Flow<List<SaleEntity>>

    @Query("SELECT * FROM expenses WHERE farmId = :farmId ORDER BY paidAt DESC")
    fun observeExpenses(farmId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM sales WHERE id = :saleId LIMIT 1")
    suspend fun findSaleById(saleId: String): SaleEntity?

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    suspend fun findSaleItemsBySaleId(saleId: String): List<SaleItemEntity>

    @Query("UPDATE sales SET status = 'VOID', voidedAt = :voidedAt WHERE id = :saleId")
    suspend fun voidSale(saleId: String, voidedAt: Long)

    @Query("SELECT * FROM expenses WHERE id = :expenseId LIMIT 1")
    suspend fun findExpenseById(expenseId: String): ExpenseEntity?

    @Query("UPDATE expenses SET status = 'VOID' WHERE id = :expenseId")
    suspend fun voidExpense(expenseId: String)

    @Query("SELECT * FROM sales ORDER BY soldAt DESC")
    suspend fun listAllSales(): List<SaleEntity>

    @Query("SELECT * FROM sale_items")
    suspend fun listAllSaleItems(): List<SaleItemEntity>

    @Query("SELECT * FROM expenses ORDER BY paidAt DESC")
    suspend fun listAllExpenses(): List<ExpenseEntity>
}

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
        WHERE status = 'PENDING' AND dueAt <= :deadlineMillis
        ORDER BY dueAt ASC
        """
    )
    suspend fun findDueReminders(deadlineMillis: Long): List<ReminderEntity>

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

    @Query("DELETE FROM reminders WHERE id = :reminderId")
    suspend fun deleteById(reminderId: String)

    @Query("SELECT * FROM reminders ORDER BY dueAt ASC")
    suspend fun listAll(): List<ReminderEntity>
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
}


data class FarmReportSummary(
    val totalRevenueVnd: Long = 0L,
    val totalExpenseVnd: Long = 0L,
    val totalHarvestGrams: Long = 0L,
    val expenseByCategory: List<CategoryExpenseTotal> = emptyList(),
    val harvestByCrop: List<CropHarvestTotal> = emptyList(),
    val revenueByCrop: List<CropRevenueTotal> = emptyList(),
    val monthlyRevenue: List<MonthlyFinanceRow> = emptyList(),
    val monthlyExpense: List<MonthlyFinanceRow> = emptyList(),
    val monthlyHarvest: List<MonthlyHarvestRow> = emptyList()
) {
    val netProfitVnd: Long get() = totalRevenueVnd - totalExpenseVnd
    val totalHarvestKg: Double get() = totalHarvestGrams / 1000.0
}

class FarmOperationsRepository(
    private val database: FarmDatabase,
    private val clock: AppClock = SystemAppClock
) {
    private val activityDao = database.activityDao()
    private val inventoryDao = database.harvestAndInventoryDao()
    private val financeDao = database.financeDao()
    private val reminderDao = database.reminderDao()
    private val reportDao = database.reportDao()
    private val userDao = database.userDao()

    fun observeActivities(farmId: String = LandPlotRepository.DEFAULT_FARM_ID): Flow<List<ActivityRecordRow>> =
        activityDao.observeActivities(farmId)

    fun observeHarvests(farmId: String = LandPlotRepository.DEFAULT_FARM_ID): Flow<List<HarvestRecordRow>> =
        inventoryDao.observeHarvests(farmId)

    fun observeInventory(farmId: String = LandPlotRepository.DEFAULT_FARM_ID): Flow<List<CropInventoryBalanceRow>> =
        inventoryDao.observeInventoryByCrop(farmId)

    fun observeStockLots(farmId: String = LandPlotRepository.DEFAULT_FARM_ID): Flow<List<StockLotDetailRow>> =
        inventoryDao.observeStockLots(farmId)

    fun observeSales(farmId: String = LandPlotRepository.DEFAULT_FARM_ID): Flow<List<SaleEntity>> =
        financeDao.observeSales(farmId)

    fun observeExpenses(farmId: String = LandPlotRepository.DEFAULT_FARM_ID): Flow<List<ExpenseEntity>> =
        financeDao.observeExpenses(farmId)

    fun observeReminders(farmId: String = LandPlotRepository.DEFAULT_FARM_ID): Flow<List<ReminderRow>> =
        reminderDao.observeReminders(farmId)

    fun observeReportSummary(farmId: String = LandPlotRepository.DEFAULT_FARM_ID): Flow<FarmReportSummary> {
        val kpiFlow = combine(
            reportDao.observeTotalRevenue(farmId),
            reportDao.observeTotalExpense(farmId),
            reportDao.observeTotalHarvestGrams(farmId)
        ) { rev, exp, harv -> Triple(rev, exp, harv) }

        val breakdownFlow = combine(
            reportDao.observeExpenseByCategory(farmId),
            reportDao.observeHarvestByCrop(farmId),
            reportDao.observeRevenueByCrop(farmId),
            reportDao.observeMonthlyRevenue(farmId),
            reportDao.observeMonthlyExpense(farmId),
            reportDao.observeMonthlyHarvest(farmId)
        ) { args -> args }

        return combine(kpiFlow, breakdownFlow) { (rev, exp, harv), breakdowns ->
            @Suppress("UNCHECKED_CAST")
            FarmReportSummary(
                totalRevenueVnd = rev,
                totalExpenseVnd = exp,
                totalHarvestGrams = harv,
                expenseByCategory = breakdowns[0] as List<CategoryExpenseTotal>,
                harvestByCrop = breakdowns[1] as List<CropHarvestTotal>,
                revenueByCrop = breakdowns[2] as List<CropRevenueTotal>,
                monthlyRevenue = breakdowns[3] as List<MonthlyFinanceRow>,
                monthlyExpense = breakdowns[4] as List<MonthlyFinanceRow>,
                monthlyHarvest = breakdowns[5] as List<MonthlyHarvestRow>
            )
        }
    }

    suspend fun recordCareActivity(
        plantingId: String,
        type: String,
        title: String,
        note: String,
        performedAt: Long = clock.nowEpochMs()
    ): Outcome<ActivityEntity> {
        if (title.isBlank()) {
            return Outcome.Rejected(listOf("Tiêu đề công việc không được để trống"))
        }
        val now = clock.nowEpochMs()
        val entity = ActivityEntity(
            id = EntityId.new("act").value,
            plantingId = plantingId,
            type = type.ifBlank { "CARE" },
            title = title.trim(),
            performedAt = performedAt,
            note = note.trim(),
            createdAt = now
        )
        activityDao.insert(entity)
        return Outcome.Ok(entity)
    }

    suspend fun updateCareActivity(
        activityId: String,
        type: String,
        title: String,
        note: String,
        performedAt: Long? = null
    ): Outcome<Unit> {
        if (title.isBlank()) {
            return Outcome.Rejected(listOf("Tiêu đề công việc không được để trống"))
        }
        val current = activityDao.findById(activityId)
            ?: return Outcome.Rejected(listOf("Không tìm thấy nhật ký cần sửa."))
        if (current.type.trim().uppercase() == "HARVEST") {
            return Outcome.Rejected(listOf("Không thể sửa nhật ký thu hoạch tự động."))
        }
        val cleanType = type.trim().uppercase().ifBlank { current.type }
        if (cleanType == "HARVEST") {
            return Outcome.Rejected(listOf("Loại công việc không hợp lệ."))
        }
        activityDao.updateActivity(
            activityId = activityId,
            type = cleanType,
            title = title.trim(),
            note = note.trim(),
            performedAt = performedAt ?: current.performedAt
        )
        return Outcome.Ok(Unit)
    }

    suspend fun deleteCareActivity(activityId: String): Outcome<Unit> {
        val current = activityDao.findById(activityId)
            ?: return Outcome.Rejected(listOf("Không tìm thấy nhật ký cần xóa."))
        if (current.type.trim().uppercase() == "HARVEST") {
            return Outcome.Rejected(listOf("Nhật ký thu hoạch gắn với lô kho, không thể xóa trực tiếp tại đây."))
        }
        activityDao.deleteById(activityId)
        return Outcome.Ok(Unit)
    }

    suspend fun recordHarvest(
        farmId: String = LandPlotRepository.DEFAULT_FARM_ID,
        plantingId: String,
        cropId: String,
        quantityKg: Int,
        note: String = ""
    ): Outcome<HarvestEntity> {
        if (quantityKg <= 0) {
            return Outcome.Rejected(listOf("Sản lượng thu hoạch phải lớn hơn 0 kg"))
        }
        val now = clock.nowEpochMs()
        val quantityGrams = quantityKg.toLong() * 1000L
        val dateCode = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))
        val harvest = HarvestEntity(
            id = EntityId.new("harv").value,
            plantingId = plantingId,
            quantityGrams = quantityGrams,
            harvestedAt = now,
            note = note.trim(),
            createdAt = now
        )
        val lot = StockLotEntity(
            id = EntityId.new("lot").value,
            farmId = farmId,
            cropId = cropId,
            harvestId = harvest.id,
            lotCode = "LOT-$dateCode-${harvest.id.takeLast(4).uppercase()}",
            receivedAt = now,
            expiresOn = null,
            createdAt = now
        )
        val movement = StockMovementEntity(
            id = EntityId.new("mov").value,
            lotId = lot.id,
            saleItemId = null,
            type = "HARVEST_IN",
            quantityDeltaGrams = quantityGrams,
            occurredAt = now,
            reason = note.ifBlank { "Nhập kho từ thu hoạch" }
        )
        val activity = ActivityEntity(
            id = EntityId.new("act").value,
            plantingId = plantingId,
            type = "HARVEST",
            title = "Thu hoạch ${quantityKg}kg",
            performedAt = now,
            note = note.trim(),
            createdAt = now
        )

        database.withTransaction {
            inventoryDao.insertHarvest(harvest)
            inventoryDao.insertStockLot(lot)
            inventoryDao.insertStockMovement(movement)
            activityDao.insert(activity)
        }
        return Outcome.Ok(harvest)
    }

    suspend fun recordSaleFifo(
        farmId: String = LandPlotRepository.DEFAULT_FARM_ID,
        cropName: String,
        quantityKg: Int,
        totalAmountVnd: Long,
        customerName: String = "Khách lẻ"
    ): Outcome<SaleEntity> {
        if (quantityKg <= 0) {
            return Outcome.Rejected(listOf("Số lượng xuất bán phải lớn hơn 0 kg"))
        }
        if (totalAmountVnd <= 0L) {
            return Outcome.Rejected(listOf("Vui lòng nhập tổng tiền bán lớn hơn 0 đ"))
        }
        val requiredGrams = quantityKg.toLong() * 1000L
        val now = clock.nowEpochMs()

        return database.withTransaction {
            val availableLots = inventoryDao.findAvailableLotsFifo(farmId, cropName)
            val totalAvailableGrams = availableLots.sumOf { it.availableGrams }
            if (totalAvailableGrams < requiredGrams) {
                val availableKg = totalAvailableGrams / 1000L
                return@withTransaction Outcome.Rejected(
                    listOf("Tồn kho $cropName chỉ còn ${availableKg}kg, không đủ xuất bán ${quantityKg}kg")
                )
            }

            val sale = SaleEntity(
                id = EntityId.new("sale").value,
                farmId = farmId,
                customerName = customerName.trim().ifBlank { "Khách lẻ" },
                soldAt = now,
                status = FarmRecordStatus.POSTED,
                totalVnd = totalAmountVnd,
                voidedAt = null,
                createdAt = now
            )
            financeDao.insertSale(sale)

            val unitPriceVndPerKg = totalAmountVnd / quantityKg
            var remainingGramsToDeduct = requiredGrams
            var remainingVndToAllocate = totalAmountVnd

            for (lot in availableLots) {
                if (remainingGramsToDeduct <= 0L) break
                val takeGrams = minOf(lot.availableGrams, remainingGramsToDeduct)
                val lineTotal = if (takeGrams == remainingGramsToDeduct) {
                    remainingVndToAllocate
                } else {
                    (takeGrams * totalAmountVnd) / requiredGrams
                }

                val saleItem = SaleItemEntity(
                    id = EntityId.new("sitem").value,
                    saleId = sale.id,
                    lotId = lot.lotId,
                    quantityGrams = takeGrams,
                    unitPriceVndPerKg = unitPriceVndPerKg,
                    lineTotalVnd = lineTotal
                )
                financeDao.insertSaleItem(saleItem)

                val movement = StockMovementEntity(
                    id = EntityId.new("mov").value,
                    lotId = lot.lotId,
                    saleItemId = saleItem.id,
                    type = "SALE_OUT",
                    quantityDeltaGrams = -takeGrams,
                    occurredAt = now,
                    reason = "Xuất bán $cropName cho ${sale.customerName}"
                )
                inventoryDao.insertStockMovement(movement)
                remainingGramsToDeduct -= takeGrams
                remainingVndToAllocate -= lineTotal
            }

            Outcome.Ok(sale)
        }
    }

    suspend fun adjustStockToKg(
        farmId: String = LandPlotRepository.DEFAULT_FARM_ID,
        cropId: String,
        targetKg: Int,
        reason: String = "Điều chỉnh tồn kho"
    ): Outcome<Unit> {
        if (targetKg < 0) {
            return Outcome.Rejected(listOf("Khối lượng tồn kho không thể âm"))
        }
        val targetGrams = targetKg.toLong() * 1000L
        val now = clock.nowEpochMs()
        val dateCode = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))
        val cleanReason = reason.trim().ifBlank { "Điều chỉnh tồn kho" }

        return database.withTransaction {
            val crop = database.cropDao().findById(cropId)
                ?: return@withTransaction Outcome.Rejected(listOf("Không tìm thấy loại cây trồng."))
            val currentGrams = inventoryDao.getCropAvailableGrams(farmId, cropId)
            val delta = targetGrams - currentGrams
            if (delta == 0L) return@withTransaction Outcome.Ok(Unit)

            if (delta > 0L) {
                val lotId = EntityId.new("lot").value
                val lot = StockLotEntity(
                    id = lotId,
                    farmId = farmId,
                    cropId = crop.id,
                    harvestId = null,
                    lotCode = "LOT-$dateCode-${lotId.takeLast(4).uppercase()}",
                    receivedAt = now,
                    expiresOn = null,
                    createdAt = now
                )
                inventoryDao.insertStockLot(lot)
                inventoryDao.insertStockMovement(
                    StockMovementEntity(
                        id = EntityId.new("mov").value,
                        lotId = lot.id,
                        saleItemId = null,
                        type = if (currentGrams == 0L) "OPENING_IN" else "ADJUST_IN",
                        quantityDeltaGrams = delta,
                        occurredAt = now,
                        reason = cleanReason
                    )
                )
            } else {
                var toDeduct = -delta
                val lots = inventoryDao.findAvailableLotsByCropId(farmId, cropId)
                for (lot in lots) {
                    if (toDeduct <= 0L) break
                    val take = minOf(lot.availableGrams, toDeduct)
                    inventoryDao.insertStockMovement(
                        StockMovementEntity(
                            id = EntityId.new("mov").value,
                            lotId = lot.lotId,
                            saleItemId = null,
                            type = "ADJUST_OUT",
                            quantityDeltaGrams = -take,
                            occurredAt = now,
                            reason = cleanReason
                        )
                    )
                    toDeduct -= take
                }
            }
            Outcome.Ok(Unit)
        }
    }

    suspend fun recordExpense(
        farmId: String = LandPlotRepository.DEFAULT_FARM_ID,
        plantingId: String? = null,
        category: String,
        description: String,
        amountVnd: Long
    ): Outcome<ExpenseEntity> {
        if (description.isBlank()) {
            return Outcome.Rejected(listOf("Nội dung chi phí không được để trống"))
        }
        if (amountVnd <= 0L) {
            return Outcome.Rejected(listOf("Số tiền chi phí phải lớn hơn 0 đ"))
        }
        val now = clock.nowEpochMs()
        val expense = ExpenseEntity(
            id = EntityId.new("exp").value,
            farmId = farmId,
            plantingId = plantingId,
            category = category.ifBlank { "Vật tư" },
            description = description.trim(),
            amountVnd = amountVnd,
            paidAt = now,
            status = FarmRecordStatus.POSTED,
            createdAt = now
        )
        financeDao.insertExpense(expense)
        return Outcome.Ok(expense)
    }

    suspend fun voidSaleAndRestoreStock(saleId: String): Outcome<Unit> {
        val now = clock.nowEpochMs()
        return database.withTransaction {
            val sale = financeDao.findSaleById(saleId)
                ?: return@withTransaction Outcome.Rejected(listOf("Không tìm thấy phiếu bán hàng."))
            if (FarmRecordStatus.normalizeFinancial(sale.status) == FarmRecordStatus.VOID) {
                return@withTransaction Outcome.Rejected(listOf("Phiếu bán hàng này đã được hủy trước đó."))
            }
            financeDao.voidSale(saleId, now)
            val items = financeDao.findSaleItemsBySaleId(saleId)
            val shortCode = sale.id.takeLast(5).uppercase()
            for (item in items) {
                inventoryDao.insertStockMovement(
                    StockMovementEntity(
                        id = EntityId.new("mov").value,
                        lotId = item.lotId,
                        saleItemId = item.id,
                        type = "SALE_VOID_IN",
                        quantityDeltaGrams = item.quantityGrams,
                        occurredAt = now,
                        reason = "Hoàn kho do hủy phiếu bán #$shortCode"
                    )
                )
            }
            Outcome.Ok(Unit)
        }
    }

    suspend fun voidExpense(expenseId: String): Outcome<Unit> {
        return database.withTransaction {
            val expense = financeDao.findExpenseById(expenseId)
                ?: return@withTransaction Outcome.Rejected(listOf("Không tìm thấy khoản chi phí."))
            if (FarmRecordStatus.normalizeFinancial(expense.status) == FarmRecordStatus.VOID) {
                return@withTransaction Outcome.Rejected(listOf("Khoản chi phí này đã được hủy trước đó."))
            }
            financeDao.voidExpense(expenseId)
            Outcome.Ok(Unit)
        }
    }

    suspend fun createReminder(
        farmId: String = LandPlotRepository.DEFAULT_FARM_ID,
        plantingId: String? = null,
        title: String,
        dueAtMillis: Long
    ): Outcome<ReminderEntity> {
        if (title.isBlank()) {
            return Outcome.Rejected(listOf("Nội dung nhắc việc không được để trống"))
        }
        val now = clock.nowEpochMs()
        val entity = ReminderEntity(
            id = EntityId.new("rem").value,
            farmId = farmId,
            plantingId = plantingId,
            title = title.trim(),
            dueAt = dueAtMillis,
            completedAt = null,
            status = FarmRecordStatus.PENDING,
            createdAt = now,
            updatedAt = now
        )
        reminderDao.insert(entity)
        return Outcome.Ok(entity)
    }

    suspend fun toggleReminderCompleted(reminderId: String, completed: Boolean) {
        val now = clock.nowEpochMs()
        reminderDao.setCompleted(
            reminderId = reminderId,
            completed = completed,
            completedAt = if (completed) now else null,
            updatedAt = now
        )
    }

    suspend fun updateReminder(
        reminderId: String,
        plantingId: String?,
        title: String,
        dueAtMillis: Long
    ): Outcome<Unit> {
        if (title.isBlank()) {
            return Outcome.Rejected(listOf("Nội dung nhắc việc không được để trống"))
        }
        reminderDao.findById(reminderId)
            ?: return Outcome.Rejected(listOf("Không tìm thấy nhắc việc cần sửa."))
        reminderDao.updateReminder(
            reminderId = reminderId,
            plantingId = plantingId,
            title = title.trim(),
            dueAt = dueAtMillis,
            updatedAt = clock.nowEpochMs()
        )
        return Outcome.Ok(Unit)
    }

    suspend fun deleteReminder(reminderId: String): Outcome<Unit> {
        reminderDao.findById(reminderId)
            ?: return Outcome.Rejected(listOf("Không tìm thấy nhắc việc cần xóa."))
        reminderDao.deleteById(reminderId)
        return Outcome.Ok(Unit)
    }

    suspend fun updateUserProfile(
        userId: String = LandPlotRepository.DEFAULT_USER_ID,
        displayName: String,
        email: String,
        phone: String? = null
    ): Outcome<UserEntity> {
        if (displayName.isBlank()) {
            return Outcome.Rejected(listOf("Họ và tên không được để trống"))
        }
        val now = clock.nowEpochMs()
        val existing = userDao.findById(userId)
        val updated = UserEntity(
            id = userId,
            email = email.trim().ifBlank { existing?.email ?: "local@nong-san-xanh.app" },
            displayName = displayName.trim(),
            phone = phone?.trim() ?: existing?.phone ?: "",
            passwordHash = existing?.passwordHash ?: "",
            status = existing?.status ?: "ACTIVE",
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        if (existing != null) {
            userDao.update(updated)
        } else {
            userDao.insert(updated)
        }
        return Outcome.Ok(updated)
    }

    suspend fun exportFullBackupJson(): String {
        val root = JSONObject()
        root.put("version", 4)
        root.put("schemaVersion", 4)
        root.put("exportedAt", clock.nowEpochMs())

        root.put("users", JSONArray().apply {
            for (u in userDao.listAll()) {
                put(JSONObject().apply {
                    put("id", u.id); put("email", u.email); put("displayName", u.displayName)
                    put("phone", u.phone); put("passwordHash", u.passwordHash); put("status", u.status)
                    put("createdAt", u.createdAt); put("updatedAt", u.updatedAt)
                })
            }
        })
        root.put("farms", JSONArray().apply {
            for (f in database.farmDao().listAll()) {
                put(JSONObject().apply {
                    put("id", f.id); put("ownerId", f.ownerId); put("name", f.name)
                    put("address", f.address); put("timezone", f.timezone)
                    put("createdAt", f.createdAt); put("updatedAt", f.updatedAt)
                })
            }
        })
        root.put("plots", JSONArray().apply {
            for (p in database.plotDao().listAll()) {
                put(JSONObject().apply {
                    put("id", p.id); put("farmId", p.farmId); put("name", p.name)
                    put("areaM2", p.areaM2); put("location", p.location); put("note", p.note)
                    put("photoUri", p.photoUri); put("archived", p.archived)
                    put("createdAt", p.createdAt); put("updatedAt", p.updatedAt)
                })
            }
        })
        root.put("crops", JSONArray().apply {
            for (c in database.cropDao().listAll()) {
                put(JSONObject().apply {
                    put("id", c.id); put("farmId", c.farmId); put("name", c.name)
                    put("variety", c.variety); put("growthDays", c.growthDays); put("note", c.note)
                    put("photoUri", c.photoUri); put("archived", c.archived)
                    put("createdAt", c.createdAt); put("updatedAt", c.updatedAt)
                })
            }
        })
        root.put("plantings", JSONArray().apply {
            for (p in database.plantingDao().listAll()) {
                put(JSONObject().apply {
                    put("id", p.id); put("plotId", p.plotId); put("cropId", p.cropId)
                    put("name", p.name); put("areaM2x100", p.areaM2x100)
                    put("plantedOn", p.plantedOn); put("expectedHarvestOn", p.expectedHarvestOn)
                    put("endedOn", p.endedOn); put("status", p.status)
                    put("createdAt", p.createdAt); put("updatedAt", p.updatedAt)
                })
            }
        })
        root.put("activities", JSONArray().apply {
            for (a in activityDao.listAll()) {
                put(JSONObject().apply {
                    put("id", a.id); put("plantingId", a.plantingId); put("type", a.type)
                    put("title", a.title); put("performedAt", a.performedAt)
                    put("note", a.note); put("createdAt", a.createdAt)
                })
            }
        })
        root.put("harvests", JSONArray().apply {
            for (h in inventoryDao.listAllHarvests()) {
                put(JSONObject().apply {
                    put("id", h.id); put("plantingId", h.plantingId); put("quantityGrams", h.quantityGrams)
                    put("harvestedAt", h.harvestedAt); put("note", h.note); put("createdAt", h.createdAt)
                })
            }
        })
        root.put("stock_lots", JSONArray().apply {
            for (l in inventoryDao.listAllStockLots()) {
                put(JSONObject().apply {
                    put("id", l.id); put("farmId", l.farmId); put("cropId", l.cropId)
                    put("harvestId", l.harvestId); put("lotCode", l.lotCode)
                    put("receivedAt", l.receivedAt); put("expiresOn", l.expiresOn); put("createdAt", l.createdAt)
                })
            }
        })
        root.put("sales", JSONArray().apply {
            for (s in financeDao.listAllSales()) {
                put(JSONObject().apply {
                    put("id", s.id); put("farmId", s.farmId); put("customerName", s.customerName)
                    put("soldAt", s.soldAt); put("status", s.status); put("totalVnd", s.totalVnd)
                    put("voidedAt", s.voidedAt); put("createdAt", s.createdAt)
                })
            }
        })
        root.put("sale_items", JSONArray().apply {
            for (si in financeDao.listAllSaleItems()) {
                put(JSONObject().apply {
                    put("id", si.id); put("saleId", si.saleId); put("lotId", si.lotId)
                    put("quantityGrams", si.quantityGrams); put("unitPriceVndPerKg", si.unitPriceVndPerKg)
                    put("lineTotalVnd", si.lineTotalVnd)
                })
            }
        })
        root.put("stock_movements", JSONArray().apply {
            for (m in inventoryDao.listAllStockMovements()) {
                put(JSONObject().apply {
                    put("id", m.id); put("lotId", m.lotId); put("saleItemId", m.saleItemId)
                    put("type", m.type); put("quantityDeltaGrams", m.quantityDeltaGrams)
                    put("occurredAt", m.occurredAt); put("reason", m.reason)
                })
            }
        })
        root.put("expenses", JSONArray().apply {
            for (e in financeDao.listAllExpenses()) {
                put(JSONObject().apply {
                    put("id", e.id); put("farmId", e.farmId); put("plantingId", e.plantingId)
                    put("category", e.category); put("description", e.description)
                    put("amountVnd", e.amountVnd); put("paidAt", e.paidAt)
                    put("status", e.status); put("createdAt", e.createdAt)
                })
            }
        })
        root.put("reminders", JSONArray().apply {
            for (r in reminderDao.listAll()) {
                put(JSONObject().apply {
                    put("id", r.id); put("farmId", r.farmId); put("plantingId", r.plantingId)
                    put("title", r.title); put("dueAt", r.dueAt); put("completedAt", r.completedAt)
                    put("status", r.status); put("createdAt", r.createdAt); put("updatedAt", r.updatedAt)
                })
            }
        })

        return root.toString(2)
    }

    suspend fun restoreFromBackupJson(rawJson: String): Outcome<Unit> {
        return try {
            val root = JSONObject(rawJson)
            val now = clock.nowEpochMs()
            database.withTransaction {
                root.optJSONArray("users")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        userDao.insert(
                            UserEntity(
                                id = o.getString("id"),
                                email = o.getString("email"),
                                displayName = o.getString("displayName"),
                                phone = o.optString("phone", ""),
                                passwordHash = o.optString("passwordHash", ""),
                                status = o.optString("status", "ACTIVE"),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now)
                            )
                        )
                    }
                }
                root.optJSONArray("farms")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        database.farmDao().insert(
                            FarmEntity(
                                id = o.getString("id"),
                                ownerId = o.getString("ownerId"),
                                name = o.getString("name"),
                                address = o.optString("address", ""),
                                timezone = o.optString("timezone", "Asia/Bangkok"),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now)
                            )
                        )
                    }
                }
                root.optJSONArray("plots")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        database.plotDao().insert(
                            LandPlotEntity(
                                id = o.getString("id"),
                                farmId = o.getString("farmId"),
                                name = o.getString("name"),
                                areaM2 = o.getLong("areaM2"),
                                location = o.optString("location", ""),
                                note = o.optString("note", ""),
                                photoUri = o.optString("photoUri").takeIf { it.isNotEmpty() && !o.isNull("photoUri") },
                                archived = o.optBoolean("archived", false),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now)
                            )
                        )
                    }
                }
                root.optJSONArray("crops")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        database.cropDao().insert(
                            CropEntity(
                                id = o.getString("id"),
                                farmId = o.getString("farmId"),
                                name = o.getString("name"),
                                variety = o.optString("variety").takeIf { it.isNotEmpty() && !o.isNull("variety") },
                                growthDays = if (o.has("growthDays") && !o.isNull("growthDays")) o.optInt("growthDays") else null,
                                note = o.optString("note", ""),
                                photoUri = o.optString("photoUri").takeIf { it.isNotEmpty() && !o.isNull("photoUri") },
                                archived = o.optBoolean("archived", false),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now)
                            )
                        )
                    }
                }
                root.optJSONArray("plantings")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        database.plantingDao().upsert(
                            PlantingEntity(
                                id = o.getString("id"),
                                plotId = o.getString("plotId"),
                                cropId = o.getString("cropId"),
                                name = o.getString("name"),
                                areaM2x100 = o.getLong("areaM2x100"),
                                plantedOn = o.getString("plantedOn"),
                                expectedHarvestOn = o.getString("expectedHarvestOn"),
                                endedOn = o.optString("endedOn").takeIf { it.isNotEmpty() && !o.isNull("endedOn") },
                                status = o.optString("status", "ACTIVE"),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now)
                            )
                        )
                    }
                }
                root.optJSONArray("activities")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        activityDao.insert(
                            ActivityEntity(
                                id = o.getString("id"),
                                plantingId = o.getString("plantingId"),
                                type = o.optString("type", "CARE"),
                                title = o.getString("title"),
                                performedAt = o.getLong("performedAt"),
                                note = o.optString("note", ""),
                                createdAt = o.optLong("createdAt", now)
                            )
                        )
                    }
                }
                root.optJSONArray("harvests")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        inventoryDao.insertHarvest(
                            HarvestEntity(
                                id = o.getString("id"),
                                plantingId = o.getString("plantingId"),
                                quantityGrams = o.getLong("quantityGrams"),
                                harvestedAt = o.getLong("harvestedAt"),
                                note = o.optString("note", ""),
                                createdAt = o.optLong("createdAt", now)
                            )
                        )
                    }
                }
                root.optJSONArray("stock_lots")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        inventoryDao.insertStockLot(
                            StockLotEntity(
                                id = o.getString("id"),
                                farmId = o.getString("farmId"),
                                cropId = o.getString("cropId"),
                                harvestId = o.optString("harvestId").takeIf { it.isNotEmpty() && !o.isNull("harvestId") },
                                lotCode = o.getString("lotCode"),
                                receivedAt = o.getLong("receivedAt"),
                                expiresOn = o.optString("expiresOn").takeIf { it.isNotEmpty() && !o.isNull("expiresOn") },
                                createdAt = o.optLong("createdAt", now)
                            )
                        )
                    }
                }
                root.optJSONArray("sales")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        financeDao.insertSale(
                            SaleEntity(
                                id = o.getString("id"),
                                farmId = o.optString("farmId", LandPlotRepository.DEFAULT_FARM_ID),
                                customerName = o.optString("customerName").takeIf { it.isNotEmpty() && !o.isNull("customerName") },
                                soldAt = o.getLong("soldAt"),
                                status = FarmRecordStatus.normalizeFinancial(o.optString("status", FarmRecordStatus.POSTED)),
                                totalVnd = o.getLong("totalVnd"),
                                voidedAt = if (o.isNull("voidedAt")) null else o.optLong("voidedAt"),
                                createdAt = o.optLong("createdAt", now)
                            )
                        )
                    }
                }
                root.optJSONArray("sale_items")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        financeDao.insertSaleItem(
                            SaleItemEntity(
                                id = o.getString("id"),
                                saleId = o.getString("saleId"),
                                lotId = o.getString("lotId"),
                                quantityGrams = o.getLong("quantityGrams"),
                                unitPriceVndPerKg = o.getLong("unitPriceVndPerKg"),
                                lineTotalVnd = o.getLong("lineTotalVnd")
                            )
                        )
                    }
                }
                root.optJSONArray("stock_movements")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        inventoryDao.insertStockMovement(
                            StockMovementEntity(
                                id = o.getString("id"),
                                lotId = o.getString("lotId"),
                                saleItemId = o.optString("saleItemId").takeIf { it.isNotEmpty() && !o.isNull("saleItemId") },
                                type = o.getString("type"),
                                quantityDeltaGrams = o.getLong("quantityDeltaGrams"),
                                occurredAt = o.getLong("occurredAt"),
                                reason = o.optString("reason", "")
                            )
                        )
                    }
                }
                root.optJSONArray("expenses")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        financeDao.insertExpense(
                            ExpenseEntity(
                                id = o.getString("id"),
                                farmId = o.optString("farmId", LandPlotRepository.DEFAULT_FARM_ID),
                                plantingId = o.optString("plantingId").takeIf { it.isNotEmpty() && !o.isNull("plantingId") },
                                category = o.optString("category", "Vật tư"),
                                description = o.getString("description"),
                                amountVnd = o.getLong("amountVnd"),
                                paidAt = o.getLong("paidAt"),
                                status = FarmRecordStatus.normalizeFinancial(o.optString("status", FarmRecordStatus.POSTED)),
                                createdAt = o.optLong("createdAt", now)
                            )
                        )
                    }
                }
                root.optJSONArray("reminders")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        reminderDao.insert(
                            ReminderEntity(
                                id = o.getString("id"),
                                farmId = o.optString("farmId", LandPlotRepository.DEFAULT_FARM_ID),
                                plantingId = o.optString("plantingId").takeIf { it.isNotEmpty() && !o.isNull("plantingId") },
                                title = o.getString("title"),
                                dueAt = o.getLong("dueAt"),
                                completedAt = if (o.isNull("completedAt")) null else o.optLong("completedAt"),
                                status = FarmRecordStatus.normalizeReminder(o.optString("status", FarmRecordStatus.PENDING)),
                                createdAt = o.optLong("createdAt", now),
                                updatedAt = o.optLong("updatedAt", now)
                            )
                        )
                    }
                }
            }
            Outcome.Ok(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Outcome.Rejected(listOf("Tệp sao lưu không hợp lệ: ${e.message ?: "Lỗi định dạng JSON"}"))
        }
    }
}
