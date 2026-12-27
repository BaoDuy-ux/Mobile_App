package com.example.agriculture_management.ui

import com.example.agriculture_management.data.local.entity.SupplyMove
import org.junit.Assert.assertEquals
import org.junit.Test

class SupplyHistoryTest {
    @Test fun filtersCombineWithoutChangingBalancesOrOrder() {
        val buy = SupplyMove("1", "farm", "Đạm", "kg", 5000, 1)
        val use = buy.copy(id = "2", milli = -1000, occurredAt = 2)
        val seed = buy.copy(id = "3", name = "Hạt giống", occurredAt = 3)
        val rows = listOf(seed, use, buy)
        assertEquals(listOf(use, buy), filterSupplyHistory(rows, "  đẠM ", 0))
        assertEquals(listOf(buy), filterSupplyHistory(rows, "Đạm", 1))
        assertEquals(listOf(use), filterSupplyHistory(rows, "", 2))
        assertEquals(emptyList<SupplyMove>(), filterSupplyHistory(rows, "Hạt", 2))
        assertEquals(listOf(seed, use, buy), filterSupplyHistory(rows, "", 0))
    }
}
