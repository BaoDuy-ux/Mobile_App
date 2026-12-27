package com.example.agriculture_management.ui

import com.example.agriculture_management.data.local.dao.StockLotDetailRow
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ExpiryReviewTest {
    @Test fun reviewIncludesOnlyAvailableDatedLotsThroughDayThreeInExpiryOrder() {
        val today = LocalDate.of(2026, 12, 30)
        fun lot(days: Long, grams: Long = 1000L) = StockLotDetailRow(
            "$days", "LOT", "crop", "Cải", 0L, today.plusDays(days).toString(), grams
        )
        val rows = listOf(lot(4), lot(3), lot(0), lot(-2), lot(-3, 0),
            lot(1).copy(expiresOn = null), lot(2).copy(expiresOn = "invalid"))
        assertEquals(listOf(lot(-2), lot(0), lot(3)), expiringLots(rows, today))
        assertEquals(listOf(lot(-2), lot(0), lot(3), lot(4)), expiringLots(rows, today.plusDays(1)))
    }
}
