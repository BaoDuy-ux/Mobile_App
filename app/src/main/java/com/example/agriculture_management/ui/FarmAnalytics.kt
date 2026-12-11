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

@Composable
fun KpiSparkCard(
    title: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    cardTint: Color,
    growthPercent: Int?,
    sparkPoints: List<Float>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(cardTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, title, tint = accentColor, modifier = Modifier.size(19.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val badgeText = when {
                growthPercent == null -> "Ổn định"
                growthPercent >= 0 -> "↑ +$growthPercent%"
                else -> "↓ $growthPercent%"
            }
            val badgeColor = when {
                growthPercent == null -> Muted
                growthPercent >= 0 -> accentColor
                else -> Coral
            }
            Text(
                badgeText,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = badgeColor
            )
            MiniSparkline(
                points = sparkPoints,
                color = accentColor,
                modifier = Modifier.width(44.dp).height(18.dp)
            )
        }
    }
}

@Composable
private fun MiniSparkline(points: List<Float>, color: Color, modifier: Modifier = Modifier) {
    val safePoints = if (points.size >= 2) points else listOf(0.25f, 0.45f, 0.38f, 0.65f, 0.85f)
    Canvas(modifier) {
        val maxV = safePoints.maxOrNull()?.coerceAtLeast(0.01f) ?: 1f
        val minV = safePoints.minOrNull() ?: 0f
        val span = (maxV - minV).coerceAtLeast(0.01f)
        val stepX = size.width / (safePoints.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        safePoints.forEachIndexed { idx, v ->
            val x = idx * stepX
            val normalized = (v - minV) / span
            val y = size.height - (normalized * size.height * 0.82f) - size.height * 0.08f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent))
        )
        drawPath(
            path = linePath,
            color = color,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun HeroFarmBanner(
    tagline: String = "Nông nghiệp tốt hơn\nmỗi ngày, vì một tương lai xanh",
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(114.dp)
            .clip(RoundedCornerShape(20.dp))
    ) {
        FarmArt(Modifier.fillMaxSize())
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFFF6F9F0).copy(alpha = 0.90f),
                            Color(0xFFF6F9F0).copy(alpha = 0.68f),
                            Color.Transparent
                        )
                    )
                )
        )
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                LeafMark(Modifier.size(24.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                tagline,
                color = Ink,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth(0.70f)
            )
        }
    }
}
