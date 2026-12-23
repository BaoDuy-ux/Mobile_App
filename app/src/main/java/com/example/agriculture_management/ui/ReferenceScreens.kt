package com.example.agriculture_management.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agriculture_management.R
import com.example.agriculture_management.data.local.dao.FarmReportSummary
import com.example.agriculture_management.domain.model.PlantingSummary
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

internal val ReferencePaper: Color
    @Composable get() = FarmColors.background
internal val ReferenceGreen: Color
    @Composable get() = FarmColors.accent
internal val ReferenceText: Color
    @Composable get() = FarmColors.text
internal val ReferenceMuted: Color
    @Composable get() = FarmColors.muted
internal val ReferenceLine: Color
    @Composable get() = FarmColors.border
private val ReferenceWhite: Color
    @Composable get() = FarmColors.surface
private val AccentGreen: Color
    @Composable get() = if (FarmColors.dark) Color(0xFFB7EB80) else Color(0xFF418440)
private val AccentGold: Color
    @Composable get() = if (FarmColors.dark) Color(0xFFF4CB79) else Color(0xFFAB6908)
private val AccentPink: Color
    @Composable get() = if (FarmColors.dark) Color(0xFFF4A096) else Color(0xFFB84F54)
private val AccentBlue: Color
    @Composable get() = if (FarmColors.dark) Color(0xFF9BD5F1) else Color(0xFF26699D)
private val ReferenceShape = RoundedCornerShape(16.dp)

@Composable
internal fun ReferencePage(color: Color = Color.Transparent, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(color)
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
internal fun ReferenceTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = ReferenceText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        subtitle?.let { Text(it, color = ReferenceMuted, fontSize = 12.sp) }
    }
}

@Composable
internal fun ReferenceCard(
    modifier: Modifier = Modifier,
    color: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val card = modifier.farmGlass(FarmColors, ReferenceShape, tint = color)
    Column(if (onClick == null) card else card.clickable(onClick = onClick), content = content)
}

@Composable
internal fun ReferenceArt(@DrawableRes resource: Int, modifier: Modifier, fit: ContentScale = ContentScale.Crop) {
    Image(painterResource(resource), null, modifier, contentScale = fit)
}

@Composable
internal fun ReferenceIcon(icon: ImageVector, color: Color, modifier: Modifier = Modifier, description: String? = null) {
    Box(modifier.size(38.dp).clip(CircleShape).background(color.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(22.dp), tint = color)
    }
}

@Composable
internal fun ReferenceChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(CircleShape).background(if (selected) FarmColors.action else ReferenceWhite)
            .clickable(onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 11.sp, color = if (selected) Color.White else ReferenceText, maxLines = 1)
    }
}

internal data class ReferenceMetric(val value: String, val growth: Int? = null, val trend: List<Long> = emptyList())

@Composable
internal fun ReferenceMetrics(
    harvest: ReferenceMetric,
    revenue: ReferenceMetric,
    expense: ReferenceMetric,
    stock: ReferenceMetric,
    tinted: Boolean = false,
    onMetric: ((Int) -> Unit)? = null
) {
    val labels = listOf("Sản lượng", "Doanh thu", "Chi phí", "Tồn kho")
    val metrics = listOf(harvest, revenue, expense, stock)
    val accents = listOf(AccentGreen, AccentGold, AccentPink, AccentBlue)
    val icons = listOf(Icons.Filled.Spa, Icons.Filled.Paid, Icons.Filled.AccountBalanceWallet, Icons.Filled.Inventory2)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in 0..1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (column in 0..1) {
                    val index = row * 2 + column
                    val metric = metrics[index]
                    val accent = accents[index]
                    ReferenceCard(
                        Modifier.weight(1f).heightIn(min = 87.dp),
                        if (tinted) androidx.compose.ui.graphics.lerp(ReferenceWhite, accent, if (FarmColors.dark) .16f else .09f) else null,
                        onClick = onMetric?.let { action -> { action(index) } }
                    ) {
                        Box(Modifier.fillMaxWidth().padding(9.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ReferenceIcon(icons[index], accent, Modifier)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(labels[index], color = ReferenceMuted, fontSize = 11.sp, maxLines = 1)
                                    Text(metric.value, color = ReferenceText, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    metric.growth?.let {
                                        val direction = if (it >= 0) "↑ +" else "↓ −"
                                        val color = if (index == 2 && it > 0) AccentPink else if (index == 1 && tinted) AccentBlue else AccentGreen
                                        Text(direction + kotlin.math.abs(it) + "%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color)
                                    }
                                }
                            }
                            if (!tinted && metric.trend.size > 1) {
                                ReferenceTrend(metric.trend, accent, Modifier.align(Alignment.BottomEnd).size(41.dp, 21.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReferenceTrend(values: List<Long>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val min = values.min()
        val range = (values.max() - min).coerceAtLeast(1)
        val points = values.mapIndexed { index, value ->
            Offset(index * size.width / values.lastIndex, size.height * (0.92f - 0.84f * ((value - min).toFloat() / range)))
        }
        val fill = Path().apply {
            moveTo(0f, size.height)
            points.forEach { lineTo(it.x, it.y) }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = .30f), color.copy(alpha = .03f))))
        points.zipWithNext { a, b -> drawLine(color.copy(alpha = .7f), a, b, 1.1.dp.toPx()) }
    }
}

private fun growth(points: List<Long>): Int? = if (points.size >= 2) computeGrowthPercent(points.last(), points[points.lastIndex - 1]) else null

internal fun FarmReportSummary.stockTrend(end: YearMonth = YearMonth.now()): List<Long> {
    if (monthlyStockChanges.isEmpty()) return emptyList()
    val changes = monthlyStockChanges.associate { it.yearMonth to it.deltaGrams }
    val first = monthlyStockChanges.minOf { it.yearMonth }
    return (5L downTo 0L).map { end.minusMonths(it).toString() }
        .filter { it >= first }
        .map { month -> changes.entries.sumOf { (key, value) -> if (key <= month) value else 0L } }
}

internal fun referenceKg(grams: Long): String =
    if (grams % 1000 == 0L) "${number(grams / 1000)} kg"
    else String.format(java.util.Locale.forLanguageTag("vi-VN"), "%.1f kg", grams / 1000.0)

internal fun referenceDate(iso: String): String = runCatching {
    LocalDate.parse(iso).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
}.getOrDefault(iso)

@Composable
internal fun ReferenceHome(
    displayName: String,
    lands: List<Land>,
    plantings: List<PlantingSummary>,
    cropPhotos: Map<String, String?>,
    report: FarmReportSummary,
    stock: Int,
    logs: List<FarmLog>,
    reminders: Int,
    go: (Screen) -> Unit,
    detail: (String) -> Unit,
    record: (Int) -> Unit,
    toggleAppearance: (() -> Unit)? = null,
    weather: @Composable () -> Unit = {},
    monitoring: @Composable ColumnScope.() -> Unit = {}
) {
    val palette = FarmColors
    val featured = plantings.filter { it.status == "ACTIVE" }.minByOrNull { it.expectedHarvestOn }
        ?: plantings.minByOrNull { it.plantedOn }
    val featuredLand = lands.firstOrNull { it.id == featured?.plotId }
    val harvestTrend = report.monthlyHarvest.sortedBy { it.yearMonth }.map { it.totalGrams }
    val revenueTrend = report.monthlyRevenue.sortedBy { it.yearMonth }.map { it.totalVnd }
    val expenseTrend = report.monthlyExpense.sortedBy { it.yearMonth }.map { it.totalVnd }
    val stockTrend = report.stockTrend()
    Column(Modifier.fillMaxSize().background(ReferencePaper).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth()) {
            ReferenceArt(R.drawable.reference_farm, Modifier.offset(y = 62.dp).fillMaxWidth().height(180.dp)
                .then(if (palette.dark) Modifier.alpha(.52f) else Modifier))
            Box(Modifier.fillMaxWidth().height(242.dp).background(Brush.verticalGradient(
                0f to ReferencePaper, .34f to ReferencePaper.copy(alpha = .92f),
                .73f to Color.Transparent, 1f to ReferencePaper
            )))
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 13.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(54.dp).clip(CircleShape).clickable { go(Screen.Profile) }) {
                        ReferenceArt(R.drawable.reference_avatar, Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(vietnameseGreeting(LocalTime.now().hour), fontSize = 15.sp, color = ReferenceText)
                        Text("${displayName.trimEnd('!')}!", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = ReferenceText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(vietnameseFullDate(LocalDate.now()), fontSize = 12.sp, color = ReferenceMuted)
                    }
                    toggleAppearance?.let { FarmAppearanceButton(palette.dark, it); Spacer(Modifier.width(5.dp)) }
                    IconButton(onClick = { go(Screen.Reminders) }, modifier = Modifier.clip(CircleShape).background(ReferenceWhite)) {
                        BadgedBox(badge = { if (reminders > 0) Badge(containerColor = AccentPink) }) {
                            Icon(Icons.Outlined.Notifications, "Nhắc việc", tint = ReferenceGreen)
                        }
                    }
                }
                ReferenceCard(Modifier.widthIn(max = 245.dp).padding(top = 5.dp), palette.surfaceTop) {
                    Row(Modifier.padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        ReferenceIcon(Icons.Filled.Spa, ReferenceGreen)
                        Spacer(Modifier.width(7.dp))
                        Text("Nông nghiệp tốt hơn\nmỗi ngày, vì một tương lai xanh", fontSize = 12.sp, color = ReferenceText)
                    }
                }
                Spacer(Modifier.height(18.dp))
                ReferenceCard(onClick = { if (featuredLand != null) detail(featuredLand.id) else go(Screen.AddPlanting) }) {
                    Column(Modifier.fillMaxWidth().padding(13.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Vụ mùa hiện tại", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ReferenceText)
                            ReferenceChevron()
                        }
                        Spacer(Modifier.height(9.dp))
                        if (featured == null) {
                            Text("Chọn thửa đất và tạo vụ mùa mới", color = ReferenceMuted, fontSize = 13.sp)
                        } else {
                            val progress = computePlantingProgress(featured.plantedOn, featured.expectedHarvestOn)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CropThumbnail(featured.cropName, cropPhotos[featured.cropId], Modifier.size(48.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(listOfNotNull(featured.cropName, featuredLand?.name).joinToString(" - "), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ReferenceText)
                                    Text("Từ ${referenceDate(featured.plantedOn)}  •  Còn ${progress.daysRemaining} ngày", fontSize = 11.sp, color = ReferenceMuted)
                                }
                                CircularProgressRing(progress.percent, Modifier.size(56.dp), activeColor = ReferenceGreen, trackColor = FarmColors.soft)
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 11.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            weather()
            ReferenceMetrics(
                ReferenceMetric(referenceKg(report.totalHarvestGrams), growth(harvestTrend), harvestTrend),
                ReferenceMetric("${number(report.totalRevenueVnd)} đ", growth(revenueTrend), revenueTrend),
                ReferenceMetric("${number(report.totalExpenseVnd)} đ", growth(expenseTrend), expenseTrend),
                ReferenceMetric("${number(stock)} kg", growth(stockTrend), stockTrend),
                onMetric = { if (it == 3) go(Screen.Inventory) else go(Screen.Report) }
            )
            Text("Thao tác nhanh", color = ReferenceText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            val actions = listOf<() -> Unit>({ record(3) }, { record(1) }, { record(0) }, { go(Screen.QuickAction) })
            val labels = listOf("Thêm nhật ký", "Bán hàng", "Thu hoạch", "Khác")
            val icons = listOf(Icons.Filled.Eco, Icons.Filled.ShoppingCart, Icons.Filled.Agriculture, Icons.Filled.MoreHoriz)
            val colors = listOf(AccentGreen, AccentGold, ReferenceGreen, ReferenceMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                labels.forEachIndexed { i, label ->
                    ReferenceCard(Modifier.weight(1f), onClick = actions[i]) {
                        Column(Modifier.fillMaxWidth().heightIn(min = 74.dp).padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
                            ReferenceIcon(icons[i], colors[i])
                            Text(label, fontSize = 10.sp, color = ReferenceText, maxLines = 1)
                        }
                    }
                }
            }
            monitoring()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Hoạt động gần đây", Modifier.weight(1f), color = ReferenceText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Xem tất cả", Modifier.clickable { go(Screen.Logs) }.padding(4.dp), color = ReferenceGreen, fontSize = 12.sp)
            }
            if (logs.isEmpty()) Text("Chưa có hoạt động nào", fontSize = 12.sp, color = ReferenceMuted)
            logs.take(3).forEach { log ->
                ReferenceCard(onClick = { go(Screen.Logs) }) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReferenceIcon(listOf(Icons.Filled.Spa, Icons.Filled.ShoppingCart, Icons.Filled.AccountBalanceWallet, Icons.Filled.Description)[log.kind.coerceIn(0, 3)], ReferenceGreen)
                        Column(Modifier.weight(1f)) {
                            Text(log.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = ReferenceText)
                            Text(listOf(log.detail, log.date).filter { it.isNotBlank() }.joinToString(" • "), fontSize = 11.sp, color = ReferenceMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (log.amount > 0) {
                            val value = if (log.kind == 0) "+${number(log.amount)} kg" else "${number(log.amount)} đ"
                            Text(value, color = ReferenceGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReferenceChevron() {
    Box(Modifier.size(29.dp).clip(CircleShape).background(FarmColors.soft), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(17.dp), tint = ReferenceText)
    }
}

private fun searchKey(value: String): String = Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").replace('đ', 'd').trim()

@Composable
internal fun ReferenceLands(
    lands: List<Land>,
    archived: List<Land>,
    plantings: List<PlantingSummary>,
    history: List<PlantingSummary>,
    detail: (String) -> Unit,
    restore: (String) -> Unit,
    newLand: () -> Unit,
    newPlanting: () -> Unit,
    crops: () -> Unit,
    harvestedPlotIds: Set<String> = emptySet()
) {
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var locations by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val active = plantings.filter { it.status == "ACTIVE" }.map { it.plotId }.toSet()
    val harvested = harvestedPlotIds + history.filter { it.status == "COMPLETED" }.map { it.plotId }
    val orderedLands = lands.sortedWith(compareByDescending<Land> { it.id in active }.thenByDescending { it.area })
    val activeLands = orderedLands.filter { it.id in active }
    val harvestedLands = orderedLands.filter { it.id in harvested }
    val tabs = listOf(orderedLands, activeLands, harvestedLands, archived)
    val base = tabs[tab]
    val labels = listOf("Tất cả", "Đang trồng", "Đã thu hoạch")
    val queryKey = remember(query) { searchKey(query) }
    val rows = base.filter { land ->
        queryKey.isEmpty() || searchKey(listOf(land.name, land.location, land.crop, history.filter { it.plotId == land.id }.joinToString(" ") { it.cropName }).joinToString(" ")).contains(queryKey)
    }
    ReferencePage {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ReferenceTitle("Quản lý thửa đất") }
            IconButton(onClick = { locations = true }, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(ReferenceWhite)) {
                Icon(Icons.Outlined.Map, "Vị trí thửa đất", tint = ReferenceGreen)
            }
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("Tìm thửa đất, loại cây trồng...", fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = ReferenceMuted) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "Xóa tìm kiếm") }
                else Box {
                    IconButton(onClick = { options = true }) { Icon(Icons.Outlined.MoreHoriz, "Tùy chọn thửa đất", tint = ReferenceMuted) }
                    DropdownMenu(expanded = options, onDismissRequest = { options = false }) {
                        DropdownMenuItem(text = { Text("Thêm thửa đất") }, onClick = { options = false; newLand() })
                        DropdownMenuItem(text = { Text("Quản lý cây trồng") }, onClick = { options = false; crops() })
                        DropdownMenuItem(text = { Text("Thửa đất đã ẩn (${archived.size})") }, onClick = { options = false; tab = 3 })
                    }
                }
            },
            shape = RoundedCornerShape(13.dp),
            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = ReferenceWhite, focusedContainerColor = ReferenceWhite, unfocusedBorderColor = Color.Transparent, focusedBorderColor = ReferenceGreen)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            labels.forEachIndexed { index, label ->
                ReferenceChip("$label (${tabs[index].size})", tab == index, { tab = index }, Modifier.weight(if (index == 0) .86f else 1.1f))
            }
        }
        if (tab == 3) Text("Đã ẩn (${archived.size})", color = ReferenceMuted, fontSize = 12.sp)
        if (rows.isEmpty()) ReferenceCard {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (queryKey.isEmpty()) "Chưa có thửa đất trong nhóm này" else "Không tìm thấy thửa đất", fontSize = 14.sp, color = ReferenceMuted)
                if (lands.isEmpty() && tab != 3) TextButton(onClick = newLand) { Text("Thêm thửa đất") }
            }
        }
        rows.forEach { land ->
            val current = plantings.firstOrNull { it.plotId == land.id && it.status == "ACTIVE" }
                ?: plantings.firstOrNull { it.plotId == land.id }
            val past = history.firstOrNull { it.plotId == land.id && it.status == "COMPLETED" }
            ReferenceLandRow(land, if (tab == 2) past ?: current else current ?: past, orderedLands.indexOf(land).coerceAtLeast(0), tab == 3) {
                if (tab == 3) restore(land.id) else detail(land.id)
            }
        }
        ReferenceCard(Modifier.fillMaxWidth().border(1.dp, ReferenceLine, ReferenceShape), color = null, onClick = newPlanting) {
            Box(Modifier.fillMaxWidth().heightIn(min = 78.dp)) {
                if (FarmColors.dark) {
                    Icon(Icons.Outlined.Spa, null, Modifier.align(Alignment.BottomEnd).padding(13.dp).size(42.dp), tint = FarmColors.accent)
                } else ReferenceArt(R.drawable.reference_seedling, Modifier.align(Alignment.BottomEnd).size(82.dp, 72.dp), ContentScale.Fit)
                Row(Modifier.align(Alignment.CenterStart).padding(start = 12.dp, end = 77.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(41.dp).clip(CircleShape).background(ReferenceGreen), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Add, null, tint = Color.White)
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Tạo vụ mùa mới", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ReferenceGreen)
                        Text("Chọn thửa đất và bắt đầu trồng trọt", fontSize = 11.sp, color = ReferenceMuted)
                    }
                }
            }
        }
    }
    if (locations) AlertDialog(
        onDismissRequest = { locations = false },
        title = { Text("Vị trí thửa đất") },
        text = {
            Column(Modifier.heightIn(max = 350.dp).verticalScroll(rememberScrollState())) {
                if (lands.isEmpty()) Text("Chưa có thửa đất.")
                lands.forEach { land ->
                    TextButton(onClick = {
                        if (land.location.isBlank()) {
                            locations = false
                            detail(land.id)
                        } else {
                            val address = Uri.encode(land.location)
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$address"))
                            runCatching { context.startActivity(intent) }.recoverCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$address")))
                            }.onFailure {
                                Toast.makeText(context, land.location, Toast.LENGTH_LONG).show()
                            }
                        }
                    }) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(land.name, fontWeight = FontWeight.SemiBold)
                            Text(land.location.ifBlank { "Chưa có địa chỉ · Xem chi tiết" }, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { locations = false }) { Text("Đóng") } }
    )
}

@Composable
private fun ReferenceLandRow(land: Land, planting: PlantingSummary?, index: Int, archived: Boolean, action: () -> Unit) {
    val images = listOf(R.drawable.reference_land_one, R.drawable.reference_land_two, R.drawable.reference_land_three)
    val status = when (planting?.status) {
        "ACTIVE" -> "Đang trồng"
        "PLANNED" -> "Chuẩn bị trồng"
        "COMPLETED" -> "Đã thu hoạch"
        else -> "Chưa có vụ trồng"
    }
    val statusColor = if (planting?.status == "PLANNED") AccentGold else ReferenceGreen
    ReferenceCard(Modifier.fillMaxWidth(), onClick = action) {
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(114.dp).height(123.dp).clip(RoundedCornerShape(11.dp))) {
                UriPhoto(land.photo, land.name, Modifier.fillMaxSize()) {
                    ReferenceArt(images[index % images.size], Modifier.fillMaxSize())
                }
                Text("${number(land.area)} m²", Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xCC17251A)).padding(horizontal = 5.dp, vertical = 3.dp), fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(land.name, fontSize = 15.sp, color = ReferenceText, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (planting != null) Text(planting.cropName, fontSize = 12.sp, color = ReferenceText)
                Text(
                    if (archived) "Khôi phục" else status,
                    Modifier.clip(CircleShape).background(statusColor.copy(alpha = .12f)).padding(horizontal = 9.dp, vertical = 3.dp),
                    fontSize = 11.sp, color = statusColor, fontWeight = FontWeight.SemiBold
                )
                if (planting != null) {
                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Outlined.CalendarToday, null, Modifier.size(14.dp), tint = ReferenceMuted)
                        Column {
                            if (planting.status == "PLANNED") {
                                Text("Dự kiến: ${referenceDate(planting.plantedOn)}", fontSize = 11.sp, color = ReferenceMuted)
                            } else {
                                Text("Gieo trồng: ${referenceDate(planting.plantedOn)}", fontSize = 11.sp, color = ReferenceMuted)
                                val harvestDate = if (planting.status == "COMPLETED") planting.endedOn ?: planting.expectedHarvestOn else planting.expectedHarvestOn
                                Text("Thu hoạch: ${referenceDate(harvestDate)}", fontSize = 11.sp, color = ReferenceMuted)
                            }
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.Top).padding(top = 5.dp)) { ReferenceChevron() }
        }
    }
}

@Composable
internal fun ReferenceBars(
    title: String,
    values: List<Triple<String, Long, Long>>,
    legends: List<String>,
    inKg: Boolean = false
) {
    val colors = listOf(ReferenceGreen, Color(0xFFE6767D))
    val gridLine = ReferenceLine
    val largest = values.maxOfOrNull { maxOf(it.second, it.third) } ?: 0L
    val magnitude = if (largest <= 3) 1.0 else Math.pow(10.0, kotlin.math.floor(kotlin.math.log10(largest.toDouble())))
    val units = listOf(1.0, 1.5, 2.0, 3.0, 5.0, 7.5, 10.0)
    val ceiling = (units.first { it * magnitude >= largest } * magnitude).toLong().coerceAtLeast(3)
    ReferenceCard {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, color = ReferenceText, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                legends.forEachIndexed { index, legend ->
                    Box(Modifier.padding(start = 8.dp, end = 3.dp).size(7.dp).clip(RoundedCornerShape(2.dp)).background(colors[index]))
                    Text(legend, color = ReferenceMuted, fontSize = 10.sp)
                }
            }
            if (largest == 0L) {
                Box(Modifier.fillMaxWidth().height(112.dp), contentAlignment = Alignment.Center) {
                    Text("Chưa có dữ liệu trong kỳ này", fontSize = 12.sp, color = ReferenceMuted)
                }
            } else {
                Row(Modifier.height(123.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Column(Modifier.width(33.dp).fillMaxHeight().padding(bottom = 17.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        for (tick in 3 downTo 0) {
                            val value = ceiling * tick / 3
                            Text(if (inKg) "$value" else formatCompactVndAxis(value), fontSize = 9.sp, color = ReferenceMuted)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Canvas(Modifier.fillMaxWidth().weight(1f)) {
                            for (line in 0..3) {
                                val y = size.height * line / 3
                                drawLine(gridLine, Offset(0f, y), Offset(size.width, y), strokeWidth = .7.dp.toPx())
                            }
                            val group = size.width / values.size
                            val barWidth = minOf(group / if (legends.size == 2) 3.2f else 2f, 19.dp.toPx())
                            values.forEachIndexed { index, (_, first, second) ->
                                listOf(first, second).take(legends.size).forEachIndexed { barIndex, value ->
                                    if (value > 0) {
                                        val height = size.height * value / ceiling
                                        val left = (index + .5f) * group + if (legends.size == 1) -barWidth / 2 else if (barIndex == 0) -barWidth - 1.dp.toPx() else 1.dp.toPx()
                                        drawRoundRect(
                                            Brush.verticalGradient(listOf(colors[barIndex], colors[barIndex].copy(alpha = .77f)), startY = size.height - height, endY = size.height),
                                            Offset(left, size.height - height), Size(barWidth, height), CornerRadius(2.dp.toPx())
                                        )
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            values.forEach { (label) -> Text(label, fontSize = 10.sp, color = ReferenceMuted, maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReferenceHarvestProgress(percent: Int, harvested: Long, target: Long, onTarget: () -> Unit) {
    ReferenceCard {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Tiến độ thu hoạch", Modifier.weight(1f), fontWeight = FontWeight.Bold, color = ReferenceText, fontSize = 14.sp)
                Text(
                    if (target == 0L) "Đặt mục tiêu" else "Mục tiêu",
                    Modifier.clip(CircleShape).clickable(onClick = onTarget).padding(horizontal = 6.dp, vertical = 8.dp),
                    fontSize = 11.sp,
                    color = ReferenceGreen
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(21.dp)) {
                CircularProgressRing(percent, size = 99.dp, activeColor = ReferenceGreen, trackColor = FarmColors.soft, strokeWidth = 11.dp, labelSizeSp = 19)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(Triple("Đã thu hoạch", harvested, ReferenceGreen), Triple("Còn lại", (target - harvested).coerceAtLeast(0), AccentPink)).forEach { (label, value, color) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
                            Text(label, Modifier.weight(1f).padding(start = 6.dp), fontSize = 11.sp, color = ReferenceMuted)
                            Text("${number(value)} kg", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ReferenceText)
                        }
                    }
                    HorizontalDivider(color = ReferenceLine)
                    Text(if (target > 0L) "Tổng: ${number(target)} kg" else "Chưa đặt mục tiêu", fontSize = 12.sp, color = ReferenceText)
                }
            }
        }
    }
}
