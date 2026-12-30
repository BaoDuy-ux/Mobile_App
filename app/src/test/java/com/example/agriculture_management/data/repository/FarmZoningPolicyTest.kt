package com.example.agriculture_management.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FarmZoningPolicyTest {

    @Test
    fun maxZones_isLimitedByAreaAndSixBySixCap() {
        assertEquals(0, FarmZoningPolicy.maxZones(0))
        assertEquals(0, FarmZoningPolicy.maxZones(3))
        assertEquals(1, FarmZoningPolicy.maxZones(4))
        assertEquals(3, FarmZoningPolicy.maxZones(12))
        assertEquals(4, FarmZoningPolicy.maxZones(16))
        assertEquals(9, FarmZoningPolicy.maxZones(36))
        assertEquals(36, FarmZoningPolicy.maxZones(144))
        assertEquals(36, FarmZoningPolicy.maxZones(10_000))
    }

    @Test
    fun gridError_rejectsOutOfRangeAndTooManyZonesForSmallPlots() {
        assertNotNull(FarmZoningPolicy.gridError(1200, 1, 3))
        assertNotNull(FarmZoningPolicy.gridError(1200, 3, 7))

        val tooSmallFor2x2 = FarmZoningPolicy.gridError(12, 2, 2)
        assertNotNull(tooSmallFor2x2)
        assertTrue(tooSmallFor2x2!!.contains("tối đa 3 khu"))
        assertNotNull(FarmZoningPolicy.gridError(15, 2, 2))
        assertNotNull(FarmZoningPolicy.gridError(16, 2, 3))
        assertNotNull(FarmZoningPolicy.gridError(16, 3, 3))
        assertNotNull(FarmZoningPolicy.gridError(100, 6, 6))

        assertNull(FarmZoningPolicy.gridError(16, 2, 2))
        assertNull(FarmZoningPolicy.gridError(100, 5, 5))
        assertNull(FarmZoningPolicy.gridError(144, 6, 6))
        assertNull(FarmZoningPolicy.gridError(1200, 3, 5))
    }

    @Test
    fun autoGrid_picksMostCellsClosestToSquare() {
        assertNull(FarmZoningPolicy.autoGrid(0))
        assertNull(FarmZoningPolicy.autoGrid(15))
        assertEquals(ZoneGrid(2, 2), FarmZoningPolicy.autoGrid(16))
        assertEquals(ZoneGrid(2, 2), FarmZoningPolicy.autoGrid(23))
        assertEquals(ZoneGrid(2, 3), FarmZoningPolicy.autoGrid(24))
        assertEquals(ZoneGrid(3, 3), FarmZoningPolicy.autoGrid(36))
        assertEquals(ZoneGrid(3, 4), FarmZoningPolicy.autoGrid(48))
        assertEquals(ZoneGrid(4, 4), FarmZoningPolicy.autoGrid(64))
        assertEquals(ZoneGrid(4, 5), FarmZoningPolicy.autoGrid(81))
        assertEquals(ZoneGrid(6, 6), FarmZoningPolicy.autoGrid(144))
        assertEquals(ZoneGrid(6, 6), FarmZoningPolicy.autoGrid(1200))
    }

    @Test
    fun planCells_withoutSharesLeavesAllCellsEmpty() {
        assertEquals(listOf(null, null, null, null), FarmZoningPolicy.planCells(100, 2, 2, emptyList()))
        assertEquals(listOf(null, null, null, null), FarmZoningPolicy.planCells(100, 2, 2, listOf(CropAreaShare("A", 0))))
        assertTrue(FarmZoningPolicy.planCells(100, 0, 2, emptyList()).isEmpty())
    }

    @Test
    fun planCells_splitsFullCoverageIntoContiguousBlocks() {
        val cells = FarmZoningPolicy.planCells(
            100, 2, 2, listOf(CropAreaShare("A", 5000), CropAreaShare("B", 5000))
        )
        assertEquals(listOf("A", "A", "B", "B"), cells)

        val merged = FarmZoningPolicy.planCells(
            100, 2, 2,
            listOf(CropAreaShare("A", 2000), CropAreaShare("B", 2000), CropAreaShare("A", 3000), CropAreaShare("B", 3000))
        )
        assertEquals(listOf("A", "A", "B", "B"), merged)
    }

    @Test
    fun planCells_keepsUnplantedCellsWhenSharesCoverPartOfPlot() {
        val cells = FarmZoningPolicy.planCells(
            100, 2, 2, listOf(CropAreaShare("A", 3000), CropAreaShare("B", 3000))
        )
        assertEquals(listOf("A", "B", null, null), cells)

        val single = FarmZoningPolicy.planCells(100, 2, 2, listOf(CropAreaShare("A", 10000)))
        assertEquals(listOf("A", "A", "A", "A"), single)

        val overCovered = FarmZoningPolicy.planCells(
            16, 2, 2, listOf(CropAreaShare("A", 1000), CropAreaShare("B", 1000))
        )
        assertEquals(listOf("A", "A", "B", "B"), overCovered)
    }

    @Test
    fun planCells_breaksRemainderTiesInFavourOfCropThenShare() {
        // 4 cells: A gets exact 0.5 -> 0 (remainder 5000), unplanted exact 3.5 -> 3 (remainder 5000).
        // The single leftover cell goes to the crop rather than the unplanted party.
        val cropFirst = FarmZoningPolicy.planCells(100, 2, 2, listOf(CropAreaShare("A", 1250)))
        assertEquals(listOf("A", null, null, null), cropFirst)

        // A and B tie on remainder 8000: the larger share wins the leftover cell.
        val byShare = FarmZoningPolicy.planCells(
            100, 2, 2, listOf(CropAreaShare("A", 2000), CropAreaShare("B", 1000))
        )
        // exact A = 0.8, B = 0.4, unplanted 7000 -> 2.8 (2 cells, rem 8000); A(+1) -> A=1, B=0
        assertEquals(listOf("A", null, null, null), byShare)
    }

    @Test
    fun planCells_ignoresBlankIdsAndNonPositiveShares() {
        val cells = FarmZoningPolicy.planCells(
            100, 2, 2,
            listOf(CropAreaShare("  ", 5000), CropAreaShare(" A ", 3000), CropAreaShare("B", -10))
        )
        assertEquals(listOf("A", null, null, null), cells)
    }
}
