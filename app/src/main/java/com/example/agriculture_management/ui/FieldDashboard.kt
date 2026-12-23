package com.example.agriculture_management.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agriculture_management.R
import com.example.agriculture_management.data.local.entity.FieldSurveyEntity
import com.example.agriculture_management.domain.model.PlantingSummary
import kotlin.math.roundToInt

@Composable
internal fun FieldWelcome(next: () -> Unit, toggleAppearance: () -> Unit) {
    val colors = FarmColors
    Box(Modifier.fillMaxSize().background(colors.background)) {
        ReferenceArt(R.drawable.reference_land_three, Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color(0x6A061909), .43f to Color(0x44102A11), 1f to Color(0xFF06190E)
        )))
        Box(Modifier.align(Alignment.TopEnd).padding(17.dp)) { FarmAppearanceButton(colors.dark, toggleAppearance) }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 23.dp, vertical = 26.dp)) {
            Text("Nông Sản Xanh", color = Color.White, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
            Text("Theo dõi sức khỏe và mùa vụ của từng thửa đất.", color = Color(0xFFD7EDCC), fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp, bottom = 20.dp))
            Button(onClick = next, modifier = Modifier.fillMaxWidth().height(52.dp), shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color(0xFF102710))) {
                Text("Bắt đầu", fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(9.dp))
                Icon(Icons.Outlined.ChevronRight, null)
            }
        }
    }
}

@Composable
internal fun FieldOverview(
    lands: List<Land>,
    plantings: List<PlantingSummary>,
    surveys: List<FieldSurveyEntity>,
    allLands: () -> Unit,
    detail: (String) -> Unit
) {
    val colors = FarmColors
    val active = plantings.filter { it.status == "ACTIVE" }.groupBy { it.plotId }
    val latest = surveys.groupBy { it.plotId }.mapValues { (_, visits) -> visits.first() }
    val activeSurvey = latest.filterKeys { it in active }
    val health = activeSurvey.values.mapNotNull { it.health() }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
    val estimates = activeSurvey.values.mapNotNull { it.estimatedKg }
    val area = lands.sumOf { it.area.toLong() }
    val cropCount = active.values.flatten().distinctBy { it.cropId }.size
    val labels = listOf("Tổng diện tích", "Cây đang trồng", "Sức khỏe cây", "Sản lượng dự kiến")
    val metrics = listOf("${number(area)} m²", number(cropCount), health?.let { "$it%" } ?: "—",
        if (estimates.isEmpty()) "—" else "${number(estimates.sum())} kg")
    val details = listOf(
        "${lands.size} thửa đất",
        "${active.size} thửa đang trồng",
        health?.let { "${activeSurvey.size}/${active.size} thửa có khảo sát" } ?: "Chưa có khảo sát",
        if (estimates.isEmpty()) "Thêm dự kiến khi khảo sát" else "${estimates.size} thửa có dự kiến"
    )
    val icons = listOf(Icons.Outlined.Landscape, Icons.Outlined.Spa, Icons.Outlined.MonitorHeart, Icons.Outlined.TrendingUp)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Tổng quan nông trại", Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        TextButton(onClick = allLands) { Text("Xem tất cả") }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (0..3).chunked(2).forEach { indexes ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                indexes.forEach { index ->
                    ReferenceCard(Modifier.weight(1f), onClick = allLands) {
                        Box(Modifier.fillMaxWidth().padding(10.dp)) {
                            ReferenceIcon(icons[index], colors.accent, Modifier.align(Alignment.TopEnd))
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(labels[index], Modifier.padding(end = 39.dp), fontSize = 10.sp, color = colors.muted)
                                Text(metrics[index], fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.text)
                                Text(details[index], fontSize = 10.sp, color = colors.accent)
                            }
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Thửa đang trồng", Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        TextButton(onClick = allLands) { Text("Xem tất cả") }
    }
    val visible = lands.filter { it.id in active }.sortedByDescending { it.area }.take(4)
    if (visible.isEmpty()) Text("Chưa có thửa nào đang trồng.", color = colors.muted, fontSize = 12.sp)
    visible.forEachIndexed { index, land ->
        ReferenceCard(Modifier.fillMaxWidth(), onClick = { detail(land.id) }) {
            Row(Modifier.padding(7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(Modifier.size(95.dp).clip(RoundedCornerShape(12.dp))) {
                    FieldPhoto(land, Modifier.fillMaxSize(), index)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(land.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = colors.text)
                    Text(active[land.id].orEmpty().distinctBy { it.cropId }.joinToString(", ") { it.cropName }, fontSize = 11.sp, color = colors.muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("${number(land.area)} m²", fontSize = 11.sp, color = colors.text)
                        Text(
                            latest[land.id]?.health()?.let { "$it% · ${healthLabel(it)}" } ?: "Chưa khảo sát",
                            fontSize = 11.sp, color = colors.accent
                        )
                    }
                }
                Icon(Icons.Outlined.ChevronRight, null, tint = colors.accent, modifier = Modifier.size(16.dp))
            }
        }
    }
}
