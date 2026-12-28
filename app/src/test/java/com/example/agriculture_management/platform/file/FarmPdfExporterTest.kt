package com.example.agriculture_management.platform.file

import com.example.agriculture_management.ui.FarmLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FarmPdfExporterTest {

    @Test
    fun wrapText_wrapsMultiWordLinesAndTruncatesWithEllipsis() {
        val monoMeasure: (String) -> Float = { it.length.toFloat() }
        val wrapped = wrapText(
            "Rau cải xanh phát triển tốt ở vườn sau nhà",
            maxWidthPx = 14f,
            measureWidth = monoMeasure,
            maxLines = 3
        )
        assertTrue(wrapped.size in 2..3)
        assertTrue(wrapped.all { it.length <= 14 })

        val truncated = wrapText(
            "Đây là một ghi chú rất dài để kiểm tra khả năng cắt dòng bằng dấu ba chấm khi vượt quá số dòng tối đa cho phép",
            maxWidthPx = 16f,
            measureWidth = monoMeasure,
            maxLines = 2
        )
        assertEquals(2, truncated.size)
        assertTrue(truncated.last().endsWith("…"))

        val longWord = wrapText("AAAAAAAAAAAAAAAAAAAAAAAAAAAA", maxWidthPx = 10f, measureWidth = monoMeasure, maxLines = 2)
        assertEquals(2, longWord.size)
        assertTrue(longWord.last().endsWith("…"))
    }

    @Test
    fun buildPages_handlesEmptyReportAndRepeatsTableHeadersAcrossPages() {
        val measureTitle: (String) -> Float = { it.length * 5.2f }
        val measureDetail: (String) -> Float = { it.length * 4.4f }

        val emptyData = FarmPdfReportData(
            farmName = "Nông trại Trống",
            farmAddress = "",
            ownerName = "An",
            exportedDate = "28/12/2026",
            plotCount = 0,
            totalHarvestGrams = 0L,
            totalRevenueVnd = 0L,
            totalExpenseVnd = 0L,
            inventory = emptyList(),
            logs = emptyList()
        )
        val emptyPages = FarmPdfExporter.buildPages(emptyData, measureTitle, measureDetail)
        assertEquals(1, emptyPages.size)
        assertTrue(emptyPages.first().isFirstPage)
        assertTrue(emptyPages.first().blocks.any { it is FarmPdfExporter.PdfBlock.EmptyLogs })

        val richLogs = List(45) { idx ->
            FarmLog(
                title = "Hoạt động chăm sóc số ${idx + 1} - Kiểm tra sức khỏe cây trồng và độ ẩm đất",
                detail = "Vườn sau nhà • Rau cải • Ghi chú chi tiết đợt ${idx + 1} để kiểm tra xuống dòng tự động trong bảng PDF.",
                date = "28/12/2026",
                kind = idx % 5,
                amount = when (idx % 5) {
                    0 -> 25
                    1 -> 500_000
                    2 -> 120_000
                    else -> 0
                }
            )
        }
        val richData = FarmPdfReportData(
            farmName = "Nông trại Xanh Đà Lạt",
            farmAddress = "Phường 12, TP. Đà Lạt, Lâm Đồng",
            ownerName = "Nguyễn Văn An",
            exportedDate = "28/12/2026",
            plotCount = 4,
            totalHarvestGrams = 185_500L,
            totalRevenueVnd = 4_850_000L,
            totalExpenseVnd = 1_620_000L,
            inventory = listOf(
                FarmPdfInventoryItem("Rau cải", 35),
                FarmPdfInventoryItem("Cà chua", 8),
                FarmPdfInventoryItem("Ớt", 0)
            ),
            logs = richLogs
        )
        val pages = FarmPdfExporter.buildPages(richData, measureTitle, measureDetail)
        assertTrue(pages.size >= 3)
        assertTrue(pages.first().isFirstPage)
        assertFalse(pages.last().isFirstPage)
        pages.drop(1).forEach { continuation ->
            assertTrue(continuation.blocks.first() is FarmPdfExporter.PdfBlock.LogsHeader)
        }
        val renderedLogCount = pages.sumOf { page ->
            page.blocks.count { it is FarmPdfExporter.PdfBlock.LogRow }
        }
        assertEquals(45, renderedLogCount)
    }
}
