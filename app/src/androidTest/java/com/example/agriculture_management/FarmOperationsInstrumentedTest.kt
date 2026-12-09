package com.example.agriculture_management

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.repository.FarmOperationsRepository
import com.example.agriculture_management.data.repository.FarmRecordStatus
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.data.repository.LandPlotRepository
import com.example.agriculture_management.data.repository.PlantingRepository
import com.example.agriculture_management.domain.model.CreatePlanting
import com.example.agriculture_management.platform.clock.AppClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FarmOperationsInstrumentedTest {

    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val farmId = LandPlotRepository.DEFAULT_FARM_ID
    private var fakeNow = 1_760_500_000_000L
    private val clock = AppClock { fakeNow }

    private lateinit var database: FarmDatabase
    private lateinit var plotRepository: LandPlotRepository
    private lateinit var plantingRepository: PlantingRepository
    private lateinit var opsRepository: FarmOperationsRepository

    @Before
    fun setUp() = runBlocking {
        database = Room.inMemoryDatabaseBuilder(context, FarmDatabase::class.java).build()
        plotRepository = LandPlotRepository(database, clock)
        plantingRepository = PlantingRepository(database, clock)
        opsRepository = FarmOperationsRepository(database, clock)
        plotRepository.ensureDefaultFarm()
        plantingRepository.ensureDefaultCrops(farmId)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun endToEndHarvestFifoSaleExpenseReminderAndReportWorkOnAndroidSqlite() = runBlocking {
        val plot = plotRepository.observePlots(farmId).first().first()
        val crop = plantingRepository.observeCrops(farmId).first().first { it.name == "Rau cải" }
        val plantingId = plantingRepository.create(
            farmId,
            CreatePlanting(plot.id, crop.id, 15_000L, "2026-10-01", "2026-11-01")
        ).getOrThrow()

        assertTrue(opsRepository.recordHarvest(farmId, plantingId, crop.id, 10, "Đợt 1") is Outcome.Ok)
        fakeNow += 60_000L
        assertTrue(opsRepository.recordHarvest(farmId, plantingId, crop.id, 20, "Đợt 2") is Outcome.Ok)

        // Sell 15kg FIFO across both lots
        fakeNow += 60_000L
        assertTrue(opsRepository.recordSaleFifo(farmId, crop.name, 15, 300_000L, "Chợ đầu mối") is Outcome.Ok)
        assertTrue(opsRepository.recordSaleFifo(farmId, crop.name, 20, 400_000L) is Outcome.Rejected)

        val inventory = opsRepository.observeInventory(farmId).first().first { it.cropId == crop.id }
        assertEquals(15_000L, inventory.totalGrams)

        assertTrue(opsRepository.recordExpense(farmId, plantingId, "Phân bón", "Phân hữu cơ", 120_000L) is Outcome.Ok)
        val reminder = (opsRepository.createReminder(farmId, plantingId, "Tưới chiều", fakeNow + 30_000L) as Outcome.Ok).value
        opsRepository.toggleReminderCompleted(reminder.id, true)

        val summary = opsRepository.observeReportSummary(farmId).first()
        assertEquals(300_000L, summary.totalRevenueVnd)
        assertEquals(120_000L, summary.totalExpenseVnd)
        assertEquals(180_000L, summary.netProfitVnd)
        assertEquals(30_000L, summary.totalHarvestGrams)

        val doneReminder = opsRepository.observeReminders(farmId).first().first { it.id == reminder.id }
        assertEquals(FarmRecordStatus.DONE, doneReminder.status)

        val backupJson = opsRepository.exportFullBackupJson()
        assertTrue(backupJson.contains("\"checksum\""))

        // Restore into a completely fresh SQLite database to verify 13-table FK order on Android SQLite
        val restoredDb = Room.inMemoryDatabaseBuilder(context, FarmDatabase::class.java).build()
        try {
            val restoredOps = FarmOperationsRepository(restoredDb, clock)
            assertTrue(restoredOps.restoreFromBackupJson(backupJson) is Outcome.Ok)
            val restoredSummary = restoredOps.observeReportSummary(farmId).first()
            assertEquals(300_000L, restoredSummary.totalRevenueVnd)
            assertEquals(120_000L, restoredSummary.totalExpenseVnd)
            assertEquals(30_000L, restoredSummary.totalHarvestGrams)

            // Tampered checksum must be rejected
            val tampered = backupJson.replace("Chợ đầu mối", "Khách bị sửa")
            assertTrue(restoredOps.restoreFromBackupJson(tampered) is Outcome.Rejected)
        } finally {
            restoredDb.close()
        }
    }
}
