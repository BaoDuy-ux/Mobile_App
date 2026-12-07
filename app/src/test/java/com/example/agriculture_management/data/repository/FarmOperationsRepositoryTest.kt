package com.example.agriculture_management.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.local.FarmOperationsRepository
import com.example.agriculture_management.data.local.FarmRecordStatus
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.domain.model.CreatePlanting
import com.example.agriculture_management.platform.clock.AppClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FarmOperationsRepositoryTest {

    private lateinit var database: FarmDatabase
    private lateinit var plotRepository: LandPlotRepository
    private lateinit var plantingRepository: PlantingRepository
    private lateinit var opsRepository: FarmOperationsRepository

    private var fakeNow = 1_760_000_000_000L
    private val fakeClock = AppClock { fakeNow }
    private val farmId = LandPlotRepository.DEFAULT_FARM_ID

    private lateinit var plotId: String
    private lateinit var cropId: String
    private lateinit var cropName: String
    private lateinit var plantingId: String

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FarmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        plotRepository = LandPlotRepository(database, fakeClock)
        plantingRepository = PlantingRepository(database, fakeClock)
        opsRepository = FarmOperationsRepository(database, fakeClock)

        plotRepository.ensureDefaultFarm()
        plantingRepository.ensureDefaultCrops(farmId)

        val plot = plotRepository.observePlots(farmId).first().first()
        val crop = plantingRepository.observeCrops(farmId).first().first { it.name == "Rau cải" }
        plotId = plot.id
        cropId = crop.id
        cropName = crop.name
        plantingId = plantingRepository.create(
            farmId,
            CreatePlanting(plotId, cropId, 10_000L, "2026-10-01", "2026-11-15")
        ).getOrThrow()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun recordCareActivity_savesJoinedRowAndRejectsBlankTitle() = runTest {
        val rejected = opsRepository.recordCareActivity(plantingId, "WATER", "   ", "note")
        assertTrue(rejected is Outcome.Rejected)

        val ok = opsRepository.recordCareActivity(
            plantingId = plantingId,
            type = "",
            title = "  Tưới sáng  ",
            note = "  Đủ ẩm  "
        )
        assertTrue(ok is Outcome.Ok)

        val rows = opsRepository.observeActivities(farmId).first()
        assertEquals(1, rows.size)
        assertEquals("CARE", rows.single().type)
        assertEquals("Tưới sáng", rows.single().title)
        assertEquals("Đủ ẩm", rows.single().note)
        assertEquals(cropName, rows.single().cropName)
    }

    @Test
    fun recordHarvest_atomicallyCreatesHarvestLotMovementAndActivity() = runTest {
        assertTrue(opsRepository.recordHarvest(farmId, plantingId, cropId, 0).isRejected())
        assertTrue(opsRepository.recordHarvest(farmId, plantingId, cropId, -5).isRejected())

        val result = opsRepository.recordHarvest(farmId, plantingId, cropId, 25, "Đợt 1")
        assertTrue(result is Outcome.Ok)

        val inventory = opsRepository.observeInventory(farmId).first()
        val cropStock = inventory.first { it.cropId == cropId }
        assertEquals(25_000L, cropStock.totalGrams)
        assertEquals(25, cropStock.totalKg)

        assertEquals(1, database.harvestAndInventoryDao().listAllHarvests().size)
        assertEquals(1, database.harvestAndInventoryDao().listAllStockLots().size)
        val movement = database.harvestAndInventoryDao().listAllStockMovements().single()
        assertEquals("HARVEST_IN", movement.type)
        assertEquals(25_000L, movement.quantityDeltaGrams)

        val activities = opsRepository.observeActivities(farmId).first()
        assertEquals(1, activities.size)
        assertEquals("HARVEST", activities.single().type)
    }

    @Test
    fun recordSaleFifo_deductsOldestLotFirstAndPreventsOverselling() = runTest {
        // Lot 1: 10kg at t0
        opsRepository.recordHarvest(farmId, plantingId, cropId, 10, "Lô cũ")
        val firstLotId = database.harvestAndInventoryDao().listAllStockLots().single().id

        // Lot 2: 15kg at t0 + 1 hour
        fakeNow += 3_600_000L
        opsRepository.recordHarvest(farmId, plantingId, cropId, 15, "Lô mới")
        val secondLotId = database.harvestAndInventoryDao().listAllStockLots()
            .first { it.id != firstLotId }.id

        // Invalid sale inputs rejected
        assertTrue(opsRepository.recordSaleFifo(farmId, cropName, 0, 100_000L).isRejected())
        assertTrue(opsRepository.recordSaleFifo(farmId, cropName, 5, -10_000L).isRejected())
        assertTrue(opsRepository.recordSaleFifo(farmId, cropName, 30, 600_000L).isRejected())

        // Sell 16kg -> must consume 10kg from Lot 1 + 6kg from Lot 2
        fakeNow += 3_600_000L
        val saleOutcome = opsRepository.recordSaleFifo(
            farmId = farmId,
            cropName = cropName,
            quantityKg = 16,
            totalAmountVnd = 320_000L,
            customerName = "Chị Hoa"
        )
        assertTrue(saleOutcome is Outcome.Ok)
        val sale = (saleOutcome as Outcome.Ok).value
        assertEquals(FarmRecordStatus.POSTED, sale.status)
        assertEquals(320_000L, sale.totalVnd)
        assertEquals("Chị Hoa", sale.customerName)

        // Verify remaining stock = 9kg, only Lot 2 remains available
        val remainingLots = database.harvestAndInventoryDao().findAvailableLotsFifo(farmId, cropName)
        assertEquals(1, remainingLots.size)
        assertEquals(secondLotId, remainingLots.single().lotId)
        assertEquals(9_000L, remainingLots.single().availableGrams)

        // Verify SaleItems and SALE_OUT movements match FIFO split
        val saleItems = database.financeDao().listAllSaleItems()
        assertEquals(2, saleItems.size)
        val lot1Item = saleItems.first { it.lotId == firstLotId }
        val lot2Item = saleItems.first { it.lotId == secondLotId }
        assertEquals(10_000L, lot1Item.quantityGrams)
        assertEquals(200_000L, lot1Item.lineTotalVnd)
        assertEquals(6_000L, lot2Item.quantityGrams)
        assertEquals(120_000L, lot2Item.lineTotalVnd)

        // Overselling remaining 9kg must reject and keep stock at 9kg
        assertTrue(opsRepository.recordSaleFifo(farmId, cropName, 10, 200_000L).isRejected())
        val finalStock = opsRepository.observeInventory(farmId).first().first { it.cropId == cropId }
        assertEquals(9_000L, finalStock.totalGrams)
    }

    @Test
    fun recordExpense_validatesInputsAndSavesPostedExpense() = runTest {
        assertTrue(opsRepository.recordExpense(farmId, plantingId, "Vật tư", "  ", 50_000L).isRejected())
        assertTrue(opsRepository.recordExpense(farmId, plantingId, "Vật tư", "Mua phân", 0L).isRejected())
        assertTrue(opsRepository.recordExpense(farmId, plantingId, "Vật tư", "Mua phân", -100L).isRejected())

        val ok = opsRepository.recordExpense(farmId, plantingId, "", "  Mua phân hữu cơ  ", 250_000L)
        assertTrue(ok is Outcome.Ok)
        val saved = (ok as Outcome.Ok).value
        assertEquals("Vật tư", saved.category)
        assertEquals("Mua phân hữu cơ", saved.description)
        assertEquals(FarmRecordStatus.POSTED, saved.status)
        assertEquals(250_000L, saved.amountVnd)
    }

    @Test
    fun reminders_lifecycleDueQueryAndCompletionToggleWork() = runTest {
        assertTrue(opsRepository.createReminder(farmId, plantingId, "   ", fakeNow + 1000L).isRejected())

        val dueSoon = (opsRepository.createReminder(farmId, plantingId, "Tưới rau", fakeNow + 5_000L) as Outcome.Ok).value
        val dueLater = (opsRepository.createReminder(farmId, null, "Kiểm tra kho", fakeNow + 100_000L) as Outcome.Ok).value

        assertEquals(FarmRecordStatus.PENDING, dueSoon.status)
        assertEquals(1, database.reminderDao().findDueReminders(fakeNow + 10_000L).size)

        fakeNow += 2_000L
        opsRepository.toggleReminderCompleted(dueSoon.id, completed = true)
        assertTrue(database.reminderDao().findDueReminders(fakeNow + 10_000L).isEmpty())

        val reminders = opsRepository.observeReminders(farmId).first()
        val doneRow = reminders.first { it.id == dueSoon.id }
        assertEquals(FarmRecordStatus.DONE, doneRow.status)
        assertNotNull(doneRow.completedAt)
        // Pending reminders sort before DONE reminders
        assertEquals(dueLater.id, reminders.first().id)

        opsRepository.toggleReminderCompleted(dueSoon.id, completed = false)
        val reopened = opsRepository.observeReminders(farmId).first().first { it.id == dueSoon.id }
        assertEquals(FarmRecordStatus.PENDING, reopened.status)
        assertNull(reopened.completedAt)
    }

    @Test
    fun observeReportSummary_aggregatesRevenueExpenseHarvestAndExcludesVoidSales() = runTest {
        opsRepository.recordHarvest(farmId, plantingId, cropId, 40)
        val sale1 = (opsRepository.recordSaleFifo(farmId, cropName, 20, 400_000L) as Outcome.Ok).value
        val sale2 = (opsRepository.recordSaleFifo(farmId, cropName, 10, 200_000L) as Outcome.Ok).value
        database.financeDao().voidSale(sale2.id, fakeNow + 500L)

        opsRepository.recordExpense(farmId, plantingId, "Phân bón", "Phân NPK", 150_000L)
        opsRepository.recordExpense(farmId, plantingId, "Nhân công", "Công làm cỏ", 100_000L)

        val summary = opsRepository.observeReportSummary(farmId).first()
        assertEquals(400_000L, summary.totalRevenueVnd)
        assertEquals(250_000L, summary.totalExpenseVnd)
        assertEquals(150_000L, summary.netProfitVnd)
        assertEquals(40_000L, summary.totalHarvestGrams)
        assertEquals(40.0, summary.totalHarvestKg, 0.001)
        assertEquals(2, summary.expenseByCategory.size)
        assertEquals("Phân bón", summary.expenseByCategory.first().category)
        assertEquals(1, summary.harvestByCrop.size)
        assertEquals(cropName, summary.harvestByCrop.first().cropName)
        assertEquals(FarmRecordStatus.POSTED, sale1.status)
    }

    @Test
    fun updateUserProfile_preservesCreatedAtAndRejectsBlankName() = runTest {
        assertTrue(opsRepository.updateUserProfile(displayName = " ", email = "a@b.com").isRejected())

        val initialUser = database.userDao().findById(LandPlotRepository.DEFAULT_USER_ID)!!
        fakeNow += 50_000L
        val updated = (opsRepository.updateUserProfile(
            displayName = "  Nguyễn Minh  ",
            email = "  minh@nongsanxanh.vn  "
        ) as Outcome.Ok).value

        assertEquals("Nguyễn Minh", updated.displayName)
        assertEquals("minh@nongsanxanh.vn", updated.email)
        assertEquals(initialUser.createdAt, updated.createdAt)
        assertEquals(fakeNow, updated.updatedAt)
        // Regression guard: updating user profile must not trigger CASCADE delete on farms/plots
        assertNotNull(database.farmDao().findById(farmId))
        assertTrue(plotRepository.observePlots(farmId).first().isNotEmpty())
    }

    @Test
    fun exportAndRestoreBackupJson_roundTripsDataAndNormalizesLegacyStatuses() = runTest {
        opsRepository.recordCareActivity(plantingId, "SPRAY", "Phun sinh học", "Sáng sớm")
        opsRepository.recordExpense(farmId, plantingId, "Vật tư", "Hạt giống", 120_000L)
        opsRepository.createReminder(farmId, plantingId, "Thu hoạch rau", fakeNow + 86_400_000L)

        val backupJson = opsRepository.exportFullBackupJson()
        val parsed = JSONObject(backupJson)
        assertEquals(3, parsed.getInt("version"))
        assertEquals(1, parsed.getJSONArray("activities").length())
        assertEquals(1, parsed.getJSONArray("expenses").length())
        assertEquals(1, parsed.getJSONArray("reminders").length())

        // Mutate backup payload with legacy statuses to verify ERD normalization on restore
        val legacyPayload = JSONObject().apply {
            put("activities", JSONArray().put(
                JSONObject()
                    .put("id", "act_restored_1")
                    .put("plantingId", plantingId)
                    .put("type", "WATER")
                    .put("title", "Tưới phục hồi")
                    .put("performedAt", fakeNow)
                    .put("note", "Từ bản sao lưu")
            ))
            put("expenses", JSONArray().put(
                JSONObject()
                    .put("id", "exp_restored_1")
                    .put("farmId", farmId)
                    .put("plantingId", plantingId)
                    .put("category", "Vật tư")
                    .put("description", "Chi phí phục hồi")
                    .put("amountVnd", 80_000L)
                    .put("paidAt", fakeNow)
                    .put("status", "PAID")
            ))
            put("reminders", JSONArray().put(
                JSONObject()
                    .put("id", "rem_restored_1")
                    .put("farmId", farmId)
                    .put("plantingId", plantingId)
                    .put("title", "Nhắc việc phục hồi")
                    .put("dueAt", fakeNow + 10_000L)
                    .put("completedAt", fakeNow + 5_000L)
                    .put("status", "COMPLETED")
            ))
        }.toString()

        assertTrue(opsRepository.restoreFromBackupJson(legacyPayload) is Outcome.Ok)
        assertTrue(opsRepository.observeActivities(farmId).first().any { it.id == "act_restored_1" })
        val restoredExpense = opsRepository.observeExpenses(farmId).first().first { it.id == "exp_restored_1" }
        assertEquals(FarmRecordStatus.POSTED, restoredExpense.status)
        val restoredReminder = opsRepository.observeReminders(farmId).first().first { it.id == "rem_restored_1" }
        assertEquals(FarmRecordStatus.DONE, restoredReminder.status)

        // Malformed JSON must fail cleanly
        assertTrue(opsRepository.restoreFromBackupJson("{not-valid-json").isRejected())
    }

    private fun Outcome<*>.isRejected(): Boolean = this is Outcome.Rejected
}
