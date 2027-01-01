package com.example.agriculture_management.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.domain.model.CreatePlanting
import com.example.agriculture_management.domain.model.SplitPlotPart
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

    private suspend fun createOtherFarm(db: FarmDatabase) {
        db.userDao().insert(com.example.agriculture_management.data.local.entity.UserEntity(
            "otherUser", "other@example.org", "Other", passwordHash = "test-only",
            createdAt = fakeNow, updatedAt = fakeNow))
        db.farmDao().insert(com.example.agriculture_management.data.local.entity.FarmEntity(
            "other", "otherUser", "OtherFarm", createdAt = fakeNow, updatedAt = fakeNow))
        PlantingRepository(db, fakeClock).ensureDefaultCrops("other")
        db.harvestAndInventoryDao().saveSupply(com.example.agriculture_management.data.local.entity.SupplyMove(
            "otherMove", "other", "OtherSupply", "kg", 1200, fakeNow))
    }

    @Test fun scopedBackupExcludesCredentialsAndOtherFarm() = runTest {
        createOtherFarm(database)
        opsRepository.recordCareActivity(plantingId, "WATER", "Tưới", "Buổi sáng")
        val json = opsRepository.exportFarmBackup(farmId)
        val root = JSONObject(json)
        assertEquals(0, root.getJSONArray("users").length())
        assertEquals(1, root.getJSONArray("farms").length())
        assertEquals(4, root.getJSONArray("crops").length())
        assertEquals(1, root.getJSONArray("activities").length())
        assertEquals(0, root.getJSONArray("supply_moves").length())
        assertTrue("passwordHash" !in json && "other@example.org" !in json && "OtherFarm" !in json)
        assertTrue(opsRepository.restoreFarmBackup(json, "other").isRejected())
        assertTrue(opsRepository.restoreFarmBackup(opsRepository.exportFullBackupJson(), farmId).isRejected())
        assertEquals("test-only", database.userDao().findById("otherUser")?.passwordHash)
    }

    @Test fun scopedRestoreRejectsForeignKeysAndIncompleteFiles() = runTest {
        createOtherFarm(database)
        val root = JSONObject(opsRepository.exportFarmBackup(farmId))
        root.remove("checksum")
        assertTrue(opsRepository.restoreFarmBackup(root.toString(), farmId).isRejected())
        root.getJSONArray("supply_moves").put(JSONObject()
            .put("id", "otherMove").put("farmId", farmId).put("name", "OtherSupply")
            .put("unit", "kg").put("milli", 300).put("occurredAt", fakeNow))
        root.put("checksum", FarmBackupManager.computeTablesChecksum(root))
        assertTrue(opsRepository.restoreFarmBackup(root.toString(), farmId).isRejected())
        assertEquals(1200L, database.harvestAndInventoryDao().balance("other", "OtherSupply", "kg"))
        root.put("supply_moves", JSONArray())
        root.getJSONArray("plantings").getJSONObject(0).put("cropId", "other-crop-0")
        root.put("checksum", FarmBackupManager.computeTablesChecksum(root))
        assertTrue(opsRepository.restoreFarmBackup(root.toString(), farmId).isRejected())
        assertEquals(cropId, database.plantingDao().findById(plantingId)?.cropId)
    }

    @Test fun scopedRestoreTransfersToFreshDeviceAndIsIdempotent() = runTest {
        opsRepository.recordHarvest(farmId, plantingId, cropId, 10)
        opsRepository.recordSaleFifo(farmId, cropName, 2, 20000L)
        val json = opsRepository.exportFarmBackup(farmId)
        assertEquals(Outcome.Ok(Unit), opsRepository.restoreFarmBackup(json, farmId))
        val fresh = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(),
            FarmDatabase::class.java).allowMainThreadQueries().build()
        try {
            createOtherFarm(fresh)
            val repo = FarmOperationsRepository(fresh, fakeClock)
            repeat(2) { assertEquals(Outcome.Ok(Unit), repo.restoreFarmBackup(json, "other")) }
            assertEquals(4, fresh.backupDao().crops("other").size)
            assertEquals(8000L, fresh.harvestAndInventoryDao().getCropAvailableGrams("other", "other-crop-0"))
            assertEquals(1, fresh.userDao().listAll().size)
            assertEquals("otherUser", fresh.farmDao().findById("other")?.ownerId)
        } finally {
            fresh.close()
        }
    }

    @Test
    fun expiryAndSupplyBalancesAreScoped() = runTest {
        val dao = database.harvestAndInventoryDao()
        val day = java.time.LocalDate.of(2026, 5, 10)
        val at = day.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertTrue(opsRepository.recordHarvest(farmId, plantingId, cropId, 2,
            harvestedAt = at, expiresOn = "2026-05-09").isRejected())
        for (expiry in listOf("2026-05-15", "2026-05-11", "2026-05-10")) {
            opsRepository.recordHarvest(farmId, plantingId, cropId, 2,
                harvestedAt = at, expiresOn = expiry)
        }
        val lots = dao.findAvailableLotsFifo(farmId, cropName, "2026-05-11")
        assertEquals(2, lots.size)
        assertEquals("2026-05-11", dao.listAllStockLots().first { it.id == lots.first().lotId }.expiresOn)
        assertEquals(0, dao.origin(farmId, lots.first().lotId)?.careCount)
        assertEquals(2, dao.nearExpiry(farmId, "2026-05-13"))
        val afterExpiry = java.time.LocalDate.of(2026, 5, 16).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertTrue(opsRepository.recordSaleFifo(farmId, cropName, 1, 5000L, soldAt = afterExpiry).isRejected())
        assertEquals(6000L, dao.getCropAvailableGrams(farmId, cropId))
        val move = com.example.agriculture_management.data.local.entity.SupplyMove(
            "in", farmId, "NPK", "kg", 3000L, at)
        dao.saveSupply(move)
        dao.saveSupply(move.copy(id = "out", milli = -500L))
        assertEquals(2500L, dao.balance(farmId, "NPK", "kg"))
        assertEquals(0L, dao.balance("other", "NPK", "kg"))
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
        assertEquals(1, database.reminderDao().findDueReminders(farmId, fakeNow + 10_000L).size)

        fakeNow += 2_000L
        opsRepository.toggleReminderCompleted(dueSoon.id, completed = true)
        assertTrue(database.reminderDao().findDueReminders(farmId, fakeNow + 10_000L).isEmpty())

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
        assertEquals(FarmBackupManager.SUPPORTED_SCHEMA_VERSION, parsed.getInt("version"))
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

        // Malformed JSON must fail cleanly with a user-facing message (no raw parser exception)
        val malformed = opsRepository.restoreFromBackupJson("{not-valid-json")
        assertTrue(malformed.isRejected())
        assertEquals(
            "Tệp sao lưu không hợp lệ: tệp không đúng định dạng JSON.",
            (malformed as Outcome.Rejected).reasons.single()
        )
    }

    @Test
    fun backupExport_includesChecksumAndRestoresFieldSurveysIntoFreshDatabase() = runTest {
        opsRepository.recordCareActivity(plantingId, "WATER", "Tưới nhỏ giọt", "Buổi sáng", irrigationMinutes = 35)
        opsRepository.recordHarvest(farmId, plantingId, cropId, 30, "Lứa 1")
        opsRepository.recordSaleFifo(farmId, cropName, 12, 240_000L, "Chị Mai")
        opsRepository.recordExpense(farmId, plantingId, "Vật tư", "Phân bón", 90_000L)
        opsRepository.createReminder(farmId, plantingId, "Kiểm tra sâu", fakeNow + 43_200_000L)
        val surveys = FieldSurveyRepository(database, fakeClock)
        val scores = listOf(90, null, 80, null, null, null, null, null, null)
        assertTrue(surveys.record(farmId, plotId, List(9) { 102 }, "", null) is Outcome.Rejected)
        assertTrue(surveys.record("other-farm", plotId, scores, "", null) is Outcome.Rejected)
        val moisture = listOf(26.7, null, 36.0, null, null, null, null, null, null)
        assertTrue(surveys.record(farmId, plotId, scores, "Khảo sát sáng", 100L, moisture) is Outcome.Ok)

        database.harvestAndInventoryDao().saveSupply(
            com.example.agriculture_management.data.local.entity.SupplyMove(
                "in", farmId, "NPK", "kg", 3000L, fakeNow))
        val exportedJson = opsRepository.exportFullBackupJson()
        val parsed = JSONObject(exportedJson)
        assertEquals(FarmBackupManager.SUPPORTED_SCHEMA_VERSION, parsed.getInt("schemaVersion"))
        assertEquals(FarmBackupManager.CHECKSUM_ALGORITHM, parsed.getString("checksumAlgorithm"))
        val checksum = parsed.getString("checksum")
        assertEquals(64, checksum.length)
        assertEquals(checksum, FarmBackupManager.computeTablesChecksum(parsed))

        // Restore into a fresh database to verify that parent plots exist before survey rows.
        val context = ApplicationProvider.getApplicationContext<Context>()
        val freshDb = Room.inMemoryDatabaseBuilder(context, FarmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val freshOps = FarmOperationsRepository(freshDb, fakeClock)
            assertTrue(freshOps.restoreFromBackupJson(exportedJson) is Outcome.Ok)

            assertEquals(3000L, freshDb.harvestAndInventoryDao().balance(farmId, "NPK", "kg"))
            val summary = freshOps.observeReportSummary(farmId).first()
            assertEquals(240_000L, summary.totalRevenueVnd)
            assertEquals(90_000L, summary.totalExpenseVnd)
            assertEquals(30_000L, summary.totalHarvestGrams)
            assertEquals(18, freshOps.observeInventory(farmId).first().first { it.cropId == cropId }.totalKg)
            assertEquals(1, freshOps.observeReminders(farmId).first().size)
            val survey = FieldSurveyRepository(freshDb, fakeClock).observe(farmId).first().single()
            assertEquals(scores, survey.scores())
            assertEquals(85, survey.health())
            assertEquals(100L, survey.estimatedKg)
            assertEquals(moisture, survey.moisture())
            val watering = freshOps.observeActivities(farmId).first().single { it.type == "WATER" }
            assertEquals(35, watering.irrigationMinutes)
            FieldSurveyRepository(freshDb, fakeClock).delete("other-farm", survey.id)
            assertEquals(1, freshDb.fieldSurveyDao().listAll().size)
            FieldSurveyRepository(freshDb, fakeClock).delete(farmId, survey.id)
            assertTrue(freshDb.fieldSurveyDao().listAll().isEmpty())
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun taskMovesRemainDueAndSnoozePreservesStatus() = runTest {
        val result = opsRepository.createReminder(farmId, plantingId, "Tưới nước", fakeNow)
        val task = (result as Outcome.Ok).value
        assertTrue(opsRepository.moveTask("other-farm", task.id, FarmRecordStatus.IN_PROGRESS) is Outcome.Rejected)
        assertTrue(opsRepository.moveTask(farmId, task.id, FarmRecordStatus.IN_PROGRESS) is Outcome.Ok)
        assertEquals(task.id, database.reminderDao().findDueReminders(farmId, fakeNow).single().id)
        assertTrue(opsRepository.postponeTask(farmId, task.id) is Outcome.Ok)
        val moved = database.reminderDao().findById(task.id)
        assertEquals(FarmRecordStatus.IN_PROGRESS, moved?.status)
        assertEquals(fakeNow + 3_600_000L, moved?.dueAt)
        assertTrue(database.reminderDao().findDueReminders(farmId, fakeNow).isEmpty())
        assertTrue(opsRepository.moveTask(farmId, task.id, FarmRecordStatus.DONE) is Outcome.Ok)
        assertTrue(opsRepository.postponeTask(farmId, task.id) is Outcome.Rejected)
    }

    @Test
    fun backupRestore_rejectsTamperedChecksumUnsupportedVersionAndEmptyPayload() = runTest {
        opsRepository.recordExpense(farmId, plantingId, "Vật tư", "Chi gốc", 50_000L)
        val validJson = opsRepository.exportFullBackupJson()

        // Tamper with an expense amount without updating checksum -> must reject
        val tampered = JSONObject(validJson)
        tampered.getJSONArray("expenses").getJSONObject(0).put("amountVnd", 999_999L)
        assertTrue(opsRepository.restoreFromBackupJson(tampered.toString()).isRejected())

        // Unsupported future schemaVersion -> must reject
        val futureSchema = JSONObject(validJson).put("schemaVersion", 99)
        assertTrue(opsRepository.restoreFromBackupJson(futureSchema.toString()).isRejected())

        // Arbitrary JSON without any backup tables -> must reject
        assertTrue(opsRepository.restoreFromBackupJson("""{"hello":"world"}""").isRejected())
    }

    @Test
    fun restoreLegacyV7BackupWithoutSupplyTable_stillPassesChecksumAndRestores() = runTest {
        opsRepository.recordExpense(farmId, plantingId, "Vật tư", "Chi cũ", 50_000L)
        val legacy = JSONObject(opsRepository.exportFullBackupJson())
        legacy.remove("supply_moves")
        legacy.put("version", 7)
        legacy.put("schemaVersion", 7)
        legacy.put("checksum", FarmBackupManager.computeTablesChecksum(legacy))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val freshDb = Room.inMemoryDatabaseBuilder(context, FarmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val freshOps = FarmOperationsRepository(freshDb, fakeClock)
            assertTrue(freshOps.restoreFromBackupJson(legacy.toString()) is Outcome.Ok)
            assertEquals(50_000L, freshOps.observeReportSummary(farmId).first().totalExpenseVnd)
            assertTrue(freshDb.harvestAndInventoryDao().allSupplies().isEmpty())
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun adjustStockAndVoidOperations_keepInventoryAndFinanceConsistent() = runTest {
        // Opening stock via adjustStockToKg
        assertTrue(opsRepository.adjustStockToKg(farmId, cropId, -1, "Âm").isRejected())
        assertTrue(opsRepository.adjustStockToKg(farmId, cropId, 20, "Tồn đầu kỳ").isOk())
        assertEquals(20, opsRepository.observeInventory(farmId).first().first { it.cropId == cropId }.totalKg)

        // Adjust down by 5kg -> ADJUST_OUT
        assertTrue(opsRepository.adjustStockToKg(farmId, cropId, 15, "Hao hụt").isOk())
        assertEquals(15, opsRepository.observeInventory(farmId).first().first { it.cropId == cropId }.totalKg)

        // Sell 10kg then void sale -> stock returns to 15kg, second void rejected
        val sale = (opsRepository.recordSaleFifo(farmId, cropName, 10, 200_000L) as Outcome.Ok).value
        assertEquals(5, opsRepository.observeInventory(farmId).first().first { it.cropId == cropId }.totalKg)
        assertTrue(opsRepository.voidSaleAndRestoreStock(sale.id).isOk())
        assertTrue(opsRepository.voidSaleAndRestoreStock(sale.id).isRejected())
        assertEquals(15, opsRepository.observeInventory(farmId).first().first { it.cropId == cropId }.totalKg)

        // Void expense excludes it from totalExpenseVnd
        val exp = (opsRepository.recordExpense(farmId, plantingId, "Vật tư", "Mua nhầm", 75_000L) as Outcome.Ok).value
        assertEquals(75_000L, opsRepository.observeReportSummary(farmId).first().totalExpenseVnd)
        assertTrue(opsRepository.voidExpense(exp.id).isOk())
        assertTrue(opsRepository.voidExpense(exp.id).isRejected())
        assertEquals(0L, opsRepository.observeReportSummary(farmId).first().totalExpenseVnd)
    }

    @Test
    fun recordHarvestAndCare_persistsCustomDatesAndPhotoUrisThroughBackupV5() = runTest {
        val customPastEpoch = 1_758_000_000_000L
        val carePhoto = "file:///data/user/0/test/files/activity_images/care_1.jpg"
        val harvestPhoto = "file:///data/user/0/test/files/activity_images/harvest_1.jpg"

        val care = (opsRepository.recordCareActivity(
            plantingId = plantingId,
            type = "WATER",
            title = "Tưới rau buổi sáng",
            note = "Đất đủ ẩm",
            performedAt = customPastEpoch,
            photoUri = carePhoto
        ) as Outcome.Ok).value
        assertEquals(customPastEpoch, care.performedAt)
        assertEquals(carePhoto, care.photoUri)

        val harvest = (opsRepository.recordHarvest(
            farmId = farmId,
            plantingId = plantingId,
            cropId = cropId,
            quantityKg = 15,
            note = "Rau cải phát triển tốt",
            harvestedAt = customPastEpoch + 3_600_000L,
            photoUri = harvestPhoto
        ) as Outcome.Ok).value
        assertEquals(customPastEpoch + 3_600_000L, harvest.harvestedAt)
        assertEquals(harvestPhoto, harvest.photoUri)

        val sale = (opsRepository.recordSaleFifo(
            farmId = farmId,
            cropName = cropName,
            quantityKg = 5,
            totalAmountVnd = 100_000L,
            customerName = "Chị Lan",
            soldAt = customPastEpoch + 7_200_000L
        ) as Outcome.Ok).value
        assertEquals(customPastEpoch + 7_200_000L, sale.soldAt)

        val exp = (opsRepository.recordExpense(
            farmId = farmId,
            plantingId = plantingId,
            category = "Phân bón",
            description = "Mua phân hữu cơ",
            amountVnd = 50_000L,
            paidAt = customPastEpoch + 10_800_000L
        ) as Outcome.Ok).value
        assertEquals(customPastEpoch + 10_800_000L, exp.paidAt)

        val observedCare = opsRepository.observeActivities(farmId).first().first { it.id == care.id }
        assertEquals(carePhoto, observedCare.photoUri)
        val observedHarvest = opsRepository.observeHarvests(farmId).first().first { it.id == harvest.id }
        assertEquals(harvestPhoto, observedHarvest.photoUri)

        val backupJson = opsRepository.exportFullBackupJson()
        val freshDb = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FarmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val freshOps = FarmOperationsRepository(freshDb, fakeClock)
            assertTrue(freshOps.restoreFromBackupJson(backupJson).isOk())
            assertEquals(carePhoto, freshOps.observeActivities(farmId).first().first { it.id == care.id }.photoUri)
            assertEquals(harvestPhoto, freshOps.observeHarvests(farmId).first().first { it.id == harvest.id }.photoUri)
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun recordHarvest_autoActivatesPlannedPlantingAndAllowsConsecutiveHarvestsWithoutLotCollision() = runTest {
        val plannedId = plantingRepository.create(
            farmId,
            CreatePlanting(plotId, cropId, 5_000L, "2026-10-05", "2026-11-20", status = "PLANNED")
        ).getOrThrow()
        assertEquals("PLANNED", database.plantingDao().findById(plannedId)?.status)

        val firstHarvest = opsRepository.recordHarvest(farmId, plannedId, cropId, 5, "Thu hoạch vụ dự kiến")
        assertTrue(firstHarvest.isOk())
        assertEquals("ACTIVE", database.plantingDao().findById(plannedId)?.status)

        repeat(6) { idx ->
            val outcome = opsRepository.recordHarvest(farmId, plannedId, cropId, 2, "Lứa $idx")
            assertTrue(outcome.isOk())
        }
        val allLots = database.harvestAndInventoryDao().listAllStockLots()
        assertEquals(7, allLots.size)
        assertEquals(7, allLots.map { it.lotCode }.toSet().size)
        assertEquals(17_000L, database.harvestAndInventoryDao().getCropAvailableGrams(farmId, cropId))

        // Completed planting cannot be harvested
        plantingRepository.completePlanting(farmId, plannedId).getOrThrow()
        assertTrue(opsRepository.recordHarvest(farmId, plannedId, cropId, 3).isRejected())
    }

    @Test
    fun fieldSurvey_supportsPerCropHealthAndFinerGridsWithBackupV9() = runTest {
        val surveys = FieldSurveyRepository(database, fakeClock)
        val rectScores = List(15) { if (it % 2 == 0) 80 else 90 }
        val grid6Moisture = List(36) { 30.5 }

        // Reject invalid rows/cols, wrong length, or foreign cropId
        assertTrue(surveys.record(farmId, plotId, List(1) { 80 }, "", null, gridRows = 1, gridCols = 1) is Outcome.Rejected)
        assertTrue(surveys.record(farmId, plotId, List(49) { 80 }, "", null, gridRows = 7, gridCols = 7) is Outcome.Rejected)
        assertTrue(surveys.record(farmId, plotId, List(9) { 80 }, "", null, gridRows = 3, gridCols = 5) is Outcome.Rejected)
        assertTrue(
            surveys.record(farmId, plotId, rectScores, "", null, cropId = "non-existent-crop", gridRows = 3, gridCols = 5) is Outcome.Rejected
        )

        assertTrue(
            surveys.record(
                farmId, plotId, rectScores, "Khảo sát 3x5 theo cây", 120L,
                cropId = cropId, gridRows = 3, gridCols = 5
            ) is Outcome.Ok
        )
        assertTrue(
            surveys.record(
                farmId, plotId, List(36) { null }, "Độ ẩm 6x6", null,
                moisture = grid6Moisture, gridRows = 6, gridCols = 6
            ) is Outcome.Ok
        )

        val backupJson = opsRepository.exportFullBackupJson()
        val parsed = JSONObject(backupJson)
        assertEquals(12, parsed.getInt("schemaVersion"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val freshDb = Room.inMemoryDatabaseBuilder(context, FarmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val freshOps = FarmOperationsRepository(freshDb, fakeClock)
            assertTrue(freshOps.restoreFromBackupJson(backupJson).isOk())
            val restored = FieldSurveyRepository(freshDb, fakeClock).observe(farmId).first()
            assertEquals(2, restored.size)
            val sRect = restored.first { it.normalizedRows() == 3 && it.normalizedCols() == 5 }
            assertEquals(cropId, sRect.cropId)
            assertEquals(rectScores, sRect.scores())
            assertEquals(85, sRect.health())
            val s6 = restored.first { it.normalizedRows() == 6 && it.normalizedCols() == 6 }
            assertNull(s6.cropId)
            assertEquals(36, s6.moisture().size)
            assertEquals(30.5, s6.moisture().first()!!, 0.001)
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun migration9To10_upgradesLegacyGridSizeColumnWithoutDataLoss() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_9_10_test_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        try {
            // Create a v9 database matching the exact schema with old `gridSize` column
            val seedDb = Room.databaseBuilder(context, FarmDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
            seedDb.openHelper.writableDatabase.use { sql ->
                sql.execSQL("INSERT OR REPLACE INTO app_users VALUES ('u1','a@b.com','An','','','ACTIVE',1,1)")
                sql.execSQL("INSERT OR REPLACE INTO farms VALUES ('f1','u1','Farm','','Asia/Bangkok',1,1)")
                sql.execSQL("INSERT OR REPLACE INTO plots (id, farmId, name, areaM2, location, note, photoUri, archived, createdAt, updatedAt) VALUES ('p1','f1','Plot 1',100,'','',NULL,0,1,1)")
                sql.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS field_surveys_v9 (
                      id TEXT NOT NULL PRIMARY KEY,
                      plotId TEXT NOT NULL,
                      zones TEXT NOT NULL,
                      note TEXT NOT NULL,
                      estimatedKg INTEGER,
                      observedAt INTEGER NOT NULL,
                      moistureZones TEXT,
                      cropId TEXT,
                      gridSize INTEGER NOT NULL DEFAULT 3,
                      FOREIGN KEY(plotId) REFERENCES plots(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                sql.execSQL("DROP TABLE field_surveys")
                sql.execSQL("ALTER TABLE field_surveys_v9 RENAME TO field_surveys")
                sql.execSQL("CREATE INDEX IF NOT EXISTS index_field_surveys_plotId_observedAt ON field_surveys (plotId, observedAt)")
                sql.execSQL(
                    "INSERT INTO field_surveys (id, plotId, zones, note, estimatedKg, observedAt, moistureZones, cropId, gridSize) " +
                        "VALUES ('s1','p1','80,85,90,75,80,85,90,75,80,85,90,75,80,85,90,75','Old v9',50,1000,NULL,'c1',4)"
                )
                sql.version = 9
            }
            seedDb.close()

            val migratedDb = Room.databaseBuilder(context, FarmDatabase::class.java, dbName)
                .addMigrations(FarmDatabase.MIGRATION_9_10, FarmDatabase.MIGRATION_10_11, FarmDatabase.MIGRATION_11_12)
                .allowMainThreadQueries()
                .build()
            try {
                val rows = migratedDb.fieldSurveyDao().observe("f1").first()
                assertEquals(1, rows.size)
                val migrated = rows.single()
                assertEquals("s1", migrated.id)
                assertEquals("c1", migrated.cropId)
                assertEquals(4, migrated.gridRows)
                assertEquals(4, migrated.gridCols)
                assertEquals(16, migrated.scores().size)
            } finally {
                migratedDb.close()
            }
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun sprayIsolationBlocksEarlyHarvestUntilSafeDay() = runTest {
        val zone = java.time.ZoneId.systemDefault()
        fun at(day: java.time.LocalDate, hour: Int) =
            day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        val sprayDay = java.time.LocalDate.of(2026, 10, 10)
        assertTrue(opsRepository.recordCareActivity(plantingId, "SPRAY", "Phun thuốc trừ sâu", "Rầy nâu", performedAt = at(sprayDay, 8), isolationDays = 7).isOk())
        assertEquals(7, opsRepository.observeActivities(farmId).first().first { it.type == "SPRAY" }.isolationDays)

        assertTrue(opsRepository.recordCareActivity(plantingId, "SPRAY", "Phun", "", isolationDays = 0).isRejected())
        assertTrue(opsRepository.recordCareActivity(plantingId, "SPRAY", "Phun", "", isolationDays = 91).isRejected())
        assertTrue(opsRepository.recordCareActivity(plantingId, "WATER", "Tưới", "", isolationDays = 5).isRejected())

        val blocked = opsRepository.recordHarvest(farmId, plantingId, cropId, 5, "Thu sớm", harvestedAt = at(sprayDay.plusDays(6), 17))
        assertTrue(blocked is Outcome.Rejected)
        val message = (blocked as Outcome.Rejected).reasons.first()
        assertTrue(message.contains("cách ly") && message.contains("còn 1 ngày"))
        assertTrue(opsRepository.observeHarvests(farmId).first().isEmpty())

        assertTrue(opsRepository.recordHarvest(farmId, plantingId, cropId, 5, "Đúng hạn", harvestedAt = at(sprayDay.plusDays(7), 6)).isOk())
        assertEquals(1, opsRepository.observeHarvests(farmId).first().size)

        // Backups keep the isolation days and legacy payloads without the key still verify.
        fun sprayEntry(root: JSONObject): JSONObject {
            val activities = root.getJSONArray("activities")
            return (0 until activities.length()).map { activities.getJSONObject(it) }.first { it.getString("type") == "SPRAY" }
        }
        val backupJson = opsRepository.exportFullBackupJson()
        assertEquals(7, sprayEntry(JSONObject(backupJson)).getInt("isolationDays"))
        val legacy = JSONObject(opsRepository.exportFarmBackup(farmId))
        legacy.remove("plot_crop_zones")
        sprayEntry(legacy).remove("isolationDays")
        legacy.put("schemaVersion", 10)
        legacy.put("checksum", FarmBackupManager.computeTablesChecksum(legacy))
        val legacyDb = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), FarmDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            LandPlotRepository(legacyDb, fakeClock).ensureDefaultFarm()
            val freshOps = FarmOperationsRepository(legacyDb, fakeClock)
            assertTrue(freshOps.restoreFarmBackup(legacy.toString(), farmId).isOk())
            assertNull(freshOps.observeActivities(farmId).first().first { it.type == "SPRAY" }.isolationDays)
        } finally {
            legacyDb.close()
        }
        val freshDb = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), FarmDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val freshOps = FarmOperationsRepository(freshDb, fakeClock)
            assertTrue(freshOps.restoreFromBackupJson(backupJson).isOk())
            assertEquals(7, freshOps.observeActivities(farmId).first().first { it.type == "SPRAY" }.isolationDays)
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun cropZonesValidateScopeAndRoundTripThroughBackup() = runTest {
        val otherCrop = plantingRepository.observeCrops(farmId).first().first { it.id != cropId }
        val zones = PlotCropZoneRepository(database, fakeClock)
        val cells = List(9) { index -> when {
            index in 0..2 -> cropId
            index in 3..5 -> otherCrop.id
            else -> null
        } }
        assertTrue(zones.save(farmId, plotId, 3, 3, cells) is Outcome.Ok)
        assertEquals(cells, zones.observe(farmId).first().single().cropIds())

        assertTrue(zones.save(farmId, plotId, 7, 3, List(21) { null }) is Outcome.Rejected)
        assertTrue(zones.save(farmId, plotId, 3, 3, List(8) { null }) is Outcome.Rejected)
        assertTrue(zones.save(farmId, plotId, 3, 3, List(9) { "missing-crop" }) is Outcome.Rejected)
        assertTrue(zones.save(farmId, "missing-plot", 3, 3, List(9) { null }) is Outcome.Rejected)
        assertEquals(cells, zones.observe(farmId).first().single().cropIds())

        val scopedJson = opsRepository.exportFarmBackup(farmId)
        val fullJson = opsRepository.exportFullBackupJson()
        val freshDb = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), FarmDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            assertTrue(FarmOperationsRepository(freshDb, fakeClock).restoreFromBackupJson(fullJson).isOk())
            assertEquals(cells, PlotCropZoneRepository(freshDb, fakeClock).observe(farmId).first().single().cropIds())
        } finally {
            freshDb.close()
        }
        val otherDb = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), FarmDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            createOtherFarm(otherDb)
            assertTrue(FarmOperationsRepository(otherDb, fakeClock).restoreFarmBackup(scopedJson, "other").isOk())
            val otherZone = PlotCropZoneRepository(otherDb, fakeClock).observe("other").first().single()
            val names = otherZone.cropIds().map { id -> id?.let { otherDb.cropDao().findAnyById(it)?.name } }
            assertEquals(listOf(cropName, cropName, cropName, otherCrop.name, otherCrop.name, otherCrop.name, null, null, null), names)
        } finally {
            otherDb.close()
        }

        assertTrue(zones.save(farmId, plotId, 3, 3, List(9) { null }) is Outcome.Ok)
        assertTrue(zones.observe(farmId).first().isEmpty())
    }

    @Test
    fun migration10To11AddsIsolationColumnAndCropZonesTable() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_10_11_test_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        try {
            val seedDb = Room.databaseBuilder(context, FarmDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
            seedDb.openHelper.writableDatabase.use { sql ->
                sql.execSQL("INSERT OR REPLACE INTO app_users VALUES ('u1','a@b.com','An','','','ACTIVE',1,1)")
                sql.execSQL("INSERT OR REPLACE INTO farms VALUES ('f1','u1','Farm','','Asia/Bangkok',1,1)")
                sql.execSQL("INSERT OR REPLACE INTO plots (id, farmId, name, areaM2, location, note, photoUri, archived, createdAt, updatedAt) VALUES ('p1','f1','Plot 1',100,'','',NULL,0,1,1)")
                sql.execSQL("INSERT OR REPLACE INTO crops VALUES ('c1','f1','Rau cải',NULL,NULL,'',NULL,0,1,1)")
                sql.execSQL("INSERT OR REPLACE INTO plantings VALUES ('v1','p1','c1','Vụ 1',10000,'2026-10-01','2026-11-15',NULL,'ACTIVE',1,1)")
                sql.execSQL("DROP TABLE plot_crop_zones")
                sql.execSQL(
                    "CREATE TABLE activities_v10 (id TEXT NOT NULL, plantingId TEXT NOT NULL, type TEXT NOT NULL, title TEXT NOT NULL, " +
                        "performedAt INTEGER NOT NULL, note TEXT NOT NULL, photoUri TEXT, createdAt INTEGER NOT NULL, irrigationMinutes INTEGER, " +
                        "PRIMARY KEY(id), FOREIGN KEY(plantingId) REFERENCES plantings(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                sql.execSQL("DROP TABLE activities")
                sql.execSQL("ALTER TABLE activities_v10 RENAME TO activities")
                sql.execSQL("CREATE INDEX IF NOT EXISTS index_activities_plantingId ON activities (plantingId)")
                sql.execSQL("CREATE INDEX IF NOT EXISTS index_activities_performedAt ON activities (performedAt)")
                sql.execSQL("INSERT INTO activities (id, plantingId, type, title, performedAt, note, createdAt) VALUES ('a1','v1','SPRAY','Phun',1000,'',1)")
                sql.version = 10
            }
            seedDb.close()

            val migratedDb = Room.databaseBuilder(context, FarmDatabase::class.java, dbName)
                .addMigrations(FarmDatabase.MIGRATION_10_11, FarmDatabase.MIGRATION_11_12)
                .allowMainThreadQueries()
                .build()
            try {
                assertNull(migratedDb.activityDao().observeActivities("f1").first().single { it.id == "a1" }.isolationDays)
                migratedDb.plotCropZoneDao().upsert(
                    com.example.agriculture_management.data.local.entity.PlotCropZoneEntity(
                        "p1", 2, 2, com.example.agriculture_management.data.local.entity.PlotCropZoneEntity.encode(2, 2, listOf("c1", null, null, null)), 1L
                    )
                )
                assertEquals(listOf("c1", null, null, null), migratedDb.plotCropZoneDao().find("p1")?.cropIds())
            } finally {
                migratedDb.close()
            }
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migration11To12AddsPlotCoordinatesWithoutDataLoss() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_11_12_test_${System.nanoTime()}.db"
        context.getDatabasePath(dbName).parentFile?.mkdirs()
        try {
            val seedDb = Room.databaseBuilder(context, FarmDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
            seedDb.openHelper.writableDatabase.use { sql ->
                sql.execSQL("INSERT OR REPLACE INTO app_users VALUES ('u1','a@b.com','An','','','ACTIVE',1,1)")
                sql.execSQL("INSERT OR REPLACE INTO farms VALUES ('f1','u1','Farm','','Asia/Bangkok',1,1)")
                sql.execSQL(
                    "CREATE TABLE plots_v11 (id TEXT NOT NULL, farmId TEXT NOT NULL, name TEXT NOT NULL, areaM2 INTEGER NOT NULL, " +
                        "location TEXT NOT NULL, note TEXT NOT NULL, photoUri TEXT, archived INTEGER NOT NULL, createdAt INTEGER NOT NULL, " +
                        "updatedAt INTEGER NOT NULL, PRIMARY KEY(id), FOREIGN KEY(farmId) REFERENCES farms(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                sql.execSQL("DROP TABLE plots")
                sql.execSQL("ALTER TABLE plots_v11 RENAME TO plots")
                sql.execSQL("CREATE INDEX IF NOT EXISTS index_plots_farmId ON plots (farmId)")
                sql.execSQL("CREATE INDEX IF NOT EXISTS index_plots_name ON plots (name)")
                sql.execSQL(
                    "INSERT INTO plots (id, farmId, name, areaM2, location, note, photoUri, archived, createdAt, updatedAt) " +
                        "VALUES ('p1','f1','Plot v11',250,'Đà Lạt','Ghi chú',NULL,0,1,1)"
                )
                sql.version = 11
            }
            seedDb.close()

            val migratedDb = Room.databaseBuilder(context, FarmDatabase::class.java, dbName)
                .addMigrations(FarmDatabase.MIGRATION_11_12)
                .allowMainThreadQueries()
                .build()
            try {
                val old = migratedDb.plotDao().findById("p1")
                assertNotNull(old)
                assertEquals("Plot v11", old!!.name)
                assertEquals(250L, old.areaM2)
                assertEquals("Đà Lạt", old.location)
                assertEquals("Ghi chú", old.note)
                assertNull(old.latitude)
                assertNull(old.longitude)
                migratedDb.plotDao().update(old.copy(latitude = 11.9404, longitude = 108.4583))
                val saved = migratedDb.plotDao().findById("p1")!!
                assertEquals(11.9404, saved.latitude!!, 1e-9)
                assertEquals(108.4583, saved.longitude!!, 1e-9)
            } finally {
                migratedDb.close()
            }
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun plotCoordinatesRoundTripThroughBackupAndLegacyFilesStillRestore() = runTest {
        val gpsPlot = plotRepository.createPlot(
            farmId, "Thửa GPS", 300L, "Đà Lạt", "", null, latitude = 11.9404, longitude = 108.4583
        ).getOrThrow()
        assertEquals(11.9404, gpsPlot.latitude!!, 1e-9)
        assertEquals(108.4583, gpsPlot.longitude!!, 1e-9)

        assertTrue(plotRepository.createPlot(farmId, "Sai tọa độ", 100L, "", "", null, latitude = 10.0, longitude = 200.0).isFailure)
        assertTrue(plotRepository.createPlot(farmId, "Thiếu kinh độ", 100L, "", "", null, latitude = 10.0).isFailure)
        assertTrue(plotRepository.updatePlot(gpsPlot.copy(latitude = Double.NaN)).isFailure)
        assertTrue(plotRepository.updatePlot(gpsPlot.copy(longitude = null)).isFailure)
        assertEquals(11.9404, plotRepository.observePlots(farmId).first().first { it.id == gpsPlot.id }.latitude!!, 1e-9)

        fun plotEntry(root: JSONObject): JSONObject {
            val arr = root.getJSONArray("plots")
            return (0 until arr.length()).map { arr.getJSONObject(it) }.first { it.getString("id") == gpsPlot.id }
        }
        val scopedJson = opsRepository.exportFarmBackup(farmId)
        val fullJson = opsRepository.exportFullBackupJson()
        assertEquals(11.9404, plotEntry(JSONObject(scopedJson)).getDouble("latitude"), 1e-9)
        assertEquals(108.4583, plotEntry(JSONObject(scopedJson)).getDouble("longitude"), 1e-9)
        assertEquals(11.9404, plotEntry(JSONObject(fullJson)).getDouble("latitude"), 1e-9)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val freshDb = Room.inMemoryDatabaseBuilder(context, FarmDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            assertTrue(FarmOperationsRepository(freshDb, fakeClock).restoreFromBackupJson(fullJson).isOk())
            val restored = LandPlotRepository(freshDb, fakeClock).observePlots(farmId).first().first { it.id == gpsPlot.id }
            assertEquals(11.9404, restored.latitude!!, 1e-9)
            assertEquals(108.4583, restored.longitude!!, 1e-9)
            val legacyPlot = LandPlotRepository(freshDb, fakeClock).observePlots(farmId).first().first { it.id == plotId }
            assertNull(legacyPlot.latitude)
            assertNull(legacyPlot.longitude)
        } finally {
            freshDb.close()
        }

        val legacy = JSONObject(scopedJson)
        plotEntry(legacy).remove("latitude")
        plotEntry(legacy).remove("longitude")
        legacy.put("schemaVersion", 11)
        legacy.put("version", 11)
        legacy.put("checksum", FarmBackupManager.computeTablesChecksum(legacy))
        val legacyDb = Room.inMemoryDatabaseBuilder(context, FarmDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            LandPlotRepository(legacyDb, fakeClock).ensureDefaultFarm()
            assertTrue(FarmOperationsRepository(legacyDb, fakeClock).restoreFarmBackup(legacy.toString(), farmId).isOk())
            val restored = LandPlotRepository(legacyDb, fakeClock).observePlots(farmId).first().first { it.id == gpsPlot.id }
            assertNull(restored.latitude)
            assertNull(restored.longitude)
        } finally {
            legacyDb.close()
        }
    }

    @Test
    fun smallPlotsTinyZonesAndFineGridsAreRejected() = runTest {
        assertTrue(plotRepository.createPlot(farmId, "Thửa 1m2", 1L, "", "", null).isFailure)
        assertTrue(plotRepository.createPlot(farmId, "Thửa 2m2", 2L, "", "", null).isFailure)
        assertTrue(plotRepository.createPlot(farmId, "Thửa 3m2", 3L, "", "", null).isFailure)
        val minPlot = plotRepository.createPlot(farmId, "Thửa 4m2", 4L, "", "", null).getOrThrow()
        assertEquals(4L, minPlot.areaM2)
        assertTrue(plotRepository.updatePlot(minPlot.copy(areaM2 = 2L)).isFailure)

        val twelve = plotRepository.createPlot(farmId, "Thửa 12m2", 12L, "", "", null, 11.94, 108.45).getOrThrow()
        val six = plotRepository.createPlot(farmId, "Thửa 6m2", 6L, "", "", null).getOrThrow()
        assertTrue(plotRepository.splitPlot(farmId, twelve.id, listOf(SplitPlotPart("A", 3L), SplitPlotPart("B", 9L))).isFailure)
        assertTrue(plotRepository.splitPlot(farmId, twelve.id, listOf(SplitPlotPart("A", 2L), SplitPlotPart("B", 2L), SplitPlotPart("C", 2L), SplitPlotPart("D", 6L))).isFailure)
        assertTrue(plotRepository.splitPlot(farmId, six.id, listOf(SplitPlotPart("A", 4L), SplitPlotPart("B", 2L))).isFailure)

        val zones = PlotCropZoneRepository(database, fakeClock)
        val surveys = FieldSurveyRepository(database, fakeClock)
        assertTrue(zones.save(farmId, twelve.id, 2, 2, List(4) { null }) is Outcome.Rejected)
        assertTrue(surveys.record(farmId, twelve.id, List(4) { 80 }, "", null, gridRows = 2, gridCols = 2) is Outcome.Rejected)
        assertTrue(zones.save(farmId, minPlot.id, 2, 2, List(4) { null }) is Outcome.Rejected)

        val sixteen = plotRepository.createPlot(farmId, "Thửa 16m2", 16L, "", "", null).getOrThrow()
        assertTrue(zones.save(farmId, sixteen.id, 2, 2, List(4) { cropId }) is Outcome.Ok)
        assertTrue(surveys.record(farmId, sixteen.id, List(4) { 80 }, "", null, gridRows = 2, gridCols = 2) is Outcome.Ok)
        assertTrue(zones.save(farmId, sixteen.id, 2, 3, List(6) { cropId }) is Outcome.Rejected)
        assertTrue(zones.save(farmId, sixteen.id, 3, 3, List(9) { cropId }) is Outcome.Rejected)
        assertTrue(surveys.record(farmId, sixteen.id, List(6) { 80 }, "", null, gridRows = 2, gridCols = 3) is Outcome.Rejected)
        assertTrue(surveys.record(farmId, sixteen.id, List(9) { 80 }, "", null, gridRows = 3, gridCols = 3) is Outcome.Rejected)

        val hundred = plotRepository.createPlot(farmId, "Thửa 100m2", 100L, "", "", null).getOrThrow()
        assertTrue(surveys.record(farmId, hundred.id, List(36) { 80 }, "", null, gridRows = 6, gridCols = 6) is Outcome.Rejected)
        assertTrue(surveys.record(farmId, hundred.id, List(25) { 80 }, "", null, gridRows = 5, gridCols = 5) is Outcome.Ok)
        assertTrue(zones.save(farmId, hundred.id, 6, 6, List(36) { cropId }) is Outcome.Rejected)
        assertTrue(zones.save(farmId, hundred.id, 5, 5, List(25) { cropId }) is Outcome.Ok)

        val parts = plotRepository.splitPlot(farmId, twelve.id, listOf(SplitPlotPart("A", 4L), SplitPlotPart("B", 8L))).getOrThrow()
        assertEquals(2, parts.size)
        val partIds = parts.map { it.id }.toSet()
        val stored = plotRepository.observePlots(farmId).first().filter { it.id in partIds }
        assertEquals(2, stored.size)
        stored.forEach { plot ->
            assertEquals(11.94, plot.latitude!!, 1e-9)
            assertEquals(108.45, plot.longitude!!, 1e-9)
        }
    }

    @Test
    fun saleIgnoresLotsReceivedAfterSaleDay() = runTest {
        val zone = java.time.ZoneId.systemDefault()
        val harvestDay = java.time.LocalDate.of(2027, 1, 8)
        val harvestAt = harvestDay.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        assertTrue(opsRepository.recordHarvest(farmId, plantingId, cropId, 5, "Lô tương lai", harvestedAt = harvestAt).isOk())

        val saleDay = java.time.LocalDate.of(2027, 1, 1)
        val saleAt = saleDay.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val saleDayEnd = saleDay.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        assertTrue(database.harvestAndInventoryDao()
            .findAvailableLotsFifo(farmId, cropName, saleDay.toString(), saleDayEnd).isEmpty())
        assertTrue(opsRepository.recordSaleFifo(farmId, cropName, 1, 5_000L, soldAt = saleAt).isRejected())
        assertEquals(5_000L, database.harvestAndInventoryDao().getCropAvailableGrams(farmId, cropId))

        assertTrue(opsRepository.recordSaleFifo(farmId, cropName, 2, 10_000L, soldAt = harvestAt).isOk())
        assertEquals(3_000L, database.harvestAndInventoryDao().getCropAvailableGrams(farmId, cropId))
    }

    @Test
    fun dueRemindersAreScopedToFarm() = runTest {
        createOtherFarm(database)
        opsRepository.createReminder("other", null, "Việc nông trại khác", fakeNow)
        opsRepository.createReminder(farmId, plantingId, "Việc nhà", fakeNow)

        val due = database.reminderDao().findDueReminders(farmId, fakeNow + 1_000L)
        assertEquals(listOf("Việc nhà"), due.map { it.title })
        val otherDue = database.reminderDao().findDueReminders("other", fakeNow + 1_000L)
        assertEquals(listOf("Việc nông trại khác"), otherDue.map { it.title })
    }

    @Test
    fun updateCareActivityClearsFieldsThatDoNotApplyToNewType() = runTest {
        val water = (opsRepository.recordCareActivity(
            plantingId = plantingId, type = "WATER", title = "Tưới rau", note = "", irrigationMinutes = 30
        ) as Outcome.Ok).value
        assertTrue(opsRepository.updateCareActivity(water.id, "WATER", "Tưới rau lần 2", "").isOk())
        assertEquals(30, database.activityDao().findById(water.id)?.irrigationMinutes ?: -1)

        assertTrue(opsRepository.updateCareActivity(water.id, "SPRAY", "Phun thuốc", "Sâu ăn lá").isOk())
        val sprayed = database.activityDao().findById(water.id)
        assertEquals("SPRAY", sprayed?.type)
        assertNull(sprayed?.irrigationMinutes)
        assertNull(sprayed?.isolationDays)

        val spray = (opsRepository.recordCareActivity(
            plantingId = plantingId, type = "SPRAY", title = "Phun thuốc đợt 1", note = "", isolationDays = 7
        ) as Outcome.Ok).value
        assertTrue(opsRepository.updateCareActivity(spray.id, "WATER", "Tưới lại", "").isOk())
        val watered = database.activityDao().findById(spray.id)
        assertEquals("WATER", watered?.type)
        assertNull(watered?.isolationDays)
    }

    @Test
    fun adjustStockDeductsSoonestExpiringLotFirst() = runTest {
        val zone = java.time.ZoneId.systemDefault()
        val day = java.time.LocalDate.of(2026, 5, 10)
        val at = day.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        assertTrue(opsRepository.recordHarvest(farmId, plantingId, cropId, 4, "Lô hạn xa", harvestedAt = at, expiresOn = "2026-06-30").isOk())
        assertTrue(opsRepository.recordHarvest(farmId, plantingId, cropId, 3, "Lô hạn gần", harvestedAt = at + 1_000L, expiresOn = "2026-05-20").isOk())
        val lotIds = database.harvestAndInventoryDao().listAllStockLots().filter { it.cropId == cropId }
            .associate { it.expiresOn to it.id }

        assertTrue(opsRepository.adjustStockToKg(farmId, cropId, 5, "Hao hụt").isOk())
        val remaining = database.harvestAndInventoryDao().findAvailableLotsByCropId(farmId, cropId)
            .associate { it.lotId to it.availableGrams }
        assertEquals(1_000L, remaining[lotIds["2026-05-20"]])
        assertEquals(4_000L, remaining[lotIds["2026-06-30"]])
    }

    private fun Outcome<*>.isOk(): Boolean = this is Outcome.Ok
    private fun Outcome<*>.isRejected(): Boolean = this is Outcome.Rejected
}
