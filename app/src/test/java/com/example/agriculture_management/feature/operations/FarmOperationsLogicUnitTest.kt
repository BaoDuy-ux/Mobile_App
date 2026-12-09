package com.example.agriculture_management.feature.operations

import com.example.agriculture_management.data.local.dao.ActivityRecordRow
import com.example.agriculture_management.data.local.dao.CropInventoryBalanceRow
import com.example.agriculture_management.data.local.dao.FarmReportSummary
import com.example.agriculture_management.data.local.dao.HarvestRecordRow
import com.example.agriculture_management.data.local.dao.StockLotDetailRow
import com.example.agriculture_management.data.repository.FarmRecordStatus
import com.example.agriculture_management.data.local.entity.ExpenseEntity
import com.example.agriculture_management.data.local.entity.SaleEntity
import com.example.agriculture_management.ui.buildRoomLogs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FarmOperationsLogicUnitTest {

    @Test
    fun reportSummary_calculatesNetProfitAndHarvestKg() {
        val summary = FarmReportSummary(
            totalRevenueVnd = 950_000L,
            totalExpenseVnd = 300_000L,
            totalHarvestGrams = 52_500L
        )
        assertEquals(650_000L, summary.netProfitVnd)
        assertEquals(52.5, summary.totalHarvestKg, 0.001)
    }

    @Test
    fun inventoryAndLotRows_convertGramsToKg() {
        val balance = CropInventoryBalanceRow(cropId = "c1", cropName = "Rau cải", totalGrams = 35_000L)
        val lot = StockLotDetailRow("l1", "LOT-20261208-0001", "c1", "Rau cải", 1_000L, null, 18_500L)
        assertEquals(35, balance.totalKg)
        assertEquals(18, lot.availableKg)
    }

    @Test
    fun buildRoomLogs_filtersVoidRecordsAndAssignsCorrectKindsAndSourceIds() {
        val state = FarmOperationsUiState(
            activities = listOf(
                ActivityRecordRow("a1", "pl1", "plot1", "Vụ A", "Vườn 1", "Rau cải", "WATER", "Tưới sáng", 100L, ""),
                ActivityRecordRow("a2", "pl1", "plot1", "Vụ A", "Vườn 1", "Rau cải", "HARVEST", "Thu hoạch 20kg", 200L, "")
            ),
            harvests = listOf(
                HarvestRecordRow("h1", "pl1", "plot1", "Vườn 1", "c1", "Rau cải", 20_000L, 200L, "")
            ),
            sales = listOf(
                SaleEntity("sale-1", "f1", "Cô Ba", 300L, FarmRecordStatus.POSTED, 400_000L, null, 300L),
                SaleEntity("sale-2", "f1", "Khách lẻ", 250L, FarmRecordStatus.VOID, 100_000L, 260L, 250L)
            ),
            expenses = listOf(
                ExpenseEntity("exp-1", "f1", "pl1", "Phân bón", "Mua NPK", 120_000L, 400L, FarmRecordStatus.POSTED, 400L),
                ExpenseEntity("exp-2", "f1", "pl1", "Vật tư", "Hủy nhầm", 50_000L, 150L, FarmRecordStatus.VOID, 150L)
            )
        )

        val logs = buildRoomLogs(state)
        assertEquals(4, logs.size)

        val expenseLog = logs[0]
        assertEquals(2, expenseLog.kind)
        assertEquals(120_000, expenseLog.amount)
        assertEquals("exp-1", expenseLog.sourceId)
        assertTrue(expenseLog.canVoid)

        val saleLog = logs[1]
        assertEquals(1, saleLog.kind)
        assertEquals(400_000, saleLog.amount)
        assertEquals("sale-1", saleLog.sourceId)
        assertTrue(saleLog.canVoid)

        val harvestLog = logs[2]
        assertEquals(0, harvestLog.kind)
        assertEquals(20, harvestLog.amount)
        assertFalse(harvestLog.canVoid)

        val careLog = logs[3]
        assertEquals(3, careLog.kind)
        assertFalse(careLog.canVoid)
        assertTrue(careLog.canEditCare)
        assertEquals("a1", careLog.sourceId)
        assertEquals("WATER", careLog.activityType)
        assertFalse(harvestLog.canEditCare)
        assertFalse(saleLog.canEditCare)
        assertFalse(expenseLog.canEditCare)
    }

    @Test
    fun buildRoomLogs_handlesEmptyStateSafely() {
        val logs = buildRoomLogs(FarmOperationsUiState())
        assertTrue(logs.isEmpty())
    }

    @Test
    fun activityTypeToFarmLogKind_mapsSprayAndOtherCareTypes() {
        assertEquals(4, activityTypeToFarmLogKind("spray"))
        assertEquals(3, activityTypeToFarmLogKind("WATER"))
        assertEquals(3, activityTypeToFarmLogKind("UNKNOWN"))
    }

    @Test
    fun stockLotDetailRow_handlesZeroBalance() {
        val emptyLot = StockLotDetailRow("l2", "LOT-02", "c1", "Ớt", 2_000L, "2026-12-30", 0L)
        assertEquals(0, emptyLot.availableKg)
    }
}
