package com.example.agriculture_management.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FarmAnalyticsUnitTest {

    @Test
    fun computePlantingProgress_calculatesPercentAndRemainingDays() {
        val progress = computePlantingProgress(
            plantedOnIso = "2026-08-01",
            expectedHarvestOnIso = "2026-09-20",
            today = LocalDate.of(2026, 9, 6)
        )
        // 36 of 50 days elapsed = 72%, 14 days remaining
        assertEquals(72, progress.percent)
        assertEquals(14, progress.daysRemaining)
        assertEquals("01/08/2026", progress.plantedDisplay)
        assertEquals("20/09/2026", progress.harvestDisplay)
    }

    @Test
    fun computePlantingProgress_clampsOutOfRangeAndHandlesInvalidDates() {
        val completed = computePlantingProgress("2026-08-01", "2026-09-01", LocalDate.of(2026, 10, 1))
        assertEquals(100, completed.percent)
        assertEquals(0, completed.daysRemaining)

        val beforeStart = computePlantingProgress("2026-10-01", "2026-11-01", LocalDate.of(2026, 9, 15))
        assertEquals(0, beforeStart.percent)
        assertEquals(47, beforeStart.daysRemaining)

        val invalid = computePlantingProgress("bad-date", "also-bad", LocalDate.of(2026, 9, 15))
        assertEquals(0, invalid.percent)
        assertEquals(0, invalid.daysRemaining)
    }

    @Test
    fun computeGrowthPercent_handlesIncreaseDecreaseAndZeroBaselines() {
        assertEquals(12, computeGrowthPercent(112L, 100L))
        assertEquals(-25, computeGrowthPercent(75L, 100L))
        assertEquals(100, computeGrowthPercent(50L, 0L))
        assertNull(computeGrowthPercent(0L, 0L))
    }

    @Test
    fun vietnameseGreetingAndDateFormatting_matchLocaleRules() {
        assertEquals("Chào buổi sáng", vietnameseGreeting(8))
        assertEquals("Chào buổi chiều", vietnameseGreeting(14))
        assertEquals("Chào buổi tối", vietnameseGreeting(20))
        assertEquals("Thứ Sáu, 25/09/2026", vietnameseFullDate(LocalDate.of(2026, 9, 25)))
    }

    @Test
    fun formatCompactVndAxis_formatsThousandsAndMillions() {
        assertEquals("0", formatCompactVndAxis(0L))
        assertEquals("500K", formatCompactVndAxis(500_000L))
        assertEquals("1M", formatCompactVndAxis(1_000_000L))
        assertEquals("1.5M", formatCompactVndAxis(1_500_000L))
    }

    @Test
    fun buildReportInsight_describesGrowthDeclineAndProfit() {
        val positive = buildReportInsight(112L, 100L, 900_000L, 250_000L)
        assertTrue(positive.contains("tăng 12%"))

        val decline = buildReportInsight(80L, 100L, 500_000L, 200_000L)
        assertTrue(decline.contains("giảm 20%"))

        val profit = buildReportInsight(50L, 0L, 900_000L, 250_000L)
        assertTrue(profit.contains("tăng 100%"))

        val empty = buildReportInsight(0L, 0L, 0L, 0L)
        assertTrue(empty.contains("Bắt đầu ghi"))
    }
}
