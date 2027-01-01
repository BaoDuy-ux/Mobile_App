package com.example.agriculture_management.ui

import com.example.agriculture_management.data.local.dao.Origin
import com.example.agriculture_management.data.local.dao.PlantingOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrTextTest {
    @Test
    fun lotOriginTextIncludesHarvestTrace() {
        val harvestAt = 1_760_000_000_000L
        val receivedAt = harvestAt + 3_600_000L
        val text = lotOriginText(
            Origin(
                farm = "Nông trại Xanh",
                plot = "Thửa Bắc",
                planted = "2026-10-01",
                harvest = harvestAt,
                careCount = 4,
                cropName = "Rau cải",
                lotCode = "LOT-01",
                receivedAt = receivedAt,
                expiresOn = "2026-12-01"
            )
        )
        assertTrue(text.startsWith("Nông trại Xanh\n"))
        assertTrue(text.contains("Rau cải • Lô LOT-01"))
        assertTrue(text.contains("Thửa: Thửa Bắc"))
        assertTrue(text.contains("Gieo: 2026-10-01"))
        assertTrue(text.contains("Chăm sóc: 4 lần"))
        assertTrue(text.contains("Thu hoạch: "))
        assertTrue(text.contains("Nhập kho: "))
        assertTrue(text.endsWith("Hạn dùng: 2026-12-01"))
    }

    @Test
    fun lotOriginTextHandlesStockAdjustmentLotWithoutHarvest() {
        val text = lotOriginText(
            Origin(
                farm = "Nông trại Xanh",
                plot = null,
                planted = null,
                harvest = null,
                careCount = 0,
                cropName = null,
                lotCode = "ADJ-9",
                receivedAt = null,
                expiresOn = null
            )
        )
        assertTrue(text.contains("Nông sản • Lô ADJ-9"))
        assertTrue(text.contains("Lô điều chỉnh kho • Không có hồ sơ thu hoạch"))
        assertTrue(text.endsWith("Hạn dùng: Chưa ghi"))
    }

    @Test
    fun plantingOriginTextSummarizesStatusAreaAndYield() {
        val text = plantingOriginText(
            PlantingOrigin(
                farm = "Nông trại Xanh",
                plot = "Thửa Bắc",
                cropName = "Cà chua",
                plantedOn = "2026-09-15",
                expectedHarvestOn = "2026-11-20",
                areaM2x100 = 12_550L,
                status = "ACTIVE",
                careCount = 6,
                harvestGrams = 12_500L
            )
        )
        assertTrue(text.startsWith("Nông trại Xanh\n"))
        assertTrue(text.contains("Cây trồng: Cà chua"))
        assertTrue(text.contains("Thửa: Thửa Bắc • 125.5 m²"))
        assertTrue(text.contains("Dự kiến thu hoạch: 2026-11-20"))
        assertTrue(text.contains("Trạng thái: Đang trồng"))
        assertTrue(text.contains("Chăm sóc: 6 lần"))
        assertTrue(text.endsWith("Đã thu hoạch: 12.5 kg"))
    }

    @Test
    fun decimalTextAndStatusLabelsArePlainVietnamese() {
        assertEquals("0", decimalText(0L, 3))
        assertEquals("125.5", decimalText(12_550L, 2))
        assertEquals("1", decimalText(1_000L, 3))
        assertEquals("Đã kết thúc", plantingStatusLabel("completed"))
        assertEquals("Không rõ", plantingStatusLabel("Không rõ"))
    }
}
