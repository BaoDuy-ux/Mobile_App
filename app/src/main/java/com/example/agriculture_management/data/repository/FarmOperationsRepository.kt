package com.example.agriculture_management.data.repository

import androidx.room.withTransaction
import com.example.agriculture_management.core.EntityId
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.local.dao.ActivityRecordRow
import com.example.agriculture_management.data.local.dao.CategoryExpenseTotal
import com.example.agriculture_management.data.local.dao.CropHarvestTotal
import com.example.agriculture_management.data.local.dao.CropInventoryBalanceRow
import com.example.agriculture_management.data.local.dao.CropRevenueTotal
import com.example.agriculture_management.data.local.dao.FarmReportSummary
import com.example.agriculture_management.data.local.dao.HarvestRecordRow
import com.example.agriculture_management.data.local.dao.MonthlyFinanceRow
import com.example.agriculture_management.data.local.dao.MonthlyHarvestRow
import com.example.agriculture_management.data.local.dao.ReminderRow
import com.example.agriculture_management.data.local.dao.StockLotDetailRow
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.data.local.entity.ActivityEntity
import com.example.agriculture_management.data.local.entity.ExpenseEntity
import com.example.agriculture_management.data.local.entity.HarvestEntity
import com.example.agriculture_management.data.local.entity.ReminderEntity
import com.example.agriculture_management.data.local.entity.SaleEntity
import com.example.agriculture_management.data.local.entity.SaleItemEntity
import com.example.agriculture_management.data.local.entity.StockLotEntity
import com.example.agriculture_management.data.local.entity.StockMovementEntity
import com.example.agriculture_management.data.local.entity.UserEntity
import com.example.agriculture_management.platform.clock.AppClock
import com.example.agriculture_management.platform.clock.SystemAppClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    private val backupManager = FarmBackupManager(database, clock)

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

        return combine(kpiFlow, breakdownFlow, reportDao.observeMonthlyStockChanges(farmId)) { (rev, exp, harv), breakdowns, stockChanges ->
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
                monthlyHarvest = breakdowns[5] as List<MonthlyHarvestRow>,
                monthlyStockChanges = stockChanges
            )
        }
    }

    suspend fun recordCareActivity(
        plantingId: String,
        type: String,
        title: String,
        note: String,
        performedAt: Long = clock.nowEpochMs(),
        photoUri: String? = null,
        irrigationMinutes: Int? = null,
        isolationDays: Int? = null
    ): Outcome<ActivityEntity> {
        if (title.isBlank()) {
            return Outcome.Rejected(listOf("Tiêu đề công việc không được để trống"))
        }
        if (irrigationMinutes != null && (type != "WATER" || irrigationMinutes !in 1..1440)) {
            return Outcome.Rejected(listOf("Thời lượng tưới phải từ 1 đến 1.440 phút."))
        }
        IsolationPolicy.validationError(type, isolationDays)?.let { message ->
            return Outcome.Rejected(listOf(message))
        }
        val now = clock.nowEpochMs()
        val entity = ActivityEntity(
            id = EntityId.new("act").value,
            plantingId = plantingId,
            type = type.ifBlank { "CARE" },
            title = title.trim(),
            performedAt = performedAt,
            note = note.trim(),
            photoUri = photoUri?.trim()?.ifBlank { null },
            createdAt = now,
            irrigationMinutes = irrigationMinutes,
            isolationDays = isolationDays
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
            performedAt = performedAt ?: current.performedAt,
            irrigationMinutes = if (cleanType == "WATER") current.irrigationMinutes else null,
            isolationDays = if (cleanType == "SPRAY") current.isolationDays else null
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

    private fun newLotCode(dateCode: String): String =
        "LOT-$dateCode-${java.util.UUID.randomUUID().toString().replace("-", "").take(8).uppercase()}"

    suspend fun recordHarvest(
        farmId: String = LandPlotRepository.DEFAULT_FARM_ID,
        plantingId: String,
        cropId: String,
        quantityKg: Int,
        note: String = "",
        harvestedAt: Long = clock.nowEpochMs(),
        photoUri: String? = null,
        expiresOn: String? = null
    ): Outcome<HarvestEntity> {
        if (expiresOn != null) {
            val day = java.time.Instant.ofEpochMilli(harvestedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            val expiry = runCatching { java.time.LocalDate.parse(expiresOn) }.getOrNull()
            if (expiry == null || expiry < day) return Outcome.Rejected(listOf("Hạn dùng không hợp lệ"))
        }
        if (quantityKg <= 0) {
            return Outcome.Rejected(listOf("Sản lượng thu hoạch phải lớn hơn 0 kg"))
        }
        val now = clock.nowEpochMs()
        val cleanPhoto = photoUri?.trim()?.ifBlank { null }
        val quantityGrams = quantityKg.toLong() * 1000L
        val dateCode = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(harvestedAt))

        return database.withTransaction {
            val planting = database.plantingDao().findById(plantingId)
                ?: return@withTransaction Outcome.Rejected(listOf("Không tìm thấy vụ trồng cần thu hoạch."))
            if (planting.endedOn != null || planting.status !in setOf("ACTIVE", "PLANNED")) {
                return@withTransaction Outcome.Rejected(listOf("Vụ trồng này đã kết thúc, không thể ghi thu hoạch."))
            }
            val plot = database.plotDao().findAnyById(planting.plotId)
                ?: return@withTransaction Outcome.Rejected(listOf("Không tìm thấy thửa đất của vụ trồng."))
            if (plot.farmId != farmId) {
                return@withTransaction Outcome.Rejected(listOf("Vụ trồng không thuộc nông trại hiện tại."))
            }
            activityDao.latestSprayWithIsolation(plantingId, harvestedAt)?.let { spray ->
                val isolation = spray.isolationDays
                if (isolation != null) {
                    IsolationPolicy.harvestBlockMessage(spray.performedAt, isolation, harvestedAt)?.let { message ->
                        return@withTransaction Outcome.Rejected(listOf(message))
                    }
                }
            }
            val resolvedCropId = if (planting.cropId == cropId) cropId else planting.cropId
            if (planting.status == "PLANNED") {
                database.plantingDao().activate(plantingId, "ACTIVE", now)
            }
            val harvest = HarvestEntity(
                id = EntityId.new("harv").value,
                plantingId = plantingId,
                quantityGrams = quantityGrams,
                harvestedAt = harvestedAt,
                note = note.trim(),
                photoUri = cleanPhoto,
                createdAt = now
            )
            val lot = StockLotEntity(
                id = EntityId.new("lot").value,
                farmId = farmId,
                cropId = resolvedCropId,
                harvestId = harvest.id,
                lotCode = newLotCode(dateCode),
                receivedAt = harvestedAt,
                expiresOn = expiresOn,
                createdAt = now
            )
            val movement = StockMovementEntity(
                id = EntityId.new("mov").value,
                lotId = lot.id,
                saleItemId = null,
                type = "HARVEST_IN",
                quantityDeltaGrams = quantityGrams,
                occurredAt = harvestedAt,
                reason = note.ifBlank { "Nhập kho từ thu hoạch" }
            )
            val activity = ActivityEntity(
                id = EntityId.new("act").value,
                plantingId = plantingId,
                type = "HARVEST",
                title = "Thu hoạch ${quantityKg}kg",
                performedAt = harvestedAt,
                note = note.trim(),
                photoUri = cleanPhoto,
                createdAt = now
            )
            inventoryDao.insertHarvest(harvest)
            inventoryDao.insertStockLot(lot)
            inventoryDao.insertStockMovement(movement)
            activityDao.insert(activity)
            Outcome.Ok(harvest)
        }
    }

    suspend fun recordSaleFifo(
        farmId: String = LandPlotRepository.DEFAULT_FARM_ID,
        cropName: String,
        quantityKg: Int,
        totalAmountVnd: Long,
        customerName: String = "Khách lẻ",
        soldAt: Long = clock.nowEpochMs()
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
            val soldDay = java.time.Instant.ofEpochMilli(soldAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            val soldDayEndMillis = soldDay.plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            val availableLots = inventoryDao.findAvailableLotsFifo(farmId, cropName, soldDay.toString(), soldDayEndMillis)
            val totalAvailableGrams = availableLots.sumOf { it.availableGrams }
            if (totalAvailableGrams < requiredGrams) {
                val availableKg = totalAvailableGrams / 1000L
                return@withTransaction Outcome.Rejected(
                    listOf("Tồn kho đủ hạn bán $cropName chỉ còn ${availableKg}kg, không đủ xuất bán ${quantityKg}kg")
                )
            }

            val sale = SaleEntity(
                id = EntityId.new("sale").value,
                farmId = farmId,
                customerName = customerName.trim().ifBlank { "Khách lẻ" },
                soldAt = soldAt,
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
                    lotCode = newLotCode(dateCode),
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
        amountVnd: Long,
        paidAt: Long = clock.nowEpochMs()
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
            paidAt = paidAt,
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

    suspend fun moveTask(farmId: String, reminderId: String, status: String): Outcome<Unit> {
        if (!FarmRecordStatus.isOpenReminder(status) && status != FarmRecordStatus.DONE) {
            return Outcome.Rejected(listOf("Trạng thái công việc không hợp lệ."))
        }
        val now = clock.nowEpochMs()
        val completedAt = now.takeIf { status == FarmRecordStatus.DONE }
        return if (reminderDao.moveTask(farmId, reminderId, status, completedAt, now) == 1) Outcome.Ok(Unit)
        else Outcome.Rejected(listOf("Không tìm thấy công việc trong nông trại này."))
    }

    suspend fun postponeTask(farmId: String, reminderId: String): Outcome<Unit> =
        if (reminderDao.postponeOneHour(farmId, reminderId, clock.nowEpochMs()) == 1) Outcome.Ok(Unit)
        else Outcome.Rejected(listOf("Công việc không còn chờ thực hiện."))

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

    suspend fun exportFarmBackup(farmId: String) = backupManager.exportFarm(farmId)

    suspend fun restoreFarmBackup(rawJson: String, farmId: String) =
        backupManager.restoreFarm(rawJson, farmId)

    internal suspend fun exportFullBackupJson(): String = backupManager.exportFullBackupJson()

    internal suspend fun restoreFromBackupJson(rawJson: String): Outcome<Unit> =
        backupManager.restoreFromBackupJson(rawJson)
}
