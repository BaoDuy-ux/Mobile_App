package com.example.agriculture_management.data.repository

data class ZoneGrid(val rows: Int, val cols: Int) {
    val cells: Int get() = rows * cols
}

data class CropAreaShare(val cropId: String, val areaM2x100: Long)

/**
 * Ràng buộc kích thước tối thiểu cho thửa đất, khu chia lưới (khảo sát / gán cây) và quy tắc tự phân vùng.
 * Thửa đất và mỗi khu đều phải từ [MIN_PLOT_AREA_M2]/[MIN_ZONE_AREA_M2] m² trở lên để tránh vùng 1–2 m² vô nghĩa.
 */
object FarmZoningPolicy {
    const val MIN_PLOT_AREA_M2 = 4L
    const val MIN_ZONE_AREA_M2 = 4L
    const val MIN_GRID_SIDE = 2
    const val MAX_GRID_SIDE = 6
    const val MAX_SPLIT_PARTS = 12
    val SUPPORTED_GRID_RANGE = MIN_GRID_SIDE..MAX_GRID_SIDE

    fun minSplitSourceAreaM2(): Long = MIN_PLOT_AREA_M2 * 2

    fun maxZones(plotAreaM2: Long): Int {
        val byArea = (plotAreaM2.coerceAtLeast(0L) / MIN_ZONE_AREA_M2).coerceAtMost((MAX_GRID_SIDE * MAX_GRID_SIDE).toLong())
        return byArea.toInt()
    }

    fun gridError(plotAreaM2: Long, rows: Int, cols: Int): String? {
        if (rows !in SUPPORTED_GRID_RANGE || cols !in SUPPORTED_GRID_RANGE) {
            return "Lưới phải từ ${MIN_GRID_SIDE}×${MIN_GRID_SIDE} đến $MAX_GRID_SIDE×$MAX_GRID_SIDE ô."
        }
        val zones = rows.toLong() * cols
        if (plotAreaM2 < zones * MIN_ZONE_AREA_M2) {
            val max = maxZones(plotAreaM2)
            return if (max < zones) {
                "Mỗi khu cần tối thiểu $MIN_ZONE_AREA_M2 m² — thửa $plotAreaM2 m² chỉ chia tối đa $max khu (không đủ cho lưới ${rows}×$cols)."
            } else {
                "Mỗi khu cần tối thiểu $MIN_ZONE_AREA_M2 m² — thửa $plotAreaM2 m² không đủ cho lưới ${rows}×$cols."
            }
        }
        return null
    }

    /** Lưới gần vuông nhất, nhiều khu nhất mà mỗi khu vẫn đạt [MIN_ZONE_AREA_M2] m²; null nếu thửa < 4 khu tối thiểu. */
    fun autoGrid(plotAreaM2: Long): ZoneGrid? {
        val limit = maxZones(plotAreaM2)
        if (limit < MIN_GRID_SIDE * MIN_GRID_SIDE) return null
        var best: ZoneGrid? = null
        for (rows in MIN_GRID_SIDE..MAX_GRID_SIDE) {
            for (cols in MIN_GRID_SIDE..MAX_GRID_SIDE) {
                if (rows * cols > limit) continue
                val candidate = ZoneGrid(rows, cols)
                if (best == null || isBetter(candidate, best)) best = candidate
            }
        }
        return best
    }

    private fun isBetter(candidate: ZoneGrid, current: ZoneGrid): Boolean {
        if (candidate.cells != current.cells) return candidate.cells > current.cells
        val candidateDiff = kotlin.math.abs(candidate.rows - candidate.cols)
        val currentDiff = kotlin.math.abs(current.rows - current.cols)
        if (candidateDiff != currentDiff) return candidateDiff < currentDiff
        return candidate.rows < current.rows
    }

    /**
     * Chia các vụ trồng theo diện tích vào lưới rows×cols (phần chưa trồng để trống) bằng phương pháp
     * phần dư lớn nhất, sau đó xếp thành từng dải ô liền nhau theo thứ tự hàng.
     */
    fun planCells(plotAreaM2: Long, rows: Int, cols: Int, shares: List<CropAreaShare>): List<String?> {
        val cellCount = rows * cols
        if (cellCount <= 0 || rows <= 0 || cols <= 0) return emptyList()
        val merged = LinkedHashMap<String, Long>()
        for (share in shares) {
            val cropId = share.cropId.trim()
            if (cropId.isNotEmpty() && share.areaM2x100 > 0L) {
                merged[cropId] = (merged[cropId] ?: 0L) + share.areaM2x100
            }
        }
        val totalShare = merged.values.sum()
        if (merged.isEmpty() || totalShare <= 0L) return List(cellCount) { null }

        val plotX100 = plotAreaM2.coerceAtLeast(0L) * 100L
        val denominator = maxOf(plotX100, totalShare)
        val unplanted = (denominator - totalShare).coerceAtLeast(0L)
        val parties = merged.map { (cropId, share) -> Party(cropId, share) } +
            if (unplanted > 0L) listOf(Party(null, unplanted)) else emptyList()

        val counts = IntArray(parties.size)
        val remainders = LongArray(parties.size)
        var assigned = 0
        for ((index, party) in parties.withIndex()) {
            val exact = cellCount.toLong() * party.share
            counts[index] = (exact / denominator).toInt()
            remainders[index] = exact % denominator
            assigned += counts[index]
        }
        val order = parties.indices.sortedWith(
            compareByDescending<Int> { remainders[it] }
                .thenBy { if (parties[it].cropId == null) 1 else 0 }
                .thenByDescending { parties[it].share }
                .thenBy { it }
        )
        var left = cellCount - assigned
        var cursor = 0
        while (left > 0 && order.isNotEmpty()) {
            counts[order[cursor % order.size]] += 1
            cursor += 1
            left -= 1
        }
        val cells = ArrayList<String?>(cellCount)
        for ((index, party) in parties.withIndex()) {
            repeat(counts[index]) { cells += party.cropId }
        }
        while (cells.size < cellCount) cells += null
        return cells.take(cellCount)
    }

    private data class Party(val cropId: String?, val share: Long)
}
