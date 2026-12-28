package com.example.agriculture_management.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.data.local.entity.FarmEntity
import com.example.agriculture_management.domain.model.CreatePlanting
import com.example.agriculture_management.domain.model.SplitPlotPart
import com.example.agriculture_management.platform.clock.AppClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LandPlotAndPlantingRepositoryTest {

    private lateinit var database: FarmDatabase
    private lateinit var plotRepository: LandPlotRepository
    private lateinit var plantingRepository: PlantingRepository
    private var fakeNow = 1_760_000_000_000L
    private val fakeClock = AppClock { fakeNow }
    private val farmId = LandPlotRepository.DEFAULT_FARM_ID

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FarmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        plotRepository = LandPlotRepository(database, fakeClock)
        plantingRepository = PlantingRepository(database, fakeClock)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun ensureDefaultFarm_isIdempotentAndSeedsThreePlots() = runTest {
        plotRepository.ensureDefaultFarm()
        plotRepository.ensureDefaultFarm()

        val plots = plotRepository.observePlots(farmId).first()
        assertEquals(3, plots.size)
        assertTrue(plots.any { it.name == "Vườn sau nhà" && it.areaM2 == 1200L })
    }

    @Test
    fun createPlot_trimsFieldsAndRejectsInvalidInputs() = runTest {
        plotRepository.ensureDefaultFarm()

        assertTrue(plotRepository.createPlot(farmId, "   ", 100L, "", "", null).isFailure)
        assertTrue(plotRepository.createPlot(farmId, "Vườn A", 0L, "", "", null).isFailure)
        assertTrue(plotRepository.createPlot(farmId, "Vườn A", -50L, "", "", null).isFailure)

        val created = plotRepository.createPlot(
            farmId = farmId,
            name = "  Vườn kiểm thử  ",
            areaM2 = 450L,
            location = "  Đà Lạt  ",
            note = "  Đất đỏ  ",
            photoUri = null
        ).getOrThrow()

        assertEquals("Vườn kiểm thử", created.name)
        assertEquals("Đà Lạt", created.location)
        assertEquals("Đất đỏ", created.note)
        assertEquals(450L, created.areaM2)

        val observed = plotRepository.observePlots(farmId).first()
        assertTrue(observed.any { it.id == created.id && it.name == "Vườn kiểm thử" })
    }

    @Test
    fun archivePlot_hidesPlotFromActiveObservation() = runTest {
        plotRepository.ensureDefaultFarm()
        val created = plotRepository.createPlot(farmId, "Vườn tạm", 100L, "", "", null).getOrThrow()

        plotRepository.archivePlot(created.id)
        val observed = plotRepository.observePlots(farmId).first()
        assertTrue(observed.none { it.id == created.id })
    }

    @Test
    fun updatePlot_rejectsInvalidAreaAndShrinkingBelowOccupiedPlantings() = runTest {
        plotRepository.ensureDefaultFarm()
        plantingRepository.ensureDefaultCrops(farmId)
        val crop = plantingRepository.observeCrops(farmId).first().first()
        val plot = plotRepository.createPlot(farmId, "Thửa 100m2", 100L, "", "", null).getOrThrow()

        plantingRepository.create(
            farmId,
            CreatePlanting(plot.id, crop.id, 6_050L, "2026-10-01", "2026-11-01")
        ).getOrThrow()

        assertTrue(plotRepository.updatePlot(plot.copy(name = " ")).isFailure)
        assertTrue(plotRepository.updatePlot(plot.copy(areaM2 = 0L)).isFailure)

        val shrinkTooSmall = runCatching {
            plotRepository.updatePlot(plot.copy(areaM2 = 60L)).getOrThrow()
        }
        assertTrue(shrinkTooSmall.isFailure)
        assertEquals(100L, database.plotDao().findById(plot.id)?.areaM2)

        fakeNow += 1_000L
        plotRepository.updatePlot(plot.copy(name = "Thửa cập nhật", areaM2 = 61L)).getOrThrow()
        val updated = database.plotDao().findById(plot.id)!!
        assertEquals("Thửa cập nhật", updated.name)
        assertEquals(61L, updated.areaM2)
        assertEquals(fakeNow, updated.updatedAt)
    }

    @Test
    fun plantingCreate_enforcesCapacityDatesAndOwnershipRules() = runTest {
        plotRepository.ensureDefaultFarm()
        database.cropDao().insert(
            com.example.agriculture_management.data.local.entity.CropEntity(
                "$farmId-crop-4", farmId, "Khác", createdAt = 0, updatedAt = 0
            )
        )
        plantingRepository.ensureDefaultCrops(farmId)
        plantingRepository.ensureDefaultCrops(farmId)

        val crops = plantingRepository.observeCrops(farmId).first()
        assertEquals(4, crops.size)
        assertTrue(crops.none { it.name == "Khác" })
        val crop = crops.first()
        val plot = plotRepository.createPlot(farmId, "Thửa rau", 100L, "", "", null).getOrThrow()

        // Invalid area & dates
        assertTrue(plantingRepository.create(farmId, CreatePlanting(plot.id, crop.id, 0L, "2026-10-01", "2026-11-01")).isFailure)
        assertTrue(plantingRepository.create(farmId, CreatePlanting(plot.id, crop.id, -100L, "2026-10-01", "2026-11-01")).isFailure)
        assertTrue(plantingRepository.create(farmId, CreatePlanting(plot.id, crop.id, 1000L, "2026-02-30", "2026-03-10")).isFailure)
        assertTrue(plantingRepository.create(farmId, CreatePlanting(plot.id, crop.id, 1000L, "2026-10-10", "2026-10-09")).isFailure)

        // Cumulative area checks (60.00 m2 + 40.01 m2 rejected; 60.00 + 40.00 accepted)
        val firstId = plantingRepository.create(
            farmId,
            CreatePlanting(plot.id, crop.id, 6_000L, "2026-10-01", "2026-11-01")
        ).getOrThrow()
        assertTrue(
            plantingRepository.create(
                farmId,
                CreatePlanting(plot.id, crop.id, 4_001L, "2026-10-01", "2026-11-01")
            ).isFailure
        )
        val secondId = plantingRepository.create(
            farmId,
            CreatePlanting(plot.id, crop.id, 4_000L, "2026-10-02", "2026-11-02")
        ).getOrThrow()

        val activePlantings = plantingRepository.observePlantings(farmId).first()
        assertEquals(2, activePlantings.size)
        assertTrue(activePlantings.any { it.id == firstId })
        assertTrue(activePlantings.any { it.id == secondId })
        assertEquals(10_000L, database.plantingDao().occupiedArea(plot.id))

        // Cross-farm & missing references rejected
        database.farmDao().insert(
            FarmEntity("other-farm", LandPlotRepository.DEFAULT_USER_ID, "Nông trại khác", createdAt = 0, updatedAt = 0)
        )
        plantingRepository.ensureDefaultCrops("other-farm")
        val foreignCrop = plantingRepository.observeCrops("other-farm").first().first()
        val sparePlot = plotRepository.createPlot(farmId, "Thửa dự phòng", 50L, "", "", null).getOrThrow()
        assertTrue(
            plantingRepository.create(
                farmId,
                CreatePlanting(sparePlot.id, foreignCrop.id, 1_000L, "2026-10-01", "2026-11-01")
            ).isFailure
        )
        assertTrue(
            plantingRepository.create(
                farmId,
                CreatePlanting("missing-plot", crop.id, 1_000L, "2026-10-01", "2026-11-01")
            ).isFailure
        )

        plotRepository.archivePlot(sparePlot.id)
        assertTrue(
            plantingRepository.create(
                farmId,
                CreatePlanting(sparePlot.id, crop.id, 1_000L, "2026-10-01", "2026-11-01")
            ).isFailure
        )
    }

    @Test
    fun splitPlot_splitsEmptyPlotAndEnforcesAreaAndOccupancyRules() = runTest {
        plotRepository.ensureDefaultFarm()
        plantingRepository.ensureDefaultCrops(farmId)
        val crop = plantingRepository.observeCrops(farmId).first().first()
        val emptyPlot = plotRepository.createPlot(
            farmId, "Thửa lớn", 1200L, "Đà Lạt", "Ghi chú gốc", "file:///photo.jpg"
        ).getOrThrow()

        // Validation rejections
        assertTrue(plotRepository.splitPlot(farmId, emptyPlot.id, listOf(SplitPlotPart("Chỉ 1", 1200L))).isFailure)
        assertTrue(
            plotRepository.splitPlot(
                farmId, emptyPlot.id,
                List(13) { SplitPlotPart("P$it", 90L) }
            ).isFailure
        )
        assertTrue(
            plotRepository.splitPlot(
                farmId, emptyPlot.id,
                listOf(SplitPlotPart(" ", 600L), SplitPlotPart("Ô B", 600L))
            ).isFailure
        )
        assertTrue(
            plotRepository.splitPlot(
                farmId, emptyPlot.id,
                listOf(SplitPlotPart("Ô A", 0L), SplitPlotPart("Ô B", 1200L))
            ).isFailure
        )
        assertTrue(
            plotRepository.splitPlot(
                farmId, emptyPlot.id,
                listOf(SplitPlotPart("Ô A", 500L), SplitPlotPart("Ô B", 500L))
            ).isFailure
        )

        // Valid 4-way split of empty plot
        val splitResult = plotRepository.splitPlot(
            farmId, emptyPlot.id,
            listOf(
                SplitPlotPart("Ô A", 300L),
                SplitPlotPart("Ô B", 300L),
                SplitPlotPart("Ô C", 300L),
                SplitPlotPart("Ô D", 300L)
            )
        ).getOrThrow()
        assertEquals(4, splitResult.size)
        assertEquals(emptyPlot.id, splitResult.first().id)
        assertEquals(1200L, splitResult.sumOf { it.areaM2 })
        assertTrue(splitResult.all { it.location == "Đà Lạt" && it.photoUri == "file:///photo.jpg" })
        assertEquals(4, plotRepository.observePlots(farmId).first().count { it.name.startsWith("Ô ") })

        // Occupied plot rule: 400 m2 occupied -> Part 1 must be >= 400 m2
        val plantedPlot = plotRepository.createPlot(farmId, "Thửa có vụ", 1000L, "", "", null).getOrThrow()
        plantingRepository.create(
            farmId, CreatePlanting(plantedPlot.id, crop.id, 40_000L, "2026-10-01", "2026-11-15")
        ).getOrThrow()
        assertTrue(
            plotRepository.splitPlot(
                farmId, plantedPlot.id,
                listOf(SplitPlotPart("Phần 1", 399L), SplitPlotPart("Phần 2", 601L))
            ).isFailure
        )
        val okSplit = plotRepository.splitPlot(
            farmId, plantedPlot.id,
            listOf(SplitPlotPart("Phần 1", 400L), SplitPlotPart("Phần 2", 600L))
        ).getOrThrow()
        assertEquals(2, okSplit.size)
        assertEquals(400L, okSplit[0].areaM2)
        assertEquals(600L, okSplit[1].areaM2)

        // Wrong farm & archived plot rejected
        assertTrue(
            plotRepository.splitPlot(
                "other-farm", okSplit[1].id,
                listOf(SplitPlotPart("X", 300L), SplitPlotPart("Y", 300L))
            ).isFailure
        )
        plotRepository.archivePlot(okSplit[1].id)
        assertTrue(
            plotRepository.splitPlot(
                farmId, okSplit[1].id,
                listOf(SplitPlotPart("X", 300L), SplitPlotPart("Y", 300L))
            ).isFailure
        )
    }
}
