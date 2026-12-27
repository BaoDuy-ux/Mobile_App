package com.example.agriculture_management

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.repository.FarmOperationsRepository
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.data.repository.AuthRepository
import com.example.agriculture_management.data.repository.AuthSessionStore
import com.example.agriculture_management.data.repository.LandPlotRepository
import com.example.agriculture_management.data.repository.PlantingRepository
import com.example.agriculture_management.domain.model.CreatePlanting
import com.example.agriculture_management.platform.clock.SystemAppClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

class AuthAndOperationsIntegrationTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: FarmDatabase
    private lateinit var filename: String

    private class InMemorySessionStore : AuthSessionStore {
        private var current: String? = null
        override fun getCurrentUserId(): String? = current
        override fun setCurrentUserId(userId: String?) { current = userId }
    }

    @Before
    fun setup() {
        filename = "auth-ops-test-${UUID.randomUUID()}.db"
        db = Room.databaseBuilder(context, FarmDatabase::class.java, filename).build()
    }

    @After
    fun cleanup() {
        db.close()
        context.deleteDatabase(filename)
    }

    @Test
    fun registerLoginAndEndToEndCropHarvestSaleReportWorks() = runBlocking {
        val auth = AuthRepository(db, InMemorySessionStore(), SystemAppClock)
        val registered = auth.register("Lê Bảo Duy", "duy@farm.vn", "0909123456", "matkhau123", "Nông trại Duy")
        assertTrue(registered is Outcome.Ok)
        val session = (registered as Outcome.Ok).value

        auth.logout()
        assertTrue(auth.login("duy@farm.vn", "sai-pass") is Outcome.Rejected)
        assertTrue(auth.login("0909123456", "matkhau123") is Outcome.Ok)

        val plots = LandPlotRepository(db, SystemAppClock)
        val plantings = PlantingRepository(db, SystemAppClock)
        val ops = FarmOperationsRepository(db, SystemAppClock)

        val plot = plots.createPlot(session.farm.id, "Vườn Xanh", 500, "Lâm Đồng", "", null).getOrThrow()
        assertTrue(plantings.createCrop(session.farm.id, "Cà rốt", "F1", 70, "", photoUri = null).isFailure)
        val cropPhoto = "file:///data/user/0/test/files/crop_images/xa_lach.jpg"
        val crop = plantings.createCrop(session.farm.id, "Xà lách xoăn", "F1", 40, "Ưa mát", photoUri = cropPhoto).getOrThrow()
        assertEquals(cropPhoto, plantings.observeCrops(session.farm.id).first().single { it.id == crop.id }.photoUri)
        val plantingId = plantings.create(session.farm.id, CreatePlanting(plot.id, crop.id, 10000L, "2026-12-01", "2027-01-10")).getOrThrow()

        assertTrue(ops.recordHarvest(session.farm.id, plantingId, crop.id, 50, "Đợt 1").let { it is Outcome.Ok })
        val saleOutcome = ops.recordSaleFifo(session.farm.id, crop.name, 20, 600_000L, "Chợ đầu mối")
        assertTrue(saleOutcome is Outcome.Ok)
        val saleId = (saleOutcome as Outcome.Ok).value.id

        var summary = ops.observeReportSummary(session.farm.id).first()
        assertEquals(50_000L, summary.totalHarvestGrams)
        assertEquals(600_000L, summary.totalRevenueVnd)
        val invRow = ops.observeInventory(session.farm.id).first().first { it.cropId == crop.id }
        assertEquals(30, invRow.totalKg)
        assertEquals(cropPhoto, invRow.cropPhotoUri)
        assertEquals(30, ops.observeStockLots(session.farm.id).first().single().availableKg)

        // S2-03: Hủy phiếu bán hoàn kho (chỉ hoàn 1 lần)
        assertTrue(ops.voidSaleAndRestoreStock(saleId) is Outcome.Ok)
        assertTrue(ops.voidSaleAndRestoreStock(saleId) is Outcome.Rejected)
        assertEquals(50, ops.observeInventory(session.farm.id).first().first { it.cropId == crop.id }.totalKg)
        assertEquals(50, ops.observeStockLots(session.farm.id).first().single().availableKg)
        summary = ops.observeReportSummary(session.farm.id).first()
        assertEquals(0L, summary.totalRevenueVnd)

        // S2-01 & S2-02: Vụ đã thu hoạch không cho hủy, chỉ cho hoàn thành; thửa còn vụ không cho lưu trữ
        assertTrue(plantings.cancelPlanting(session.farm.id, plantingId).isFailure)
        assertTrue(plots.archivePlot(plot.id).isFailure)
        assertTrue(plantings.completePlanting(session.farm.id, plantingId).isSuccess)
        assertEquals(0L, db.plantingDao().occupiedArea(plot.id))
        assertEquals(1, plantings.observePlantingHistory(session.farm.id).first().size)
        assertTrue(plots.archivePlot(plot.id).isSuccess)

        val backupJson = ops.exportFarmBackup(session.farm.id)
        assertTrue("passwordHash" !in backupJson)
        assertTrue(session.user.email !in backupJson)
        assertTrue(ops.restoreFarmBackup(backupJson, session.farm.id) is Outcome.Ok)
        assertTrue(backupJson.contains("\"users\""))
        assertTrue(backupJson.contains("\"crops\""))
        assertTrue(backupJson.contains("Xà lách xoăn"))
    }

    @Test
    fun editDeleteCareAndReminder_restoreArchived_plannedActivation_andUpdateFarm() = runBlocking {
        val auth = AuthRepository(db, InMemorySessionStore(), SystemAppClock)
        val session = (auth.register("Nguyễn Thị Lan", "lan@farm.vn", "0911222333", "matkhau123", "Vườn Lan") as Outcome.Ok).value

        assertTrue(auth.updateFarm(session.farm.id, "   ", "Đà Lạt") is Outcome.Rejected)
        val updatedFarm = (auth.updateFarm(session.farm.id, "Nông trại Cao Nguyên", "Lạc Dương, Lâm Đồng") as Outcome.Ok).value
        assertEquals("Nông trại Cao Nguyên", updatedFarm.name)
        assertEquals("Lạc Dương, Lâm Đồng", auth.observeFarmForUser(session.user.id).first()?.address)

        val plots = LandPlotRepository(db, SystemAppClock)
        val plantings = PlantingRepository(db, SystemAppClock)
        val ops = FarmOperationsRepository(db, SystemAppClock)

        val plot = plots.createPlot(session.farm.id, "Đồi Chè", 400, "Lạc Dương", "", "file:///plot_images/test.jpg").getOrThrow()
        val crop = plantings.createCrop(session.farm.id, "Bắp cải", "F1", 60, "", "file:///crop_images/bapcai.jpg").getOrThrow()

        // Planned planting reserves area, then activates to ACTIVE
        val plannedId = plantings.create(
            session.farm.id,
            CreatePlanting(plot.id, crop.id, 15000L, "2027-01-10", "2027-03-10", status = "PLANNED")
        ).getOrThrow()
        assertEquals("PLANNED", plantings.observePlantings(session.farm.id).first().single { it.id == plannedId }.status)
        assertTrue(plots.archivePlot(plot.id).isFailure)
        assertTrue(plantings.activatePlanting(session.farm.id, plannedId).isSuccess)
        assertEquals("ACTIVE", plantings.observePlantings(session.farm.id).first().single { it.id == plannedId }.status)
        assertTrue(plantings.activatePlanting(session.farm.id, plannedId).isFailure)

        // Care activity edit & delete
        val care = (ops.recordCareActivity(plannedId, "WATER", "Tưới nhỏ giọt", "Sáng sớm") as Outcome.Ok).value
        assertTrue(ops.updateCareActivity(care.id, "FERTILIZE", "Bón phân NPK", "Đã điều chỉnh") is Outcome.Ok)
        val editedCare = ops.observeActivities(session.farm.id).first().single { it.id == care.id }
        assertEquals("FERTILIZE", editedCare.type)
        assertEquals("Bón phân NPK", editedCare.title)
        assertEquals("Đã điều chỉnh", editedCare.note)
        assertTrue(ops.deleteCareActivity(care.id) is Outcome.Ok)
        assertFalse(ops.observeActivities(session.farm.id).first().any { it.id == care.id })

        // HARVEST auto-activity cannot be edited or deleted directly
        val harv = (ops.recordHarvest(session.farm.id, plannedId, crop.id, 10, "Lứa đầu") as Outcome.Ok).value
        assertTrue(harv.quantityGrams == 10_000L)
        val harvestActivity = ops.observeActivities(session.farm.id).first().single { it.type == "HARVEST" }
        assertTrue(ops.updateCareActivity(harvestActivity.id, "CARE", "Sửa sai", "") is Outcome.Rejected)
        assertTrue(ops.deleteCareActivity(harvestActivity.id) is Outcome.Rejected)

        // Reminder edit & delete
        val rem = (ops.createReminder(session.farm.id, plannedId, "Kiểm tra sâu bệnh", 1_800_000_000_000L) as Outcome.Ok).value
        assertTrue(ops.updateReminder(rem.id, null, "Bón thúc đợt 2", 1_800_086_400_000L) is Outcome.Ok)
        val updatedRem = ops.observeReminders(session.farm.id).first().single { it.id == rem.id }
        assertEquals("Bón thúc đợt 2", updatedRem.title)
        assertTrue(ops.deleteReminder(rem.id) is Outcome.Ok)
        assertFalse(ops.observeReminders(session.farm.id).first().any { it.id == rem.id })

        // Archive & restore plot and crop
        assertTrue(plantings.completePlanting(session.farm.id, plannedId).isSuccess)
        assertTrue(plots.archivePlot(plot.id).isSuccess)
        assertTrue(plots.observePlots(session.farm.id).first().none { it.id == plot.id })
        assertTrue(plots.observeArchivedPlots(session.farm.id).first().any { it.id == plot.id })
        assertTrue(plots.restorePlot(plot.id).isSuccess)
        assertTrue(plots.observePlots(session.farm.id).first().any { it.id == plot.id })

        assertTrue(plantings.archiveCrop(session.farm.id, crop.id).isSuccess)
        assertTrue(plantings.observeCrops(session.farm.id).first().none { it.id == crop.id })
        assertTrue(plantings.observeArchivedCrops(session.farm.id).first().any { it.id == crop.id })
        assertTrue(plantings.restoreCrop(session.farm.id, crop.id).isSuccess)
        assertTrue(plantings.observeCrops(session.farm.id).first().any { it.id == crop.id })
    }
}
