package com.example.agriculture_management.feature.operations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.local.dao.ActivityRecordRow
import com.example.agriculture_management.data.local.dao.CropInventoryBalanceRow
import com.example.agriculture_management.data.local.dao.FarmReportSummary
import com.example.agriculture_management.data.local.dao.HarvestRecordRow
import com.example.agriculture_management.data.local.dao.ReminderRow
import com.example.agriculture_management.data.local.dao.StockLotDetailRow
import com.example.agriculture_management.data.local.entity.ExpenseEntity
import com.example.agriculture_management.data.local.entity.SaleEntity
import com.example.agriculture_management.data.repository.FarmOperationsRepository
import com.example.agriculture_management.data.repository.LandPlotRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FarmOperationsUiState(
    val activities: List<ActivityRecordRow> = emptyList(),
    val harvests: List<HarvestRecordRow> = emptyList(),
    val inventory: List<CropInventoryBalanceRow> = emptyList(),
    val stockLots: List<StockLotDetailRow> = emptyList(),
    val sales: List<SaleEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val reminders: List<ReminderRow> = emptyList(),
    val report: FarmReportSummary = FarmReportSummary(),
    val lastBackupJson: String? = null,
    val loading: Boolean = true,
    val saving: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null
)

class FarmOperationsViewModel(
    private val repository: FarmOperationsRepository,
    private val farmId: String = LandPlotRepository.DEFAULT_FARM_ID
) : ViewModel() {

    private val _uiState = MutableStateFlow(FarmOperationsUiState())
    val uiState: StateFlow<FarmOperationsUiState> = _uiState.asStateFlow()

    init {
        observeAllStreams()
    }

    private data class StreamSnapshot(
        val activities: List<ActivityRecordRow>,
        val harvests: List<HarvestRecordRow>,
        val inventory: List<CropInventoryBalanceRow>,
        val stockLots: List<StockLotDetailRow>,
        val sales: List<SaleEntity>,
        val expenses: List<ExpenseEntity>,
        val reminders: List<ReminderRow>,
        val report: FarmReportSummary
    )

    private fun observeAllStreams() {
        viewModelScope.launch {
            try {
                val primaryFlow = combine(
                    repository.observeActivities(farmId),
                    repository.observeHarvests(farmId),
                    repository.observeInventory(farmId),
                    repository.observeStockLots(farmId),
                    repository.observeSales(farmId)
                ) { acts, harvs, inv, lots, sales ->
                    arrayOf(acts, harvs, inv, lots, sales)
                }

                val secondaryFlow = combine(
                    repository.observeExpenses(farmId),
                    repository.observeReminders(farmId),
                    repository.observeReportSummary(farmId)
                ) { exps, rems, rep -> Triple(exps, rems, rep) }

                combine(primaryFlow, secondaryFlow) { primary, (exps, rems, rep) ->
                    @Suppress("UNCHECKED_CAST")
                    StreamSnapshot(
                        activities = primary[0] as List<ActivityRecordRow>,
                        harvests = primary[1] as List<HarvestRecordRow>,
                        inventory = primary[2] as List<CropInventoryBalanceRow>,
                        stockLots = primary[3] as List<StockLotDetailRow>,
                        sales = primary[4] as List<SaleEntity>,
                        expenses = exps,
                        reminders = rems,
                        report = rep
                    )
                }.collect { snap ->
                    _uiState.update { current ->
                        current.copy(
                            activities = snap.activities,
                            harvests = snap.harvests,
                            inventory = snap.inventory,
                            stockLots = snap.stockLots,
                            sales = snap.sales,
                            expenses = snap.expenses,
                            reminders = snap.reminders,
                            report = snap.report,
                            loading = false
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(loading = false, error = e.message ?: "Không thể tải dữ liệu vận hành nông trại")
                }
            }
        }
    }

    fun recordCareActivity(
        plantingId: String,
        type: String,
        title: String,
        note: String,
        performedAt: Long? = null,
        photoUri: String? = null,
        isolationDays: Int? = null,
        onSuccess: () -> Unit = {}
    ) = executeMutation(onSuccess) {
        if (performedAt != null) {
            repository.recordCareActivity(
                plantingId = plantingId,
                type = type,
                title = title,
                note = note,
                performedAt = performedAt,
                photoUri = photoUri,
                isolationDays = isolationDays
            )
        } else {
            repository.recordCareActivity(
                plantingId = plantingId,
                type = type,
                title = title,
                note = note,
                photoUri = photoUri,
                isolationDays = isolationDays
            )
        }
    }

    fun recordIrrigation(plantingId: String, minutes: Int, note: String, onSuccess: () -> Unit = {}) =
        executeMutation(onSuccess) {
            repository.recordCareActivity(plantingId, "WATER", "Đã tưới nước", note, irrigationMinutes = minutes)
        }

    fun recordHarvest(
        plantingId: String,
        cropId: String,
        quantityKg: Int,
        note: String,
        harvestedAt: Long? = null,
        expiresOn: String? = null,
        photoUri: String? = null,
        onSuccess: () -> Unit = {}
    ) = executeMutation(onSuccess) {
        if (harvestedAt != null) {
            repository.recordHarvest(
                expiresOn = expiresOn,
                farmId = farmId,
                plantingId = plantingId,
                cropId = cropId,
                quantityKg = quantityKg,
                note = note,
                harvestedAt = harvestedAt,
                photoUri = photoUri
            )
        } else {
            repository.recordHarvest(
                expiresOn = expiresOn,
                farmId = farmId,
                plantingId = plantingId,
                cropId = cropId,
                quantityKg = quantityKg,
                note = note,
                photoUri = photoUri
            )
        }
    }

    fun recordSale(
        cropName: String,
        quantityKg: Int,
        totalAmountVnd: Long,
        customerName: String = "Khách lẻ",
        soldAt: Long? = null,
        onSuccess: () -> Unit = {}
    ) = executeMutation(onSuccess) {
        if (soldAt != null) {
            repository.recordSaleFifo(
                farmId = farmId,
                cropName = cropName,
                quantityKg = quantityKg,
                totalAmountVnd = totalAmountVnd,
                customerName = customerName,
                soldAt = soldAt
            )
        } else {
            repository.recordSaleFifo(
                farmId = farmId,
                cropName = cropName,
                quantityKg = quantityKg,
                totalAmountVnd = totalAmountVnd,
                customerName = customerName
            )
        }
    }

    fun recordExpense(
        plantingId: String? = null,
        category: String,
        description: String,
        amountVnd: Long,
        paidAt: Long? = null,
        onSuccess: () -> Unit = {}
    ) = executeMutation(onSuccess) {
        if (paidAt != null) {
            repository.recordExpense(
                farmId = farmId,
                plantingId = plantingId,
                category = category,
                description = description,
                amountVnd = amountVnd,
                paidAt = paidAt
            )
        } else {
            repository.recordExpense(
                farmId = farmId,
                plantingId = plantingId,
                category = category,
                description = description,
                amountVnd = amountVnd
            )
        }
    }

    fun voidSale(saleId: String, onSuccess: () -> Unit = {}) = executeMutation(onSuccess) {
        repository.voidSaleAndRestoreStock(saleId)
    }

    fun voidExpense(expenseId: String, onSuccess: () -> Unit = {}) = executeMutation(onSuccess) {
        repository.voidExpense(expenseId)
    }

    fun updateCareActivity(
        activityId: String,
        type: String,
        title: String,
        note: String,
        performedAt: Long? = null,
        onSuccess: () -> Unit = {}
    ) = executeMutation(onSuccess) {
        repository.updateCareActivity(
            activityId = activityId,
            type = type,
            title = title,
            note = note,
            performedAt = performedAt
        )
    }

    fun deleteCareActivity(activityId: String, onSuccess: () -> Unit = {}) = executeMutation(onSuccess) {
        repository.deleteCareActivity(activityId)
    }

    fun adjustStock(
        cropId: String,
        targetKg: Int,
        reason: String = "Điều chỉnh tồn kho",
        onSuccess: () -> Unit = {}
    ) = executeMutation(onSuccess) {
        repository.adjustStockToKg(
            farmId = farmId,
            cropId = cropId,
            targetKg = targetKg,
            reason = reason
        )
    }

    fun addReminder(
        plantingId: String? = null,
        title: String,
        dueAtMillis: Long,
        onSuccess: () -> Unit = {}
    ) = executeMutation(onSuccess) {
        repository.createReminder(
            farmId = farmId,
            plantingId = plantingId,
            title = title,
            dueAtMillis = dueAtMillis
        )
    }

    fun toggleReminder(reminderId: String, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleReminderCompleted(reminderId, completed)
        }
    }

    fun moveTask(reminderId: String, status: String) = executeMutation({}) {
        repository.moveTask(farmId, reminderId, status)
    }

    fun postponeTask(reminderId: String, onSuccess: () -> Unit = {}) = executeMutation(onSuccess) {
        repository.postponeTask(farmId, reminderId)
    }

    fun updateReminder(
        reminderId: String,
        plantingId: String?,
        title: String,
        dueAtMillis: Long,
        onSuccess: () -> Unit = {}
    ) = executeMutation(onSuccess) {
        repository.updateReminder(
            reminderId = reminderId,
            plantingId = plantingId,
            title = title,
            dueAtMillis = dueAtMillis
        )
    }

    fun deleteReminder(reminderId: String, onSuccess: () -> Unit = {}) = executeMutation(onSuccess) {
        repository.deleteReminder(reminderId)
    }

    fun updateProfile(displayName: String, email: String, onSuccess: () -> Unit = {}) =
        executeMutation(onSuccess) {
            repository.updateUserProfile(displayName = displayName, email = email)
        }

    val backupFileName: String
        get() = "farm-" + java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString(farmId.toByteArray(Charsets.UTF_8)) + ".json"

    fun exportBackupJson(onExported: (String) -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(saving = true, error = null) }
            try {
                val json = repository.exportFarmBackup(farmId)
                _uiState.update {
                    it.copy(
                        saving = false,
                        lastBackupJson = json,
                        successMessage = "Đã chuẩn bị dữ liệu nông trại"
                    )
                }
                onExported(json)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(saving = false, error = e.message ?: "Lỗi khi xuất dữ liệu sao lưu")
                }
            }
        }
    }

    fun restoreBackupJson(rawJson: String, onSuccess: () -> Unit = {}) =
        executeMutation(onSuccess) {
            repository.restoreFarmBackup(rawJson, farmId)
        }

    fun clearMessages() {
        _uiState.update { it.copy(error = null, successMessage = null) }
    }

    private fun <T> executeMutation(
        onSuccess: () -> Unit,
        block: suspend () -> Outcome<T>
    ) {
        if (_uiState.value.saving) return
        viewModelScope.launch {
            _uiState.update { it.copy(saving = true, error = null, successMessage = null) }
            try {
                when (val outcome = block()) {
                    is Outcome.Ok -> {
                        _uiState.update { it.copy(saving = false) }
                        onSuccess()
                    }
                    is Outcome.Rejected -> {
                        _uiState.update {
                            it.copy(
                                saving = false,
                                error = outcome.reasons.firstOrNull() ?: "Dữ liệu không hợp lệ"
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(saving = false, error = e.message ?: "Không thể lưu dữ liệu")
                }
            }
        }
    }

    class Factory(
        private val repository: FarmOperationsRepository,
        private val farmId: String = LandPlotRepository.DEFAULT_FARM_ID
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FarmOperationsViewModel(repository, farmId) as T
        }
    }
}

internal fun activityTypeToFarmLogKind(type: String): Int = when (type.trim().uppercase()) {
    "HARVEST" -> 0
    "SPRAY" -> 4
    else -> 3
}
