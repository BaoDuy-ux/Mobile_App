package com.example.agriculture_management.data.repository

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// Pre-harvest interval (PHI) for sprayed pesticides: after spraying on day S for N days,
// harvesting is blocked on days S..S+N-1 and allowed from S+N.
object IsolationPolicy {
    const val MIN_DAYS = 1
    const val MAX_DAYS = 90
    private val dayFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US)

    data class Window(val sprayDay: LocalDate, val safeFrom: LocalDate) {
        val lastBlockedDay: LocalDate get() = safeFrom.minusDays(1)
        fun formatLastBlocked(): String = lastBlockedDay.format(dayFormat)
    }

    fun validationError(type: String, isolationDays: Int?): String? {
        if (isolationDays == null) return null
        if (type.trim().uppercase() != "SPRAY") {
            return "Thời gian cách ly chỉ áp dụng cho hoạt động Phun thuốc."
        }
        if (isolationDays !in MIN_DAYS..MAX_DAYS) {
            return "Thời gian cách ly phải từ $MIN_DAYS đến $MAX_DAYS ngày."
        }
        return null
    }

    fun window(sprayAt: Long, isolationDays: Int, zone: ZoneId = ZoneId.systemDefault()): Window {
        val sprayDay = Instant.ofEpochMilli(sprayAt).atZone(zone).toLocalDate()
        return Window(sprayDay, sprayDay.plusDays(isolationDays.toLong()))
    }

    // Whole days still blocked at `at` (0 = safe to harvest).
    fun remainingDays(sprayAt: Long, isolationDays: Int, at: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Long {
        val today = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(today, window(sprayAt, isolationDays, zone).safeFrom).coerceAtLeast(0L)
    }

    fun harvestBlockMessage(
        sprayAt: Long,
        isolationDays: Int,
        harvestAt: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): String? {
        val remaining = remainingDays(sprayAt, isolationDays, harvestAt, zone)
        if (remaining <= 0L) return null
        val w = window(sprayAt, isolationDays, zone)
        return "Thuốc còn thời gian cách ly đến hết ngày ${w.formatLastBlocked()} (còn $remaining ngày) — chưa thể thu hoạch."
    }
}
