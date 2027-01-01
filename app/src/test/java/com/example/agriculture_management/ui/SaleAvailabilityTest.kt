package com.example.agriculture_management.ui

import com.example.agriculture_management.data.local.dao.StockLotDetailRow
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SaleAvailabilityTest {
    private val today = LocalDate.of(2026, 3, 1)
    private fun lot(grams: Long, date: String?) =
        StockLotDetailRow("lot", "code", "a", "Cải", 0L, date, grams)
    private val lots = listOf(lot(600, null), lot(550, "2026-03-01"),
        lot(2000, "2026-02-28"), lot(9000, null).copy(cropId = "b"), lot(0, null))

    @Test fun includesExpiryDayAndAddsGramsBeforeRounding() {
        val result = saleAvailability(lots, "a", today)
        assertEquals(SaleAvailability(1150, 2000), result)
        assertEquals(1L, result.wholeKg)
        assertEquals("1,15", result.kg(result.eligibleGrams))
    }

    @Test fun recalculatesForSelectedSaleDayAndCrop() {
        assertEquals(SaleAvailability(600, 2550), saleAvailability(lots, "a", today.plusDays(1)))
        assertEquals(SaleAvailability(3150, 0), saleAvailability(lots, "a", today.minusDays(1)))
        assertEquals(SaleAvailability(0, 0), saleAvailability(lots, null, today))
    }

    @Test fun excludesLotsReceivedAfterSaleDay() {
        val zone = java.time.ZoneId.systemDefault()
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val mixed = listOf(
            lot(700, null).copy(receivedAt = dayStart),
            lot(1300, null).copy(receivedAt = dayEnd),
            lot(2500, "2026-02-27").copy(receivedAt = dayStart)
        )
        assertEquals(SaleAvailability(700, 2500), saleAvailability(mixed, "a", today))
        assertEquals(SaleAvailability(2000, 2500), saleAvailability(mixed, "a", today.plusDays(1)))
    }
}
