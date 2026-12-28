package com.example.agriculture_management.feature.operations

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agriculture_management.data.repository.FarmOperationsRepository
import com.example.agriculture_management.data.repository.FarmRecordStatus
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.data.repository.LandPlotRepository
import com.example.agriculture_management.data.repository.PlantingRepository
import com.example.agriculture_management.domain.model.CreatePlanting
import com.example.agriculture_management.feature.landplot.LandPlotViewModel
import com.example.agriculture_management.platform.clock.AppClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FarmOperationsViewModelTest {

    private lateinit var database: FarmDatabase
    private lateinit var plotRepository: LandPlotRepository
    private lateinit var plantingRepository: PlantingRepository
    private lateinit var opsRepository: FarmOperationsRepository
    private val mainDispatcher = UnconfinedTestDispatcher()
    private var fakeNow = 1_760_100_000_000L
    private val fakeClock = AppClock { fakeNow }
    private val farmId = LandPlotRepository.DEFAULT_FARM_ID

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FarmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        plotRepository = LandPlotRepository(database, fakeClock)
        plantingRepository = PlantingRepository(database, fakeClock)
        opsRepository = FarmOperationsRepository(database, fakeClock)
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    private suspend fun waitUntil(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!predicate()) {
                delay(20)
            }
        }
    }

    @Test
    fun farmOperationsViewModel_handlesHarvestSaleExpenseReminderAndBackupFlows() = runBlocking {
        plotRepository.ensureDefaultFarm()
        plantingRepository.ensureDefaultCrops(farmId)
        val plot = plotRepository.observePlots(farmId).first().first()
        val crop = plantingRepository.observeCrops(farmId).first().first { it.name == "Rau cải" }
        val plantingId = plantingRepository.create(
            farmId,
            CreatePlanting(plot.id, crop.id, 10_000L, "2026-10-01", "2026-11-01")
        ).getOrThrow()

        val vm = FarmOperationsViewModel.Factory(opsRepository, farmId)
            .create(FarmOperationsViewModel::class.java)

        waitUntil { !vm.uiState.value.loading }
        assertFalse(vm.uiState.value.loading)

        // Harvest 30kg
        var harvestSuccess = false
        vm.recordHarvest(plantingId, crop.id, 30, "Thu hoạch sáng") { harvestSuccess = true }
        waitUntil { harvestSuccess && !vm.uiState.value.saving }
        waitUntil {
            vm.uiState.value.inventory.any { it.cropId == crop.id && it.totalKg == 30 }
        }

        // Overselling should fail and expose error message
        var oversellCalled = false
        vm.recordSale(crop.name, 50, 500_000L, "Khách A") { oversellCalled = true }
        waitUntil { vm.uiState.value.error != null && !vm.uiState.value.saving }
        assertFalse(oversellCalled)
        assertTrue(vm.uiState.value.error!!.contains("Tồn kho"))

        vm.clearMessages()
        assertNull(vm.uiState.value.error)

        // Valid sale of 12kg
        var saleSuccess = false
        vm.recordSale(crop.name, 12, 240_000L, "Chị Lan") { saleSuccess = true }
        waitUntil { saleSuccess && !vm.uiState.value.saving }
        waitUntil {
            vm.uiState.value.report.totalRevenueVnd == 240_000L &&
                vm.uiState.value.inventory.first { it.cropId == crop.id }.totalKg == 18
        }

        // Record expense & reminder
        var expenseSuccess = false
        vm.recordExpense(plantingId, "Vật tư", "Mua phân", 90_000L) { expenseSuccess = true }
        waitUntil { expenseSuccess && !vm.uiState.value.saving }
        waitUntil { vm.uiState.value.report.netProfitVnd == 150_000L }

        var reminderSuccess = false
        vm.addReminder(plantingId, "Tưới chiều", fakeNow + 60_000L) { reminderSuccess = true }
        waitUntil { reminderSuccess && vm.uiState.value.reminders.size == 1 }

        val remId = vm.uiState.value.reminders.single().id
        vm.toggleReminder(remId, completed = true)
        waitUntil { vm.uiState.value.reminders.single().status == FarmRecordStatus.DONE }

        // Export backup JSON
        var exportedJson: String? = null
        vm.exportBackupJson { exportedJson = it }
        waitUntil { exportedJson != null && !vm.uiState.value.saving }
        assertNotNull(vm.uiState.value.lastBackupJson)
        assertNotNull(vm.uiState.value.successMessage)
        assertTrue(exportedJson!!.contains("Mua phân"))
    }

    @Test
    fun landPlotViewModel_loadsDefaultsCreatesPlotPlantingAndSurfacesErrors() = runBlocking {
        val vm = LandPlotViewModel(plotRepository, plantingRepository)

        waitUntil { !vm.uiState.loading && vm.uiState.plots.size == 3 && vm.uiState.crops.size == 4 }
        assertEquals(3, vm.uiState.plots.size)
        assertEquals(4, vm.uiState.crops.size)

        // Create plot
        var savedPlotId: String? = null
        vm.createPlot("Vườn mới VM", 200L, "Đà Lạt", "Ghi chú", null) { savedPlotId = it.id }
        waitUntil { savedPlotId != null && !vm.uiState.saving }
        waitUntil { vm.uiState.plots.any { it.id == savedPlotId } }

        // Invalid plot triggers error
        vm.createPlot(" ", 100L, "", "", null)
        waitUntil { vm.uiState.error != null && !vm.uiState.saving }
        vm.clearError()
        assertNull(vm.uiState.error)

        // Create planting on new plot
        val cropId = vm.uiState.crops.first().id
        var plantingSaved = false
        vm.createPlanting(
            CreatePlanting(savedPlotId!!, cropId, 5_000L, "2026-10-05", "2026-11-10")
        ) { plantingSaved = true }
        waitUntil { plantingSaved && vm.uiState.plantings.any { it.plotId == savedPlotId } }
    }

    @Test
    fun farmOperationsViewModel_allowsBackToBackHarvestsWithoutStuckSavingFlag() = runBlocking {
        plotRepository.ensureDefaultFarm()
        plantingRepository.ensureDefaultCrops(farmId)
        val plot = plotRepository.observePlots(farmId).first().first()
        val crop = plantingRepository.observeCrops(farmId).first().first { it.name == "Rau cải" }
        val plantingId = plantingRepository.create(
            farmId,
            CreatePlanting(plot.id, crop.id, 10_000L, "2026-10-01", "2026-11-01")
        ).getOrThrow()

        val vm = FarmOperationsViewModel.Factory(opsRepository, farmId)
            .create(FarmOperationsViewModel::class.java)
        waitUntil { !vm.uiState.value.loading }

        repeat(4) { i ->
            var done = false
            vm.recordHarvest(plantingId, crop.id, 5, "Đợt $i") { done = true }
            waitUntil { done && !vm.uiState.value.saving }
        }
        waitUntil { vm.uiState.value.inventory.first { it.cropId == crop.id }.totalKg == 20 }
        assertEquals(4, vm.uiState.value.stockLots.size)
        assertFalse(vm.uiState.value.saving)
    }
}
