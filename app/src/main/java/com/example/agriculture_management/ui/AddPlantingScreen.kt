package com.example.agriculture_management.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agriculture_management.domain.model.*
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

private val plantingDateFormat = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
fun plantingDate(iso: String): String = runCatching { LocalDate.parse(iso).format(plantingDateFormat) }.getOrDefault(iso)
fun plantingArea(hundredths: Long): String = BigDecimal.valueOf(hundredths, 2).stripTrailingZeros().toPlainString().replace('.', ',')

@Composable
fun AddPlantingScreen(
    lands: List<Land>, crops: List<CropOption>, plantings: List<PlantingSummary>,
    selectedId: String, back: () -> Unit,
    loading: Boolean = false, saving: Boolean = false, addLand: () -> Unit = {},
    onQuickAddCrop: ((name: String, variety: String, growthDays: Int?, note: String, photoUri: String?, onDone: (CropOption) -> Unit) -> Unit)? = null,
    save: (CreatePlanting) -> Unit
) {
    var landId by rememberSaveable { mutableStateOf(selectedId) }
    var cropId by rememberSaveable { mutableStateOf("") }
    var area by rememberSaveable { mutableStateOf("") }
    var planted by rememberSaveable { mutableStateOf(today()) }
    var harvest by rememberSaveable { mutableStateOf("") }
    var isPlanned by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var showAddCropDialog by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(lands.map { it.id }) {
        if (lands.none { it.id == landId }) landId = lands.firstOrNull()?.id.orEmpty()
    }
    LaunchedEffect(crops.map { it.id }) {
        if (crops.none { it.id == cropId }) cropId = crops.firstOrNull()?.id.orEmpty()
    }
    Page("Thêm vụ trồng", { if (!saving) back() }) {
        if (loading) {
            CircularProgressIndicator()
            Text("Đang tải thửa đất và cây trồng…")
        } else if (lands.isEmpty()) {
            Text("Hãy thêm thửa đất trước khi tạo vụ trồng.")
            PrimaryButton("Thêm thửa đất", onClick = addLand)
        } else {
            val land = lands.find { it.id == landId }
            val crop = crops.find { it.id == cropId }
            val labels = lands.mapIndexed { index, item -> "${index + 1}. ${item.name}" }
            val index = lands.indexOfFirst { it.id == landId }
            ChooseField("Chọn thửa đất", labels, labels.getOrNull(index).orEmpty()) { choice ->
                landId = lands[labels.indexOf(choice)].id
            }
            ChooseField("Chọn cây trồng", crops.map { it.name }, crop?.name.orEmpty()) { choice ->
                val chosen = crops.first { it.name == choice }
                cropId = chosen.id
                if (harvest.isBlank() && chosen.growthDays != null) {
                    runCatching { LocalDate.parse(planted, plantingDateFormat) }.getOrNull()?.let { start ->
                        harvest = start.plusDays(chosen.growthDays.toLong()).format(plantingDateFormat)
                    }
                }
            }
            if (crop != null) {
                FarmCard(Modifier.padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CropThumbnail(crop.name, crop.photoUri, Modifier.size(44.dp))
                        Column(Modifier.weight(1f)) {
                            Text(crop.name, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                            val info = buildList {
                                if (crop.variety.isNotBlank()) add("Giống: ${crop.variety}")
                                if (crop.growthDays != null) add("${crop.growthDays} ngày thu hoạch")
                            }.joinToString(" • ")
                            if (info.isNotBlank()) Text(info, fontSize = 12.sp, color = Forest)
                        }
                    }
                }
            }
            if (onQuickAddCrop != null) {
                TextButton(
                    onClick = { showAddCropDialog = true },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("＋ Thêm loại cây trồng mới", fontSize = 13.sp, color = Forest)
                }
                Spacer(Modifier.height(6.dp))
            }
            val used = plantings.filter { it.plotId == landId }.sumOf { it.areaM2x100 }
            val remaining = (land?.area?.toLong() ?: 0L) * 100L - used
            Text("Diện tích còn lại: ${plantingArea(remaining.coerceAtLeast(0))} m²", color = Forest)
            Spacer(Modifier.height(16.dp))
            Field("Diện tích (m²)", area, { area=it }, "Ví dụ: 200 hoặc 200,50", keyboardType=KeyboardType.Decimal)
            DateField("Ngày trồng", planted) { newVal ->
                planted = newVal
                runCatching { LocalDate.parse(newVal, plantingDateFormat) }.getOrNull()?.let { picked ->
                    if (picked.isAfter(LocalDate.now())) isPlanned = true
                }
            }
            DateField("Dự kiến thu hoạch", harvest) { harvest=it }
            FarmCard(Modifier.padding(bottom = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Đặt lịch dự kiến", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            if (isPlanned) "Trạng thái Dự kiến — giữ diện tích, kích hoạt trồng sau."
                            else "Bắt đầu trồng ngay (trạng thái Đang trồng).",
                            color = Muted,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = isPlanned,
                        onCheckedChange = { isPlanned = it },
                        enabled = !saving
                    )
                }
            }
            Text("Mỗi lần lưu tạo một vụ riêng. Các vụ chưa kết thúc cùng sử dụng diện tích thửa đất.", color=Muted)
            Spacer(Modifier.height(12.dp))
            if (error.isNotBlank()) Text(error, color=Coral)
            Button(onClick = {
                val amount = runCatching { BigDecimal(area.trim().replace(',', '.')).movePointRight(2).longValueExact() }.getOrNull()
                val start = runCatching { LocalDate.parse(planted, plantingDateFormat) }.getOrNull()
                val end = runCatching { LocalDate.parse(harvest, plantingDateFormat) }.getOrNull()
                error = when {
                    land == null || crop == null -> "Vui lòng chọn thửa đất và cây trồng."
                    amount == null || amount <= 0 -> "Nhập diện tích dương, tối đa 2 chữ số thập phân."
                    amount > remaining -> "Diện tích vượt phần còn lại của thửa đất."
                    start == null || end == null -> "Vui lòng chọn ngày trồng và ngày thu hoạch hợp lệ."
                    end.isBefore(start) -> "Ngày thu hoạch phải từ ngày trồng trở đi."
                    else -> ""
                }
                if (error.isEmpty()) save(
                    CreatePlanting(
                        plotId = landId,
                        cropId = cropId,
                        areaM2x100 = amount!!,
                        plantedOn = start.toString(),
                        expectedHarvestOn = end.toString(),
                        status = if (isPlanned) "PLANNED" else "ACTIVE"
                    )
                )
            }, enabled = !saving && crop != null && land != null, modifier=Modifier.fillMaxWidth()) {
                Text(if (saving) "Đang lưu…" else "Lưu")
            }
        }
    }
    if (showAddCropDialog && onQuickAddCrop != null) {
        CropFormDialog(
            saving = saving,
            onDismiss = { showAddCropDialog = false },
            onSave = { name, variety, days, note, photoUri ->
                onQuickAddCrop(name, variety, days, note, photoUri) { created ->
                    cropId = created.id
                    if (harvest.isBlank() && created.growthDays != null) {
                        runCatching { LocalDate.parse(planted, plantingDateFormat) }.getOrNull()?.let { start ->
                            harvest = start.plusDays(created.growthDays.toLong()).format(plantingDateFormat)
                        }
                    }
                    showAddCropDialog = false
                }
            }
        )
    }
}
