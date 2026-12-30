package com.example.agriculture_management.data.repository

import com.example.agriculture_management.domain.model.CreatePlanting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class LandPlotAndPlantingValidationTest {

    @Test
    fun validatePlotInput_rejectsBlankName() {
        val error = LandPlotRepository.validatePlotInput(name = "   ", areaM2 = 100)
        assertNotNull(error)
        assertEquals("Tên thửa đất không được rỗng", error?.message)
    }

    @Test
    fun validatePlotInput_rejectsNonPositiveArea() {
        assertNotNull(LandPlotRepository.validatePlotInput(name = "Vườn A", areaM2 = 0))
        assertNotNull(LandPlotRepository.validatePlotInput(name = "Vườn A", areaM2 = -5))
    }

    @Test
    fun validatePlotInput_acceptsValidInput() {
        assertNull(LandPlotRepository.validatePlotInput(name = "Vườn A", areaM2 = 1200))
    }

    @Test
    fun validateCreateInput_rejectsNonPositiveArea() {
        assertThrows(IllegalArgumentException::class.java) {
            PlantingRepository.validateCreateInput(
                CreatePlanting("plot-1", "crop-1", 0L, "2026-10-04", "2026-11-04")
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlantingRepository.validateCreateInput(
                CreatePlanting("plot-1", "crop-1", -100L, "2026-10-04", "2026-11-04")
            )
        }
    }

    @Test
    fun validateCreateInput_rejectsInvalidDatesAndHarvestBeforePlanted() {
        assertThrows(IllegalArgumentException::class.java) {
            PlantingRepository.validateCreateInput(
                CreatePlanting("plot-1", "crop-1", 500L, "2026-02-30", "2026-03-10")
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlantingRepository.validateCreateInput(
                CreatePlanting("plot-1", "crop-1", 500L, "2026-10-04", "2026-10-03")
            )
        }
    }

    @Test
    fun validateCreateInput_parsesValidDates() {
        val (planted, harvest) = PlantingRepository.validateCreateInput(
            CreatePlanting("plot-1", "crop-1", 2050L, "2026-10-04", "2026-11-04")
        )
        assertEquals(LocalDate.of(2026, 10, 4), planted)
        assertEquals(LocalDate.of(2026, 11, 4), harvest)
    }

    @Test
    fun validateCropInput_rejectsBlankNameAndInvalidGrowthDays() {
        assertThrows(IllegalArgumentException::class.java) {
            PlantingRepository.validateCropInput("   ", 30)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlantingRepository.validateCropInput("Xà lách", 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlantingRepository.validateCropInput("Xà lách", -5)
        }
    }

    @Test
    fun validateCropInput_trimsValidName() {
        assertEquals("Xà lách Romaine", PlantingRepository.validateCropInput("  Xà lách Romaine ", 45))
        assertEquals("Dưa leo", PlantingRepository.validateCropInput("Dưa leo", null))
    }

    @Test
    fun validateCropInput_requiresPhotoWhenEnforced() {
        assertThrows(IllegalArgumentException::class.java) {
            PlantingRepository.validateCropInput("Cà rốt", 70, photoUri = null, requirePhoto = true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlantingRepository.validateCropInput("Khoai tây", 90, photoUri = "   ", requirePhoto = true)
        }
        assertEquals(
            "Cà rốt",
            PlantingRepository.validateCropInput("Cà rốt", 70, photoUri = "file:///crop_images/carot.jpg", requirePhoto = true)
        )
    }

    @Test
    fun validatePlotInput_rejectsTinyAreasBelowMinimum() {
        val one = LandPlotRepository.validatePlotInput(name = "Vườn A", areaM2 = 1)
        val two = LandPlotRepository.validatePlotInput(name = "Vườn A", areaM2 = 2)
        val three = LandPlotRepository.validatePlotInput(name = "Vườn A", areaM2 = 3)
        assertEquals("Diện tích thửa đất phải tối thiểu 4 m²", one?.message)
        assertEquals(one?.message, two?.message)
        assertEquals(one?.message, three?.message)
        assertNull(LandPlotRepository.validatePlotInput(name = "Vườn A", areaM2 = 4))
    }

    @Test
    fun validateCoordinates_requiresBothValuesInValidRange() {
        assertNull(LandPlotRepository.validateCoordinates(null, null))
        assertNull(LandPlotRepository.validateCoordinates(11.9404, 108.4583))
        assertNull(LandPlotRepository.validateCoordinates(-90.0, 180.0))
        assertNotNull(LandPlotRepository.validateCoordinates(11.9404, null))
        assertNotNull(LandPlotRepository.validateCoordinates(null, 108.4583))
        assertNotNull(LandPlotRepository.validateCoordinates(90.1, 108.4583))
        assertNotNull(LandPlotRepository.validateCoordinates(11.9404, -180.1))
        assertNotNull(LandPlotRepository.validateCoordinates(Double.NaN, 108.4583))
        assertNotNull(LandPlotRepository.validateCoordinates(11.9404, Double.POSITIVE_INFINITY))
    }

    @Test
    fun normalizeCreateStatus_acceptsActiveAndPlannedAndRejectsInvalid() {
        assertEquals("ACTIVE", PlantingRepository.normalizeCreateStatus("active"))
        assertEquals("PLANNED", PlantingRepository.normalizeCreateStatus(" PLANNED "))
        assertThrows(IllegalArgumentException::class.java) {
            PlantingRepository.normalizeCreateStatus("COMPLETED")
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlantingRepository.validateCreateInput(
                CreatePlanting("plot-1", "crop-1", 500L, "2026-10-04", "2026-11-04", status = "INVALID")
            )
        }
    }
}
