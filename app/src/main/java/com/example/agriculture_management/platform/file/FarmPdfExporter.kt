package com.example.agriculture_management.platform.file

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.agriculture_management.ui.FarmLog
import com.example.agriculture_management.ui.number
import com.example.agriculture_management.ui.referenceKg
import java.io.OutputStream

data class FarmPdfInventoryItem(
    val name: String,
    val quantityKg: Int
)

data class FarmPdfReportData(
    val farmName: String,
    val farmAddress: String,
    val ownerName: String,
    val exportedDate: String,
    val plotCount: Int,
    val totalHarvestGrams: Long,
    val totalRevenueVnd: Long,
    val totalExpenseVnd: Long,
    val inventory: List<FarmPdfInventoryItem>,
    val logs: List<FarmLog>
)

internal fun wrapText(
    text: String,
    maxWidthPx: Float,
    measureWidth: (String) -> Float,
    maxLines: Int = 3
): List<String> {
    val clean = text.replace('\r', ' ').replace('\n', ' ').trim()
    if (clean.isEmpty() || maxLines <= 0) return emptyList()
    if (maxWidthPx <= 0f) return listOf(clean)

    val result = mutableListOf<String>()
    val words = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
    var current = ""

    fun truncateWithEllipsis(value: String): String {
        val ellipsis = "…"
        if (measureWidth(value + ellipsis) <= maxWidthPx) return value + ellipsis
        var end = value.length
        while (end > 0 && measureWidth(value.substring(0, end) + ellipsis) > maxWidthPx) {
            end--
        }
        return if (end > 0) value.substring(0, end).trimEnd() + ellipsis else ellipsis
    }

    fun splitLongWord(word: String): List<String> {
        val parts = mutableListOf<String>()
        var start = 0
        while (start < word.length) {
            var end = start + 1
            while (end <= word.length && measureWidth(word.substring(start, end)) <= maxWidthPx) {
                end++
            }
            val safeEnd = (end - 1).coerceAtLeast(start + 1)
            parts += word.substring(start, safeEnd)
            start = safeEnd
        }
        return parts
    }

    var idx = 0
    while (idx < words.size) {
        val word = words[idx]
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (measureWidth(candidate) <= maxWidthPx) {
            current = candidate
            idx++
            continue
        }
        if (current.isNotEmpty()) {
            result += current
            current = ""
            if (result.size == maxLines - 1) {
                val rest = words.subList(idx, words.size).joinToString(" ")
                result += if (measureWidth(rest) <= maxWidthPx) rest else truncateWithEllipsis(rest)
                return result
            }
            continue
        }
        val chunks = splitLongWord(word)
        for ((cIdx, chunk) in chunks.withIndex()) {
            if (result.size == maxLines - 1) {
                val remaining = (chunks.subList(cIdx, chunks.size).joinToString("") +
                    if (idx + 1 < words.size) " " + words.subList(idx + 1, words.size).joinToString(" ") else "").trim()
                result += if (measureWidth(remaining) <= maxWidthPx) remaining else truncateWithEllipsis(remaining)
                return result
            }
            result += chunk
        }
        idx++
    }
    if (current.isNotEmpty()) {
        if (result.size < maxLines) result += current
        else result[result.lastIndex] = truncateWithEllipsis("${result.last()} $current")
    }
    return result
}

object FarmPdfExporter {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_X * 2f // 523f
    private const val FOOTER_Y = 804f
    private const val BODY_BOTTOM_Y = 788f
    private const val TOP_MARGIN_Y = 34f
    private const val LOW_STOCK_THRESHOLD_KG = 10

    // Brand palette
    private val BRAND_DARK = Color.rgb(46, 90, 39)      // #2E5A27
    private val BRAND_LIGHT = Color.rgb(122, 178, 86)   // #7AB256
    private val SURFACE_SOFT = Color.rgb(242, 247, 240) // #F2F7F0
    private val ZEBRA_ALT = Color.rgb(247, 250, 246)    // #F7FAF6
    private val BORDER = Color.rgb(214, 224, 210)       // #D6E0D2
    private val TEXT_DARK = Color.rgb(31, 44, 29)       // #1F2C1D
    private val TEXT_MUTED = Color.rgb(100, 115, 97)    // #647361
    private val COLOR_GREEN = Color.rgb(46, 125, 50)    // #2E7D32
    private val COLOR_BLUE = Color.rgb(21, 101, 192)    // #1565C0
    private val COLOR_RED = Color.rgb(198, 40, 40)      // #C62828
    private val COLOR_TEAL = Color.rgb(0, 121, 107)     // #00796B
    private val COLOR_VIOLET = Color.rgb(103, 80, 164)  // #6750A4
    private val COLOR_GRAY = Color.rgb(107, 114, 128)   // #6B7280

    internal sealed interface PdfBlock {
        val height: Float
        data object MetaStrip : PdfBlock { override val height = 24f }
        data object InventoryTitle : PdfBlock { override val height = 26f }
        data object InventoryHeader : PdfBlock { override val height = 22f }
        data class InventoryRow(val item: FarmPdfInventoryItem, val zebra: Boolean) : PdfBlock {
            override val height = 22f
        }
        data object SectionGap : PdfBlock { override val height = 14f }
        data class LogsTitle(val totalCount: Int) : PdfBlock { override val height = 26f }
        data object LogsHeader : PdfBlock { override val height = 24f }
        data object EmptyLogs : PdfBlock { override val height = 40f }
        data class LogRow(
            val log: FarmLog,
            val titleLines: List<String>,
            val detailLines: List<String>,
            val zebra: Boolean,
            override val height: Float
        ) : PdfBlock
    }

    internal data class PagePlan(
        val isFirstPage: Boolean,
        val blocks: List<PdfBlock>
    )

    internal fun buildPages(
        data: FarmPdfReportData,
        measureTitle: (String) -> Float,
        measureDetail: (String) -> Float
    ): List<PagePlan> {
        val logDetailWidth = 273f - 14f // padding left/right
        val blocks = mutableListOf<PdfBlock>()
        blocks += PdfBlock.MetaStrip

        if (data.inventory.isNotEmpty()) {
            blocks += PdfBlock.SectionGap
            blocks += PdfBlock.InventoryTitle
            blocks += PdfBlock.InventoryHeader
            data.inventory.forEachIndexed { idx, item ->
                blocks += PdfBlock.InventoryRow(item, zebra = idx % 2 == 1)
            }
        }

        blocks += PdfBlock.SectionGap
        blocks += PdfBlock.LogsTitle(data.logs.size)
        blocks += PdfBlock.LogsHeader
        if (data.logs.isEmpty()) {
            blocks += PdfBlock.EmptyLogs
        } else {
            data.logs.forEachIndexed { idx, log ->
                val tLines = wrapText(log.title, logDetailWidth, measureTitle, maxLines = 2)
                val dLines = if (log.detail.isNotBlank()) {
                    wrapText(log.detail, logDetailWidth, measureDetail, maxLines = 3)
                } else emptyList()
                val textHeight = tLines.size * 12f + (if (dLines.isNotEmpty()) dLines.size * 10.5f + 2f else 0f)
                val rowHeight = maxOf(30f, textHeight + 12f)
                blocks += PdfBlock.LogRow(log, tLines, dLines, zebra = idx % 2 == 1, height = rowHeight)
            }
        }

        // Paginate deterministically so every page footer shows exact "Trang X / Y".
        val pages = mutableListOf<PagePlan>()
        var currentBlocks = mutableListOf<PdfBlock>()
        var isFirst = true
        var y = firstPageBodyStartY()
        var insideLogs = false
        var insideInventory = false

        fun flushPage(repeatLogsHeader: Boolean = false, repeatInventoryHeader: Boolean = false) {
            if (currentBlocks.isNotEmpty()) {
                pages += PagePlan(isFirstPage = isFirst, blocks = currentBlocks)
            }
            isFirst = false
            currentBlocks = mutableListOf()
            y = continuationBodyStartY()
            if (repeatInventoryHeader) {
                currentBlocks += PdfBlock.InventoryHeader
                y += PdfBlock.InventoryHeader.height
            } else if (repeatLogsHeader) {
                currentBlocks += PdfBlock.LogsHeader
                y += PdfBlock.LogsHeader.height
            }
        }

        for (block in blocks) {
            if (block is PdfBlock.SectionGap && currentBlocks.isEmpty()) continue
            val isHeaderPair = block is PdfBlock.InventoryTitle || block is PdfBlock.LogsTitle
            val neededHeight = if (isHeaderPair) block.height + 46f else block.height
            if (y + neededHeight > BODY_BOTTOM_Y && currentBlocks.isNotEmpty()) {
                flushPage(
                    repeatLogsHeader = insideLogs && block is PdfBlock.LogRow,
                    repeatInventoryHeader = insideInventory && block is PdfBlock.InventoryRow
                )
            }
            when (block) {
                is PdfBlock.InventoryTitle -> { insideInventory = true; insideLogs = false }
                is PdfBlock.LogsTitle -> { insideInventory = false; insideLogs = true }
                is PdfBlock.SectionGap -> { insideInventory = false; insideLogs = false }
                else -> {}
            }
            currentBlocks += block
            y += block.height
        }
        if (currentBlocks.isNotEmpty()) {
            pages += PagePlan(isFirstPage = isFirst, blocks = currentBlocks)
        }
        return pages
    }

    fun writeReportPdf(data: FarmPdfReportData, outputStream: OutputStream) {
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = TEXT_DARK
        }
        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8.2f
            color = TEXT_MUTED
        }
        val pages = buildPages(data, titlePaint::measureText, detailPaint::measureText)
        val totalPages = pages.size.coerceAtLeast(1)
        val document = PdfDocument()
        try {
            pages.forEachIndexed { pageIndex, plan ->
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex + 1).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas
                var cursorY = if (plan.isFirstPage) {
                    drawFirstPageHeader(canvas, data)
                } else {
                    drawContinuationHeader(canvas, data)
                }
                plan.blocks.forEach { block ->
                    cursorY = drawBlock(canvas, block, cursorY, data)
                }
                drawFooter(canvas, pageIndex + 1, totalPages)
                document.finishPage(page)
            }
            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }

    private fun firstPageBodyStartY(): Float = TOP_MARGIN_Y + 86f + 12f + 58f + 8f

    private fun continuationBodyStartY(): Float = TOP_MARGIN_Y + 34f + 12f

    private fun drawFirstPageHeader(canvas: Canvas, data: FarmPdfReportData): Float {
        val bannerRect = RectF(MARGIN_X, TOP_MARGIN_Y, PAGE_WIDTH - MARGIN_X, TOP_MARGIN_Y + 86f)
        val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BRAND_DARK }
        canvas.drawRoundRect(bannerRect, 12f, 12f, bannerPaint)

        // Decorative light green accent bar on left edge
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BRAND_LIGHT }
        canvas.drawRoundRect(
            RectF(MARGIN_X + 14f, TOP_MARGIN_Y + 18f, MARGIN_X + 54f, TOP_MARGIN_Y + 58f),
            10f, 10f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(46, 255, 255, 255) }
        )
        // Simple vector leaf icon inside badge
        val leafPath = Path().apply {
            val lx = MARGIN_X + 34f
            val ly = TOP_MARGIN_Y + 46f
            moveTo(lx - 2f, ly)
            cubicTo(lx - 14f, ly - 8f, lx - 10f, ly - 22f, lx + 8f, ly - 20f)
            cubicTo(lx + 12f, ly - 6f, lx + 4f, ly + 2f, lx - 2f, ly)
            close()
        }
        canvas.drawPath(leafPath, accentPaint)
        canvas.drawLine(
            MARGIN_X + 31f, TOP_MARGIN_Y + 48f,
            MARGIN_X + 41f, TOP_MARGIN_Y + 29f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BRAND_DARK; strokeWidth = 1.6f }
        )

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 236, 211)
            textSize = 9.5f
        }
        val metaRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(225, 240, 219)
            textSize = 8.4f
            textAlign = Paint.Align.RIGHT
        }

        val farmLabel = data.farmName.trim().ifBlank { "Nông trại của tôi" }
        canvas.drawText("BÁO CÁO & NHẬT KÝ NÔNG TRẠI", MARGIN_X + 66f, TOP_MARGIN_Y + 34f, titlePaint)
        canvas.drawText("Nông Sản Xanh · $farmLabel", MARGIN_X + 66f, TOP_MARGIN_Y + 52f, subtitlePaint)
        if (data.farmAddress.isNotBlank()) {
            val addr = wrapText(data.farmAddress, 250f, subtitlePaint::measureText, maxLines = 1).firstOrNull().orEmpty()
            canvas.drawText(addr, MARGIN_X + 66f, TOP_MARGIN_Y + 67f, subtitlePaint)
        }

        val rightX = PAGE_WIDTH - MARGIN_X - 14f
        canvas.drawText("Ngày xuất: ${data.exportedDate}", rightX, TOP_MARGIN_Y + 32f, metaRightPaint)
        val owner = data.ownerName.trim().ifBlank { "Chủ nông trại" }
        canvas.drawText("Người lập: ${owner.take(24)}", rightX, TOP_MARGIN_Y + 47f, metaRightPaint)
        canvas.drawText("Số thửa: ${number(data.plotCount)}", rightX, TOP_MARGIN_Y + 62f, metaRightPaint)

        // 4 KPI Summary Cards
        val kpiTop = TOP_MARGIN_Y + 86f + 12f
        val gap = 8f
        val cardWidth = (CONTENT_WIDTH - gap * 3f) / 4f
        val cardHeight = 58f
        val profit = data.totalRevenueVnd - data.totalExpenseVnd

        val kpis = listOf(
            Triple("SẢN LƯỢNG", referenceKg(data.totalHarvestGrams), COLOR_GREEN),
            Triple("DOANH THU", "${number(data.totalRevenueVnd)} đ", COLOR_BLUE),
            Triple("CHI PHÍ", "${number(data.totalExpenseVnd)} đ", COLOR_RED),
            Triple("LỢI NHUẬN", "${if (profit > 0) "+" else ""}${number(profit)} đ", if (profit >= 0L) COLOR_GREEN else COLOR_RED)
        )

        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SURFACE_SOFT }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_MUTED
            textSize = 7.4f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        kpis.forEachIndexed { i, (label, value, accent) ->
            val left = MARGIN_X + i * (cardWidth + gap)
            val rect = RectF(left, kpiTop, left + cardWidth, kpiTop + cardHeight)
            canvas.drawRoundRect(rect, 8f, 8f, cardBg)
            canvas.drawRoundRect(rect, 8f, 8f, cardBorder)
            // Colored top bar inside KPI card
            canvas.drawRoundRect(
                RectF(left + 10f, kpiTop + 8f, left + 34f, kpiTop + 11.5f),
                2f, 2f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
            )
            canvas.drawText(label, left + 10f, kpiTop + 26f, kpiLabelPaint)
            kpiValuePaint.color = accent
            kpiValuePaint.textSize = if (kpiValuePaint.measureText(value) > cardWidth - 18f) 10f else 12f
            canvas.drawText(value, left + 10f, kpiTop + 44f, kpiValuePaint)
        }

        return kpiTop + cardHeight + 8f
    }

    private fun drawContinuationHeader(canvas: Canvas, data: FarmPdfReportData): Float {
        val barRect = RectF(MARGIN_X, TOP_MARGIN_Y, PAGE_WIDTH - MARGIN_X, TOP_MARGIN_Y + 34f)
        canvas.drawRoundRect(barRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BRAND_DARK })
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 236, 211)
            textSize = 8.4f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("NÔNG SẢN XANH — BÁO CÁO & NHẬT KÝ (TIẾP THEO)", MARGIN_X + 12f, TOP_MARGIN_Y + 21f, titlePaint)
        canvas.drawText("Ngày xuất: ${data.exportedDate}", PAGE_WIDTH - MARGIN_X - 12f, TOP_MARGIN_Y + 21f, rightPaint)
        return TOP_MARGIN_Y + 34f + 12f
    }

    private fun drawBlock(canvas: Canvas, block: PdfBlock, startY: Float, data: FarmPdfReportData): Float {
        when (block) {
            is PdfBlock.MetaStrip -> {
                val totalStockKg = data.inventory.sumOf { it.quantityKg.toLong() }
                val lowCount = data.inventory.count { it.quantityKg in 1..LOW_STOCK_THRESHOLD_KG }
                val lowSuffix = if (lowCount > 0) "  ·  Sắp hết: $lowCount loại" else ""
                val text = "Thửa đất: ${number(data.plotCount)}  ·  Tồn kho: ${number(totalStockKg)} kg  ·  Nhật ký: ${number(data.logs.size)} bản ghi$lowSuffix"
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textSize = 8.5f }
                canvas.drawText(text, MARGIN_X + 2f, startY + 14f, paint)
            }
            is PdfBlock.SectionGap -> Unit
            is PdfBlock.InventoryTitle -> {
                drawSectionHeading(canvas, "TỒN KHO NÔNG SẢN HIỆN TẠI (${data.inventory.size})", startY)
            }
            is PdfBlock.InventoryHeader -> {
                canvas.drawRect(MARGIN_X, startY, PAGE_WIDTH - MARGIN_X, startY + block.height, Paint().apply { color = BRAND_DARK })
                val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 8.6f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                canvas.drawText("Nông sản", MARGIN_X + 10f, startY + 14.5f, hp)
                hp.textAlign = Paint.Align.RIGHT
                canvas.drawText("Tồn kho (kg)", MARGIN_X + 380f, startY + 14.5f, hp)
                hp.textAlign = Paint.Align.CENTER
                canvas.drawText("Trạng thái", PAGE_WIDTH - MARGIN_X - 58f, startY + 14.5f, hp)
            }
            is PdfBlock.InventoryRow -> {
                val bg = if (block.zebra) ZEBRA_ALT else Color.WHITE
                canvas.drawRect(MARGIN_X, startY, PAGE_WIDTH - MARGIN_X, startY + block.height, Paint().apply { color = bg })
                canvas.drawLine(MARGIN_X, startY + block.height, PAGE_WIDTH - MARGIN_X, startY + block.height,
                    Paint().apply { color = BORDER; strokeWidth = 0.6f })

                val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_DARK; textSize = 9f }
                val qtyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = TEXT_DARK; textSize = 9f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.RIGHT
                }
                canvas.drawText(block.item.name.take(40), MARGIN_X + 10f, startY + 14.5f, namePaint)
                canvas.drawText("${number(block.item.quantityKg)} kg", MARGIN_X + 380f, startY + 14.5f, qtyPaint)

                val (statusLabel, statusColor) = when {
                    block.item.quantityKg <= 0 -> "Hết hàng" to COLOR_GRAY
                    block.item.quantityKg <= LOW_STOCK_THRESHOLD_KG -> "Sắp hết" to COLOR_RED
                    else -> "Còn hàng" to COLOR_GREEN
                }
                drawPill(canvas, PAGE_WIDTH - MARGIN_X - 58f, startY + block.height / 2f, 76f, 15f, statusLabel, statusColor)
            }
            is PdfBlock.LogsTitle -> {
                drawSectionHeading(canvas, "CHI TIẾT NHẬT KÝ HOẠT ĐỘNG (${block.totalCount})", startY)
            }
            is PdfBlock.LogsHeader -> {
                canvas.drawRect(MARGIN_X, startY, PAGE_WIDTH - MARGIN_X, startY + block.height, Paint().apply { color = BRAND_DARK })
                val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 8.6f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                canvas.drawText("Ngày", MARGIN_X + 8f, startY + 15.5f, hp)
                canvas.drawText("Phân loại", MARGIN_X + 76f, startY + 15.5f, hp)
                canvas.drawText("Nội dung & Chi tiết", MARGIN_X + 154f, startY + 15.5f, hp)
                hp.textAlign = Paint.Align.RIGHT
                canvas.drawText("Giá trị", PAGE_WIDTH - MARGIN_X - 8f, startY + 15.5f, hp)
            }
            is PdfBlock.EmptyLogs -> {
                canvas.drawRect(MARGIN_X, startY, PAGE_WIDTH - MARGIN_X, startY + block.height, Paint().apply { color = Color.WHITE })
                canvas.drawLine(MARGIN_X, startY + block.height, PAGE_WIDTH - MARGIN_X, startY + block.height,
                    Paint().apply { color = BORDER; strokeWidth = 0.6f })
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textSize = 9.5f; textAlign = Paint.Align.CENTER }
                canvas.drawText("Chưa có hoạt động nào được ghi nhận.", PAGE_WIDTH / 2f, startY + 24f, p)
            }
            is PdfBlock.LogRow -> {
                val bg = if (block.zebra) ZEBRA_ALT else Color.WHITE
                canvas.drawRect(MARGIN_X, startY, PAGE_WIDTH - MARGIN_X, startY + block.height, Paint().apply { color = bg })
                canvas.drawLine(MARGIN_X, startY + block.height, PAGE_WIDTH - MARGIN_X, startY + block.height,
                    Paint().apply { color = BORDER; strokeWidth = 0.6f })

                val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textSize = 8.3f }
                canvas.drawText(block.log.date, MARGIN_X + 8f, startY + 16f, datePaint)

                val (catLabel, catColor) = categoryMeta(block.log.kind)
                drawPill(canvas, MARGIN_X + 108f, startY + 14.5f, 66f, 15f, catLabel, catColor)

                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = TEXT_DARK
                    textSize = 9.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = TEXT_MUTED
                    textSize = 8.2f
                }
                var ty = startY + 14.5f
                block.titleLines.forEach { line ->
                    canvas.drawText(line, MARGIN_X + 154f, ty, titlePaint)
                    ty += 12f
                }
                if (block.detailLines.isNotEmpty()) {
                    ty += 1.5f
                    block.detailLines.forEach { line ->
                        canvas.drawText(line, MARGIN_X + 154f, ty, detailPaint)
                        ty += 10.5f
                    }
                }

                val valueText = formatLogAmount(block.log)
                val valueColor = when (block.log.kind) {
                    0, 1 -> COLOR_GREEN
                    2 -> COLOR_RED
                    else -> TEXT_MUTED
                }
                val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = valueColor
                    textSize = 9f
                    typeface = Typeface.create(Typeface.DEFAULT, if (block.log.amount > 0) Typeface.BOLD else Typeface.NORMAL)
                    textAlign = Paint.Align.RIGHT
                }
                canvas.drawText(valueText, PAGE_WIDTH - MARGIN_X - 8f, startY + 16f, valuePaint)
            }
        }
        return startY + block.height
    }

    private fun drawSectionHeading(canvas: Canvas, title: String, startY: Float) {
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BRAND_LIGHT }
        canvas.drawRoundRect(RectF(MARGIN_X, startY + 6f, MARGIN_X + 3.5f, startY + 19f), 2f, 2f, barPaint)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BRAND_DARK
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(title, MARGIN_X + 9f, startY + 16.5f, p)
    }

    private fun drawPill(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        width: Float,
        height: Float,
        label: String,
        color: Int
    ) {
        val rect = RectF(centerX - width / 2f, centerY - height / 2f, centerX + width / 2f, centerY + height / 2f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.argb(28, Color.red(color), Color.green(color), Color.blue(color))
        }
        canvas.drawRoundRect(rect, height / 2f, height / 2f, bgPaint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = 7.4f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fm = textPaint.fontMetrics
        canvas.drawText(label, centerX, centerY - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int, totalPages: Int) {
        val lineY = FOOTER_Y - 10f
        canvas.drawLine(MARGIN_X, lineY, PAGE_WIDTH - MARGIN_X, lineY, Paint().apply { color = BORDER; strokeWidth = 0.7f })
        val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT_MUTED; textSize = 8f }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_MUTED
            textSize = 8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Nông Sản Xanh · Báo cáo xuất từ ứng dụng quản lý nông trại", MARGIN_X, FOOTER_Y + 4f, leftPaint)
        canvas.drawText("Trang $pageNumber / $totalPages", PAGE_WIDTH - MARGIN_X, FOOTER_Y + 4f, rightPaint)
    }

    private fun categoryMeta(kind: Int): Pair<String, Int> = when (kind) {
        0 -> "Thu hoạch" to COLOR_GREEN
        1 -> "Bán hàng" to COLOR_BLUE
        2 -> "Chi phí" to COLOR_RED
        4 -> "Phun thuốc" to COLOR_VIOLET
        else -> "Chăm sóc" to COLOR_TEAL
    }

    private fun formatLogAmount(log: FarmLog): String = when {
        log.amount <= 0 -> "—"
        log.kind == 0 -> "+${number(log.amount)} kg"
        log.kind == 1 -> "+${number(log.amount)} đ"
        log.kind == 2 -> "-${number(log.amount)} đ"
        else -> number(log.amount)
    }
}
