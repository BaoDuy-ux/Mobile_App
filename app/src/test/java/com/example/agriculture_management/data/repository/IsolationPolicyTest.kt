package com.example.agriculture_management.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class IsolationPolicyTest {
    private val zone: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

    private fun at(day: LocalDate, hour: Int = 8, minute: Int = 0) =
        day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun validationAcceptsOnlySprayWithinOneToNinetyDays() {
        assertNull(IsolationPolicy.validationError("SPRAY", null))
        assertNull(IsolationPolicy.validationError("WATER", null))
        assertNull(IsolationPolicy.validationError("spray", 1))
        assertNull(IsolationPolicy.validationError("SPRAY", 90))
        assertNull(IsolationPolicy.validationError("SPRAY", 7))
        assertNotNull(IsolationPolicy.validationError("SPRAY", 0))
        assertNotNull(IsolationPolicy.validationError("SPRAY", 91))
        assertNotNull(IsolationPolicy.validationError("WATER", 7))
        assertNotNull(IsolationPolicy.validationError("FERTILIZE", 5))
    }

    @Test
    fun windowBlocksSprayDayThroughDayBeforeSafeDay() {
        val sprayDay = LocalDate.of(2026, 10, 10)
        val window = IsolationPolicy.window(at(sprayDay, 23, 45), 7, zone)
        assertEquals(sprayDay, window.sprayDay)
        assertEquals(LocalDate.of(2026, 10, 17), window.safeFrom)
        assertEquals(LocalDate.of(2026, 10, 16), window.lastBlockedDay)
        assertEquals("16/10/2026", window.formatLastBlocked())
    }

    @Test
    fun remainingDaysCountsDownToZeroAtSafeDay() {
        val sprayDay = LocalDate.of(2026, 10, 10)
        val sprayAt = at(sprayDay)
        assertEquals(7L, IsolationPolicy.remainingDays(sprayAt, 7, at(sprayDay), zone))
        assertEquals(7L, IsolationPolicy.remainingDays(sprayAt, 7, at(sprayDay, 23), zone))
        assertEquals(1L, IsolationPolicy.remainingDays(sprayAt, 7, at(sprayDay.plusDays(6)), zone))
        assertEquals(0L, IsolationPolicy.remainingDays(sprayAt, 7, at(sprayDay.plusDays(7), 0, 1), zone))
        assertEquals(0L, IsolationPolicy.remainingDays(sprayAt, 7, at(sprayDay.plusDays(20)), zone))
    }

    @Test
    fun harvestBlockMessageExplainsLastBlockedDayAndRemainingDays() {
        val sprayDay = LocalDate.of(2026, 10, 10)
        val sprayAt = at(sprayDay, 9)
        assertNull(IsolationPolicy.harvestBlockMessage(sprayAt, 7, at(sprayDay.plusDays(7), 6), zone))
        val sameDay = IsolationPolicy.harvestBlockMessage(sprayAt, 7, at(sprayDay, 18), zone)
        assertNotNull(sameDay)
        assertTrue(sameDay!!.contains("16/10/2026") && sameDay.contains("còn 7 ngày"))
        val lastDay = IsolationPolicy.harvestBlockMessage(sprayAt, 7, at(sprayDay.plusDays(6), 23), zone)
        assertNotNull(lastDay)
        assertTrue(lastDay!!.contains("còn 1 ngày"))
    }
}
