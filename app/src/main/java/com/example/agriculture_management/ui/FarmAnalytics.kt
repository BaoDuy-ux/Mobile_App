package com.example.agriculture_management.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class PlantingProgress(
    val percent: Int,
    val daysRemaining: Int,
    val plantedDisplay: String,
    val harvestDisplay: String
)

private val analyticsViDate = DateTimeFormatter.ofPattern("dd/MM/yyyy")

fun computePlantingProgress(
    plantedOnIso: String,
    expectedHarvestOnIso: String,
    today: LocalDate = LocalDate.now()
): PlantingProgress {
    val start = runCatching { LocalDate.parse(plantedOnIso) }.getOrNull()
    val end = runCatching { LocalDate.parse(expectedHarvestOnIso) }.getOrNull()
    if (start == null || end == null) {
        return PlantingProgress(
            percent = 0,
            daysRemaining = 0,
            plantedDisplay = plantedOnIso,
            harvestDisplay = expectedHarvestOnIso
        )
    }
    val totalDays = ChronoUnit.DAYS.between(start, end).coerceAtLeast(1L)
    val elapsedDays = ChronoUnit.DAYS.between(start, today).coerceIn(0L, totalDays)
    val remaining = ChronoUnit.DAYS.between(today, end).coerceAtLeast(0L).toInt()
    val percent = ((elapsedDays.toDouble() / totalDays.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    return PlantingProgress(
        percent = percent,
        daysRemaining = remaining,
        plantedDisplay = start.format(analyticsViDate),
        harvestDisplay = end.format(analyticsViDate)
    )
}

fun computeGrowthPercent(current: Long, previous: Long): Int? {
    if (current == 0L && previous == 0L) return null
    if (previous <= 0L) return if (current > 0L) 100 else null
    return (((current - previous).toDouble() / previous.toDouble()) * 100.0).roundToInt()
}

fun vietnameseGreeting(hourOfDay: Int): String = when (hourOfDay) {
    in 5..11 -> "Chào buổi sáng"
    in 12..17 -> "Chào buổi chiều"
    else -> "Chào buổi tối"
}

fun vietnameseFullDate(date: LocalDate = LocalDate.now()): String {
    val dayName = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "Thứ Hai"
        DayOfWeek.TUESDAY -> "Thứ Ba"
        DayOfWeek.WEDNESDAY -> "Thứ Tư"
        DayOfWeek.THURSDAY -> "Thứ Năm"
        DayOfWeek.FRIDAY -> "Thứ Sáu"
        DayOfWeek.SATURDAY -> "Thứ Bảy"
        DayOfWeek.SUNDAY -> "Chủ Nhật"
    }
    return "$dayName, ${date.format(analyticsViDate)}"
}

fun formatCompactVndAxis(value: Long): String = when {
    value >= 1_000_000L -> {
        val m = value / 1_000_000.0
        if (value % 1_000_000L == 0L) "${value / 1_000_000L}M"
        else String.format(Locale.US, "%.1fM", m)
    }
    value >= 1_000L -> "${value / 1_000L}K"
    else -> value.toString()
}

fun buildReportInsight(
    currentHarvestKg: Long,
    prevHarvestKg: Long,
    currentRevenueVnd: Long,
    currentExpenseVnd: Long
): String {
    val harvestDelta = computeGrowthPercent(currentHarvestKg, prevHarvestKg)
    return when {
        harvestDelta != null && harvestDelta > 0 ->
            "Sản lượng kỳ này tăng $harvestDelta% so với kỳ trước. Tiếp tục phát huy nhé!"
        harvestDelta != null && harvestDelta < 0 ->
            "Sản lượng kỳ này giảm ${abs(harvestDelta)}% so với kỳ trước. Kiểm tra lịch chăm sóc các vụ đang trồng."
        currentRevenueVnd > currentExpenseVnd && currentRevenueVnd > 0L ->
            "Lợi nhuận ròng đạt ${number(currentRevenueVnd - currentExpenseVnd)} đ. Hiệu quả sản xuất đang rất tích cực!"
        currentHarvestKg > 0L ->
            "Đã thu hoạch tổng cộng ${number(currentHarvestKg)} kg nông sản. Ghi nhận thêm bán hàng để theo dõi lợi nhuận."
        else ->
            "Bắt đầu ghi thu hoạch, bán hàng và chi phí để xem phân tích xu hướng sản xuất."
    }
}

@Composable
fun CircularProgressRing(
    percent: Int,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    strokeWidth: Dp = 6.dp,
    activeColor: Color = Forest,
    trackColor: Color = Color(0xFFE7EDE1),
    labelSizeSp: Int = 13
) {
    val clamped = percent.coerceIn(0, 100)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (clamped > 0) {
                drawArc(
                    color = activeColor,
                    startAngle = -90f,
                    sweepAngle = 360f * (clamped / 100f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            "$clamped%",
            fontSize = labelSizeSp.sp,
            fontWeight = FontWeight.Bold,
            color = Ink
        )
    }
}
