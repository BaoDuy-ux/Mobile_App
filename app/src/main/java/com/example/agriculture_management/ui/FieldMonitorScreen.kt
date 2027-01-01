package com.example.agriculture_management.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.agriculture_management.R
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.local.dao.ActivityRecordRow
import com.example.agriculture_management.data.local.dao.ReminderRow
import com.example.agriculture_management.data.local.entity.FieldSurveyEntity
import com.example.agriculture_management.data.local.entity.PlotCropZoneEntity
import com.example.agriculture_management.data.repository.CropAreaShare
import com.example.agriculture_management.data.repository.FarmRecordStatus
import com.example.agriculture_management.data.repository.FarmZoningPolicy
import com.example.agriculture_management.data.repository.IsolationPolicy
import com.example.agriculture_management.data.repository.ZoneGrid
import com.example.agriculture_management.domain.model.CropOption
import com.example.agriculture_management.domain.model.PlantingSummary
import com.example.agriculture_management.domain.model.SplitPlotPart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val fieldTime = DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm")
private val shortFieldDate = DateTimeFormatter.ofPattern("dd/MM")
private val taskDate = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val areaImages = listOf(R.drawable.reference_land_one, R.drawable.reference_land_two, R.drawable.reference_land_three)

private fun fieldDate(epochMillis: Long, formatter: DateTimeFormatter = fieldTime): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(formatter)

internal fun healthLabel(score: Int): String = when {
    score >= 80 -> "Tốt"
    score >= 60 -> "Trung bình"
    else -> "Cần chú ý"
}

@Composable
internal fun FieldPhoto(land: Land, modifier: Modifier, imageIndex: Int = 2) {
    UriPhoto(land.photo, "Ảnh ${land.name}", modifier) {
        ReferenceArt(areaImages[imageIndex % areaImages.size], modifier)
    }
}

@Composable
internal fun FieldMonitorScreen(
    land: Land,
    planting: PlantingSummary?,
    surveys: List<FieldSurveyEntity>,
    activities: List<ActivityRecordRow>,
    tasks: List<ReminderRow>,
    saving: Boolean,
    back: () -> Unit,
    manage: () -> Unit,
    editPhoto: () -> Unit,
    startPlanting: () -> Unit,
    openLogs: () -> Unit,
    saveSurvey: suspend (List<Int?>, List<Double?>, String, Long?, String?, Int, Int) -> Outcome<Unit>,
    deleteSurvey: suspend (String) -> Unit,
    water: (Int, String, () -> Unit) -> Unit,
    addTask: (String, Long, () -> Unit) -> Unit,
    moveTask: (String, String) -> Unit,
    postpone: (String) -> Unit,
    plantings: List<PlantingSummary> = listOfNotNull(planting),
    crops: List<CropOption> = emptyList(),
    farmId: String = "",
    cropZones: List<PlotCropZoneEntity> = emptyList(),
    saveCropZones: (suspend (Int, Int, List<String?>) -> Outcome<Unit>)? = null,
    onSplitPlot: ((List<SplitPlotPart>) -> Unit)? = null
) {
    val colors = FarmColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable(land.id) { mutableIntStateOf(0) }
    var selectedVisit by rememberSaveable(land.id) { mutableStateOf<String?>(null) }
    var selectedZone by rememberSaveable(land.id) { mutableIntStateOf(-1) }
    var selectedCropId by rememberSaveable(land.id) { mutableStateOf<String?>(null) }
    var surveyInitialCropId by rememberSaveable(land.id) { mutableStateOf<String?>(null) }
    var showAllActivity by rememberSaveable(land.id) { mutableStateOf(false) }
    var dialog by rememberSaveable(land.id) { mutableStateOf("") }
    var splitDialog by rememberSaveable(land.id) { mutableStateOf(false) }
    var mapOpen by rememberSaveable(land.id) { mutableStateOf(false) }
    var photoOpen by rememberSaveable(land.id) { mutableStateOf(false) }
    var boundsDialog by rememberSaveable(land.id) { mutableStateOf(false) }
    var moistureLayer by rememberSaveable(land.id) { mutableStateOf(false) }
    var cropLayer by rememberSaveable(land.id) { mutableStateOf(false) }
    var plantingQrId by rememberSaveable(land.id) { mutableStateOf<String?>(null) }
    val photo = rememberAerialPhoto(land.photo)
    val prefs = remember(context) { context.getSharedPreferences("field_photo_bounds", android.content.Context.MODE_PRIVATE) }
    val boundsKey = "${land.id}:${land.photo}"
    val legacyGridKey = "grid:${land.id}"
    val rowsKey = "rows:${land.id}"
    val colsKey = "cols:${land.id}"
    var bounds by remember(boundsKey) { mutableStateOf(SurveyBounds.decode(prefs.getString(boundsKey, null))) }
    var gridRows by remember(rowsKey) {
        mutableIntStateOf(prefs.getInt(rowsKey, prefs.getInt(legacyGridKey, 3)).coerceIn(2, 6))
    }
    var gridCols by remember(colsKey) {
        mutableIntStateOf(prefs.getInt(colsKey, prefs.getInt(legacyGridKey, 3)).coerceIn(2, 6))
    }
    var gridNotice by rememberSaveable(land.id) { mutableStateOf("") }
    val camera = rememberTerrainCamera(land.id)
    var overlay by rememberSaveable(land.id) { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var deletingId by rememberSaveable(land.id) { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }

    val cropNameById = remember(plantings, crops) {
        buildMap {
            crops.forEach { put(it.id, it.name) }
            plantings.forEach { putIfAbsent(it.cropId, it.cropName) }
        }
    }
    val cropChoices = remember(plantings, surveys, crops) {
        val ordered = LinkedHashMap<String, String>()
        plantings.filter { it.status == "ACTIVE" || it.status == "PLANNED" }
            .forEach { ordered.putIfAbsent(it.cropId, it.cropName) }
        plantings.forEach { ordered.putIfAbsent(it.cropId, it.cropName) }
        surveys.mapNotNull { it.cropId }.forEach { id ->
            ordered.putIfAbsent(id, cropNameById[id] ?: "Cây trồng")
        }
        if (ordered.isEmpty()) {
            crops.forEach { ordered.putIfAbsent(it.id, it.name) }
        }
        ordered.entries.map { it.key to it.value }
    }
    val selectedCropName = selectedCropId?.let { id -> cropChoices.firstOrNull { it.first == id }?.second ?: cropNameById[id] }
    val filteredSurveys = remember(surveys, moistureLayer, cropLayer, selectedCropId) {
        if (!moistureLayer && !cropLayer && selectedCropId != null) surveys.filter { it.cropId == selectedCropId }
        else surveys
    }
    val mostRecent = surveys.firstOrNull()
    val explicitVisit = selectedVisit?.let { id -> filteredSurveys.firstOrNull { it.id == id } }
    val visited = explicitVisit ?: filteredSurveys.firstOrNull { visit ->
        visit.normalizedRows() == gridRows && visit.normalizedCols() == gridCols &&
            (if (moistureLayer) visit.moisture().any { it != null } else visit.scores().any { it != null })
    }
    val displayRows = explicitVisit?.normalizedRows() ?: gridRows
    val displayCols = explicitVisit?.normalizedCols() ?: gridCols
    val zoneEntity = cropZones.firstOrNull { it.plotId == land.id }
    val zoneCells: List<String?> = if (zoneEntity != null &&
        zoneEntity.normalizedRows() == displayRows && zoneEntity.normalizedCols() == displayCols
    ) zoneEntity.cropIds() else emptyList()
    val zoneGridMismatch = zoneEntity != null && zoneCells.isEmpty()
    val assignedZones = zoneCells.count { !it.isNullOrBlank() }
    val mapValues = when {
        cropLayer -> emptyList()
        moistureLayer -> visited?.moisture().orEmpty()
        else -> visited?.scores()?.map { it?.toDouble() }.orEmpty()
    }
    val layerTitle = when {
        cropLayer -> "Cây trồng theo khu"
        moistureLayer -> "Độ ẩm đất"
        else -> selectedCropName?.let { "Sức khỏe · $it" } ?: "Sức khỏe cây"
    }
    val cropPalette = listOf(
        Color(0xFF2E7D32), Color(0xFFF9A825), Color(0xFF1565C0), Color(0xFF6A1B9A),
        Color(0xFFC62828), Color(0xFF00838F), Color(0xFF6D4C41), Color(0xFF558B2F)
    )
    val cropColorById = remember(cropChoices) {
        cropChoices.mapIndexed { index, (id, _) -> id to cropPalette[index % cropPalette.size] }.toMap()
    }
    fun cropIdName(id: String?): String? = id?.let { cropNameById[it] ?: cropChoices.firstOrNull { c -> c.first == it }?.second }
    val cropColors = if (cropLayer && zoneCells.isNotEmpty()) {
        zoneCells.map { id -> id?.let { cropColorById[it] ?: cropPalette[0] } }
    } else emptyList()
    val cropLabels = if (cropLayer && zoneCells.isNotEmpty()) {
        zoneCells.map { id -> id?.let { cropIdName(it) ?: "Cây trồng" } }
    } else emptyList()
    val cropLegend = if (cropLayer) {
        zoneCells.filterNotNull().distinct().map { id ->
            (cropIdName(id) ?: "Cây trồng") to (cropColorById[id] ?: cropPalette[0])
        }
    } else emptyList()
    val isolationBanner = remember(activities) {
        val now = System.currentTimeMillis()
        activities
            .filter { it.type.trim().equals("SPRAY", ignoreCase = true) }
            .mapNotNull { act -> act.isolationDays?.takeIf { it > 0 }?.let { days -> act to days } }
            .filter { (act, days) -> IsolationPolicy.remainingDays(act.performedAt, days, now) > 0 }
            .maxByOrNull { it.first.performedAt }
            ?.let { (act, days) ->
                val window = IsolationPolicy.window(act.performedAt, days)
                "Đang cách ly thuốc đến hết ngày ${window.formatLastBlocked()} (còn ${IsolationPolicy.remainingDays(act.performedAt, days, now)} ngày) — chưa thu hoạch được"
            }
    }
    val latestMoisture = surveys.firstOrNull { survey -> survey.moisture().any { it != null } }
    val moistureValues = if (moistureLayer) mapValues.filterNotNull() else latestMoisture?.moisture()?.filterNotNull().orEmpty()
    val moistureMean = moistureValues.takeIf { it.isNotEmpty() }?.average()
    val irrigation = activities.filter { it.type.trim().uppercase() in setOf("WATER", "WATERING", "IRRIGATION") }
    val nextWater = tasks.filter { FarmRecordStatus.isOpenReminder(it.status) && it.title.startsWith("Tưới", ignoreCase = true) }.minByOrNull { it.dueAt }
    fun changeLayer(moisture: Boolean) {
        if (moistureLayer != moisture) selectedVisit = null
        moistureLayer = moisture
        cropLayer = false
        selectedZone = -1
        overlay = true
    }
    fun changeCropLayer() {
        if (!cropLayer) selectedVisit = null
        cropLayer = true
        moistureLayer = false
        selectedZone = -1
        overlay = true
    }
    fun changeGridDims(nextRows: Int, nextCols: Int) {
        val r = nextRows.coerceIn(FarmZoningPolicy.MIN_GRID_SIDE, FarmZoningPolicy.MAX_GRID_SIDE)
        val c = nextCols.coerceIn(FarmZoningPolicy.MIN_GRID_SIDE, FarmZoningPolicy.MAX_GRID_SIDE)
        val problem = FarmZoningPolicy.gridError(land.area.toLong(), r, c)
        if (problem != null) {
            gridNotice = problem
            return
        }
        gridNotice = ""
        gridRows = r
        gridCols = c
        selectedVisit = null
        selectedZone = -1
        prefs.edit().putInt(rowsKey, r).putInt(colsKey, c).apply()
    }
    fun autoZone() {
        val save = saveCropZones ?: return
        val grid = FarmZoningPolicy.autoGrid(land.area.toLong())
        if (grid == null) {
            gridNotice = "Thửa ${number(land.area)} m² quá nhỏ để tự phân vùng: cần tối thiểu ${FarmZoningPolicy.MIN_ZONE_AREA_M2 * 4} m² cho lưới 2×2 (mỗi khu từ ${FarmZoningPolicy.MIN_ZONE_AREA_M2} m²)."
            return
        }
        val shares = plantings
            .filter { it.status == "ACTIVE" || it.status == "PLANNED" }
            .map { CropAreaShare(it.cropId, it.areaM2x100) }
        val cells = FarmZoningPolicy.planCells(land.area.toLong(), grid.rows, grid.cols, shares)
        scope.launch {
            when (val outcome = save(grid.rows, grid.cols, cells)) {
                is Outcome.Ok -> {
                    moistureLayer = false
                    cropLayer = true
                    overlay = true
                    selectedVisit = null
                    changeGridDims(grid.rows, grid.cols)
                    selectedZone = -1
                    gridNotice = "Đã tự phân vùng ${grid.rows}×${grid.cols} khu (≈ ${decimalText(land.area.toLong() * 100 / grid.cells, 2)} m²/khu)."
                }
                is Outcome.Rejected -> gridNotice = outcome.reasons.firstOrNull() ?: "Không tự phân vùng được."
            }
        }
    }
    fun openSurveyDialog(cropId: String? = selectedCropId) {
        surveyInitialCropId = cropId
        dialog = "survey"
    }
    fun saveBounds(chosen: SurveyBounds, nextRows: Int, nextCols: Int) {
        bounds = chosen
        changeGridDims(nextRows, nextCols)
        prefs.edit().putString(boundsKey, chosen.encode()).apply()
        boundsDialog = false
    }
    val tabs = listOf("Tổng quan", "Tưới", "Khảo sát", "Công việc")
    val icons = listOf(Icons.Outlined.Dashboard, Icons.Outlined.WaterDrop, Icons.Outlined.Spa, Icons.Outlined.Checklist)

    ReferencePage {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Quay lại") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(land.name, fontWeight = FontWeight.Bold, fontSize = 21.sp, color = colors.text)
                Text(
                    listOfNotNull(planting?.cropName, "${number(land.area)} m²").joinToString(" · "),
                    color = colors.muted, fontSize = 12.sp
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Tùy chọn thửa đất") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Quản lý thửa và mùa vụ") }, onClick = { menu = false; manage() })
                    if (onSplitPlot != null && land.area >= FarmZoningPolicy.minSplitSourceAreaM2()) {
                        DropdownMenuItem(text = { Text("Chia nhỏ thửa đất") }, onClick = { menu = false; splitDialog = true })
                    }
                    DropdownMenuItem(text = { Text("Đổi ảnh trên cao") }, onClick = { menu = false; editPhoto() })
                    DropdownMenuItem(text = { Text("Căn vùng khảo sát") }, onClick = { menu = false; boundsDialog = true })
                    if (land.photo.isNotBlank()) {
                        DropdownMenuItem(text = { Text("Ảnh thửa đất") }, onClick = { menu = false; photoOpen = true })
                    }
                    if (planting != null && farmId.isNotBlank()) {
                        DropdownMenuItem(text = { Text("Mã QR vụ trồng") }, onClick = { menu = false; plantingQrId = planting.id })
                    }
                    DropdownMenuItem(text = { Text("Nhật ký nông trại") }, onClick = { menu = false; openLogs() })
                }
            }
        }
        if (isolationBanner != null) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.HealthAndSafety, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                Text(isolationBanner, fontSize = 12.sp, color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
        FieldTerrainView(camera, photo, bounds, mapValues, overlay, selectedZone, Modifier.fillMaxWidth().height(276.dp),
            onZone = { selectedZone = it }, onExpand = { mapOpen = true }, onToggle = { overlay = !overlay },
            onBounds = { boundsDialog = true }, layerTitle = layerTitle,
            gridRows = displayRows, gridCols = displayCols, onGridSizeChange = ::changeGridDims,
            cropColors = cropColors, cropLabels = cropLabels, cropLegend = cropLegend)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ReferenceChip("Sức khỏe", !moistureLayer && !cropLayer, { changeLayer(false) }, Modifier.weight(1f))
            ReferenceChip("Độ ẩm", moistureLayer, { changeLayer(true) }, Modifier.weight(1f))
            ReferenceChip("Cây trồng", cropLayer, { changeCropLayer() }, Modifier.weight(1f))
            IconButton(onClick = editPhoto, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Outlined.AddPhotoAlternate, "Gắn ảnh trên cao", tint = colors.accent)
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Lưới: ${displayRows}×${displayCols}", fontSize = 11.sp, color = colors.muted)
            listOf(3, 4, 5).forEach { sizeOption ->
                ReferenceChip(
                    "${sizeOption}×${sizeOption} (${sizeOption * sizeOption})",
                    displayRows == sizeOption && displayCols == sizeOption,
                    { changeGridDims(sizeOption, sizeOption) },
                    Modifier.widthIn(min = 74.dp)
                )
            }
            ReferenceChip(
                "Chỉnh ô & vùng",
                false,
                { boundsDialog = true },
                Modifier.widthIn(min = 96.dp)
            )
        }
        val gridHint = gridNotice.ifBlank { FarmZoningPolicy.gridError(land.area.toLong(), gridRows, gridCols).orEmpty() }
        if (gridHint.isNotBlank()) {
            Text(gridHint, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
        }
        if (!moistureLayer && !cropLayer && cropChoices.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReferenceChip(
                    "Tất cả cây",
                    selectedCropId == null,
                    { selectedCropId = null; selectedVisit = null; selectedZone = -1 },
                    Modifier.widthIn(min = 82.dp)
                )
                cropChoices.forEach { (id, name) ->
                    val latestCropScore = surveys.firstOrNull { it.cropId == id && it.health() != null }?.health()
                    val chipText = if (latestCropScore != null) "$name ($latestCropScore%)" else name
                    ReferenceChip(
                        chipText,
                        selectedCropId == id,
                        { selectedCropId = id; selectedVisit = null; selectedZone = -1 },
                        Modifier.widthIn(min = 76.dp)
                    )
                }
            }
        }
        if (selectedZone >= 0) {
            val zoneText = if (cropLayer) {
                val cropName = cropIdName(zoneCells.getOrNull(selectedZone)) ?: "Chưa gán cây"
                "Khu ${terrainZoneName(selectedZone, displayCols)} · $layerTitle · $cropName"
            } else {
                val score = mapValues.getOrNull(selectedZone)
                "Khu ${terrainZoneName(selectedZone, displayCols)} · $layerTitle · ${score?.let(::formatSurveyValue) ?: "Chưa có số đo"}"
            }
            Text(zoneText, fontSize = 12.sp, color = colors.muted)
        } else if (overlay && visited != null && !cropLayer) {
            Text("${mapValues.count { it != null }}/${displayRows * displayCols} khu có số đo · ${fieldDate(visited.observedAt)}", fontSize = 11.sp, color = colors.muted)
        }
        if (cropLayer) {
            ReferenceCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReferenceIcon(Icons.Outlined.Spa, colors.accent)
                        Column(Modifier.weight(1f)) {
                            Text("Cây trồng theo khu", fontSize = 13.sp, color = colors.muted)
                            Text(
                                when {
                                    zoneCells.isEmpty() -> "Chưa gán cây cho khu nào"
                                    assignedZones == 0 -> "Chưa gán cây cho khu nào"
                                    else -> "$assignedZones/${zoneCells.size} khu đã gán cây"
                                },
                                fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.text
                            )
                        }
                        if (saveCropZones != null && cropChoices.isNotEmpty()) {
                            TextButton(onClick = { dialog = "zones" }) { Text(if (assignedZones > 0) "Sửa gán cây" else "Gán cây cho khu") }
                        }
                    }
                    if (saveCropZones != null) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = ::autoZone,
                                enabled = !saving,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Tự phân vùng", fontSize = 12.sp)
                            }
                            Text(
                                "Tự chia khu đều theo diện tích thửa và gán cây theo từng vụ trồng.",
                                fontSize = 10.sp, color = colors.muted, modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (zoneGridMismatch && zoneEntity != null) {
                        Text(
                            "Lưới đã đổi so với lần gán trước (${zoneEntity.normalizedRows()}×${zoneEntity.normalizedCols()}) — hãy gán lại cho lưới ${displayRows}×${displayCols}.",
                            fontSize = 11.sp, color = colors.muted
                        )
                    } else if (cropChoices.isEmpty()) {
                        Text("Thêm vụ trồng hoặc loại cây trồng để gán cho từng khu.", fontSize = 11.sp, color = colors.muted)
                    } else if (cropLegend.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            cropLegend.forEach { (name, color) ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                                    Text(name, fontSize = 11.sp, color = colors.text)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (moistureLayer) {
            ReferenceCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReferenceIcon(Icons.Outlined.WaterDrop, colors.accent)
                        Column(Modifier.weight(1f)) {
                            Text("Độ ẩm đất", fontSize = 13.sp, color = colors.muted)
                            Text(moistureMean?.let(::formatSurveyValue) ?: "Chưa có số đo", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.text)
                        }
                        TextButton(onClick = { openSurveyDialog(selectedCropId) }) { Text("Ghi độ ẩm") }
                    }
                    if (nextWater != null) Text("Lịch tưới · ${fieldDate(nextWater.dueAt)}", color = colors.muted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Button(onClick = { if (planting != null) dialog = "water-plan" else startPlanting() }) { Text("Lên lịch tưới") }
                        if (nextWater != null) OutlinedButton(onClick = { postpone(nextWater.id) }, enabled = !saving) { Text("Dời 1 giờ") }
                    }
                }
            }
        }
        ReferenceCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                tabs.forEachIndexed { index, label ->
                    val tint = if (index == tab) colors.accent else colors.text
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (index == tab) colors.accent.copy(alpha = .12f) else Color.Transparent)
                            .clickable(role = Role.Tab) { tab = index }
                            .padding(vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(icons[index], null, Modifier.size(21.dp), tint = tint)
                        Text(label, color = tint, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
            HorizontalDivider(color = colors.border, modifier = Modifier.padding(horizontal = 12.dp))
            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                when (tab) {
                    0 -> {
                        if (cropChoices.isNotEmpty()) {
                            Text("Sức khỏe từng loại cây", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            cropChoices.forEach { (cId, cName) ->
                                val cropVisits = surveys.filter { it.cropId == cId && it.health() != null }
                                val latestScore = cropVisits.firstOrNull()?.health()
                                val delta = cropVisits.getOrNull(1)?.health()?.let { prev -> latestScore?.minus(prev) }
                                val isSelected = selectedCropId == cId && !moistureLayer
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) colors.accent.copy(alpha = .12f) else colors.soft)
                                        .clickable {
                                            moistureLayer = false
                                            cropLayer = false
                                            selectedCropId = if (selectedCropId == cId) null else cId
                                            selectedVisit = null
                                            selectedZone = -1
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(cName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                                        Text(
                                            if (latestScore != null) {
                                                val diffText = delta?.let { " (${if (it >= 0) "+" else ""}$it)" }.orEmpty()
                                                "$latestScore% · ${healthLabel(latestScore)}$diffText"
                                            } else "Chưa chấm điểm",
                                            fontSize = 11.sp,
                                            color = if (latestScore != null) colors.accent else colors.muted
                                        )
                                    }
                                    TextButton(
                                        onClick = { openSurveyDialog(cId) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) { Text("Chấm điểm", fontSize = 11.sp) }
                                }
                            }
                            HorizontalDivider(color = colors.border)
                        }
                        FieldHealth(
                            filteredSurveys,
                            title = selectedCropName?.let { "Chỉ số sức khỏe · $it" } ?: "Chỉ số sức khỏe cây"
                        )
                        mostRecent?.estimatedKg?.let { Text("Sản lượng dự kiến · ${number(it)} kg", color = colors.muted, fontSize = 12.sp) }
                        if (mostRecent == null) TextButton(onClick = { openSurveyDialog(selectedCropId) }) { Text("Tạo khảo sát đầu tiên") }
                    }
                    1 -> {
                        FieldIrrigationChart(irrigation)
                        Text("Nhật ký tưới", fontWeight = FontWeight.SemiBold)
                        if (irrigation.isEmpty()) Text("Chưa ghi nhận lần tưới nào.", color = colors.muted, fontSize = 12.sp)
                        irrigation.take(8).forEach { activity ->
                            val duration = activity.irrigationMinutes?.let { " · $it phút" }.orEmpty()
                            FieldTimelineRow(activity.title, fieldDate(activity.performedAt) + duration, activity.note, Icons.Outlined.WaterDrop)
                        }
                        FieldActionButton("Ghi lần tưới", planting, startPlanting) { dialog = "water" }
                    }
                    2 -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Lịch sử khảo sát", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { openSurveyDialog(selectedCropId) }) { Text("Thêm khảo sát") }
                        }
                        if (filteredSurveys.isEmpty()) Text("Nhập kết quả 0–100 cho từng khu đã khảo sát.", color = colors.muted, fontSize = 12.sp)
                        filteredSurveys.take(15).forEach { survey ->
                            val surveyCropLabel = survey.cropId?.let { cropNameById[it] } ?: "Toàn thửa"
                            val sr = survey.normalizedRows()
                            val sc = survey.normalizedCols()
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .background(if (survey.id == visited?.id) colors.accent.copy(alpha = .11f) else Color.Transparent)
                                .clickable { selectedVisit = survey.id; overlay = true; selectedZone = -1 }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(fieldDate(survey.observedAt), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text("$surveyCropLabel · Lưới ${sr}×${sc}", fontSize = 10.sp, color = colors.accent)
                                    if (survey.note.isNotBlank()) Text(survey.note, color = colors.muted, fontSize = 11.sp)
                                }
                                val summary = if (moistureLayer) survey.moisture().filterNotNull().takeIf { it.isNotEmpty() }?.average()
                                    else survey.health()?.toDouble()
                                Text(summary?.let(::formatSurveyValue) ?: "—", color = colors.accent, fontWeight = FontWeight.Bold)
                                IconButton(onClick = { deletingId = survey.id }, modifier = Modifier.size(37.dp)) {
                                    Icon(Icons.Outlined.DeleteOutline, "Xóa khảo sát", tint = colors.muted, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                    else -> {
                        FieldTaskBoard(tasks, saving, moveTask)
                        FieldActionButton("Lên lịch công việc", planting, startPlanting) { dialog = "task" }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Hoạt động gần đây", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (activities.size + surveys.size > 5) {
                TextButton(onClick = { showAllActivity = !showAllActivity }) { Text(if (showAllActivity) "Thu gọn" else "Xem tất cả") }
            }
        }
        ReferenceCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                val timeline = activities.map { Triple(it.performedAt, it.title, it.note) } +
                    surveys.map { s ->
                        val cLabel = s.cropId?.let { cropNameById[it] }?.let { " · $it" }.orEmpty()
                        Triple(
                            s.observedAt,
                            "Khảo sát thửa đất$cLabel",
                            s.health()?.let { score -> "$score% · ${healthLabel(score)}" }.orEmpty()
                        )
                    }
                if (timeline.isEmpty()) Text("Chưa có hoạt động nào.", color = colors.muted, fontSize = 12.sp)
                val visible = timeline.sortedByDescending { it.first }.let { if (showAllActivity) it else it.take(5) }
                visible.forEachIndexed { index, entry ->
                    if (index > 0) HorizontalDivider(color = colors.border)
                    FieldTimelineRow(entry.second, fieldDate(entry.first), entry.third, Icons.Outlined.Eco)
                }
            }
        }
    }
    if (mapOpen) {
        Dialog(onDismissRequest = { mapOpen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(land.name, fontWeight = FontWeight.Bold, color = colors.text, fontSize = 19.sp)
                        Text("${number(land.area)} m²", color = colors.muted, fontSize = 11.sp)
                    }
                    IconButton(onClick = { mapOpen = false }) { Icon(Icons.Outlined.Close, "Đóng bản đồ", tint = colors.text) }
                }
                FieldTerrainView(camera, photo, bounds, mapValues, overlay, selectedZone, Modifier.fillMaxWidth().weight(1f),
                    onZone = { selectedZone = it }, onExpand = { mapOpen = false }, onToggle = { overlay = !overlay },
                    onBounds = { boundsDialog = true }, layerTitle = layerTitle, expanded = true,
                    gridRows = displayRows, gridCols = displayCols, onGridSizeChange = ::changeGridDims,
                    cropColors = cropColors, cropLabels = cropLabels, cropLegend = cropLegend)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReferenceChip("Sức khỏe", !moistureLayer && !cropLayer, { changeLayer(false) }, Modifier.weight(1f))
                    ReferenceChip("Độ ẩm", moistureLayer, { changeLayer(true) }, Modifier.weight(1f))
                    ReferenceChip("Cây trồng", cropLayer, { changeCropLayer() }, Modifier.weight(1f))
                }
                val zoneSummary = if (selectedZone >= 0) {
                    if (cropLayer) {
                        val cropName = cropIdName(zoneCells.getOrNull(selectedZone)) ?: "Chưa gán cây"
                        "Khu ${terrainZoneName(selectedZone, displayCols)} · $layerTitle · $cropName"
                    } else {
                        val score = mapValues.getOrNull(selectedZone)?.let(::formatSurveyValue) ?: "Chưa có số đo"
                        "Khu ${terrainZoneName(selectedZone, displayCols)} · $layerTitle · $score"
                    }
                } else if (cropLayer) "Chạm vào một khu để xem loại cây được gán."
                else "Chạm vào một khu để xem số đo."
                Text(zoneSummary, color = colors.text, fontSize = 12.sp)
            }
        }
    }
    if (boundsDialog) SurveyBoundsDialog(photo, bounds, initialRows = gridRows, initialCols = gridCols, plotAreaM2 = land.area.toLong(), onDismiss = { boundsDialog = false }, onSave = ::saveBounds)
    if (splitDialog && onSplitPlot != null) {
        val occupiedArea = plantings.filter { it.status == "ACTIVE" || it.status == "PLANNED" }.sumOf { it.areaM2x100 }
        SplitPlotDialog(
            land = land,
            occupiedAreaM2x100 = occupiedArea,
            saving = saving,
            onDismiss = { splitDialog = false },
            onConfirm = { parts ->
                onSplitPlot(parts)
                splitDialog = false
            }
        )
    }
    if (photoOpen) {
        Dialog(onDismissRequest = { photoOpen = false }) {
            Column(Modifier.fillMaxWidth().farmGlass(colors).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ảnh ${land.name}", color = colors.text, fontWeight = FontWeight.Bold)
                FieldPhoto(land, Modifier.fillMaxWidth().aspectRatio(1.2f).clip(RoundedCornerShape(12.dp)))
                TextButton(onClick = { photoOpen = false }, modifier = Modifier.align(Alignment.End)) { Text("Đóng") }
            }
        }
    }
    deletingId?.let { id ->
        AlertDialog(
            onDismissRequest = { if (!deleting) deletingId = null },
            title = { Text("Xóa khảo sát này?") },
            text = { Text("Điểm của lần khảo sát này sẽ được bỏ khỏi bản đồ và biểu đồ.") },
            dismissButton = { TextButton(onClick = { deletingId = null }, enabled = !deleting) { Text("Hủy") } },
            confirmButton = {
                TextButton(enabled = !deleting, onClick = {
                    deleting = true
                    scope.launch {
                        try {
                            deleteSurvey(id)
                            if (selectedVisit == id) selectedVisit = null
                            deletingId = null
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            android.widget.Toast.makeText(context, "Chưa xóa được khảo sát", android.widget.Toast.LENGTH_SHORT).show()
                        } finally {
                            deleting = false
                        }
                    }
                }) { Text("Xóa") }
            }
        )
    }
    when (dialog) {
        "survey" -> SurveyDialog(
            surveys = surveys,
            cropChoices = cropChoices,
            initialCropId = surveyInitialCropId,
            initialRows = gridRows,
            initialCols = gridCols,
            plotAreaM2 = land.area.toLong(),
            startInMoisture = moistureLayer,
            dismiss = { dialog = "" },
            save = saveSurvey,
            onSaved = { moisture, savedCropId, savedRows, savedCols ->
                selectedVisit = null
                if (!moisture) selectedCropId = savedCropId
                changeGridDims(savedRows, savedCols)
                changeLayer(moisture)
                tab = 2
                dialog = ""
            }
        )
        "zones" -> saveCropZones?.let { save ->
            CropZoneDialog(
                rows = gridRows,
                cols = gridCols,
                plotAreaM2 = land.area.toLong(),
                cropChoices = cropChoices,
                cropColorById = cropColorById,
                initialCells = zoneCells,
                onDismiss = { dialog = "" },
                onSave = { cells -> save(gridRows, gridCols, cells) }
            )
        }
        "water", "task", "water-plan" -> FieldWorkDialog(
            task = dialog != "water",
            initialTitle = if (dialog == "water-plan") "Tưới nước" else "",
            saving = saving,
            dismiss = { dialog = "" },
            water = { minutes, note -> water(minutes, note) { dialog = "" } },
            addTask = { title, date -> addTask(title, date) { dialog = "" } }
        )

    }
    plantingQrId?.let { id ->
        PlantingOriginQrDialog(farmId, id) { plantingQrId = null }
    }
}

@Composable
private fun CropZoneDialog(
    rows: Int,
    cols: Int,
    plotAreaM2: Long,
    cropChoices: List<Pair<String, String>>,
    cropColorById: Map<String, Color>,
    initialCells: List<String?>,
    onDismiss: () -> Unit,
    onSave: suspend (List<String?>) -> Outcome<Unit>
) {
    val colors = FarmColors
    val scope = rememberCoroutineScope()
    val zoneCount = rows * cols
    val gridProblem = FarmZoningPolicy.gridError(plotAreaM2, rows, cols)
    val palette = listOf(
        Color(0xFF2E7D32), Color(0xFFF9A825), Color(0xFF1565C0), Color(0xFF6A1B9A),
        Color(0xFFC62828), Color(0xFF00838F), Color(0xFF6D4C41), Color(0xFF558B2F)
    )
    var brush by rememberSaveable(rows, cols) { mutableStateOf(cropChoices.firstOrNull()?.first.orEmpty()) }
    var cells by remember(rows, cols, initialCells) { mutableStateOf(List(zoneCount) { initialCells.getOrNull(it) }) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Gán cây cho khu (${rows}×${cols})") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Chọn loại cây rồi chạm vào khu để gán. Chạm lại khu đã gán cùng cây để bỏ gán.", fontSize = 11.sp, color = colors.muted)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReferenceChip("Bỏ gán", brush.isEmpty(), { brush = ""; error = "" })
                    cropChoices.forEach { (id, name) ->
                        val color = cropColorById[id] ?: palette[0]
                        val selected = brush == id
                        Row(
                            Modifier.clip(CircleShape)
                                .background(if (selected) color.copy(alpha = .24f) else colors.soft)
                                .clickable { brush = id; error = "" }
                                .heightIn(min = 40.dp).padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                            Text(name, fontSize = 11.sp, color = colors.text, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                        }
                    }
                }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(rows) { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(cols) { col ->
                                val index = row * cols + col
                                val assigned = cells.getOrNull(index)
                                val cropName = assigned?.let { id -> cropChoices.firstOrNull { it.first == id }?.second ?: "Cây trồng" }
                                val color = assigned?.let { cropColorById[it] ?: palette[0] }
                                Column(
                                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(9.dp))
                                        .background(color?.copy(alpha = .30f) ?: colors.soft)
                                        .clickable {
                                            val next = cells.toMutableList()
                                            next[index] = when {
                                                brush.isEmpty() -> null
                                                assigned == brush -> null
                                                else -> brush
                                            }
                                            cells = next
                                            error = ""
                                        }
                                        .padding(horizontal = 3.dp, vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text("Khu ${terrainZoneName(index, cols)}", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                                    Text(cropName ?: "Trống", fontSize = 9.sp, color = if (cropName != null) colors.text else colors.muted, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Text("${cells.count { it != null }}/$zoneCount khu đã gán cây", fontSize = 11.sp, color = colors.muted)
                Text(
                    "Mỗi khu ≈ ${decimalText(plotAreaM2 * 100 / zoneCount, 2)} m² (tối thiểu ${FarmZoningPolicy.MIN_ZONE_AREA_M2} m²/khu).",
                    fontSize = 11.sp, color = colors.muted
                )
                if (gridProblem != null) Text(gridProblem, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && gridProblem == null, onClick = {
                saving = true
                scope.launch {
                    try {
                        when (val outcome = onSave(cells)) {
                            is Outcome.Ok -> onDismiss()
                            is Outcome.Rejected -> error = outcome.reasons.joinToString("\n").ifBlank { "Không lưu được. Vui lòng thử lại." }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        error = "Không lưu được. Vui lòng thử lại."
                    } finally {
                        saving = false
                    }
                }
            }) { Text(if (saving) "Đang lưu…" else "Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Hủy") } }
    )
}

@Composable
private fun FieldActionButton(label: String, planting: PlantingSummary?, start: () -> Unit, action: () -> Unit) {
    if (planting == null) {
        Text("Tạo vụ trồng để gắn công việc và lần tưới với thửa này.", fontSize = 12.sp, color = FarmColors.muted)
        TextButton(onClick = start) { Text("Tạo vụ trồng") }
    } else {
        Button(onClick = action) { Text(label) }
    }
}

@Composable
private fun FieldTimelineRow(title: String, time: String, note: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        ReferenceIcon(icon, FarmColors.accent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(time, fontSize = 11.sp, color = FarmColors.muted)
            if (note.isNotBlank()) Text(note, fontSize = 11.sp, color = FarmColors.muted)
        }
    }
}

@Composable
private fun FieldHealth(values: List<FieldSurveyEntity>, title: String = "Chỉ số sức khỏe cây") {
    val points = values.take(8).mapNotNull { item -> item.health()?.let { item.observedAt to it } }.reversed()
    val colors = FarmColors
    val latest = points.lastOrNull()?.second
    val delta = points.getOrNull(points.size - 2)?.let { latest?.minus(it.second) }
    Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    if (latest == null) {
        Text("Chưa có khảo sát để tính chỉ số.", color = colors.muted, fontSize = 12.sp)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.widthIn(min = 88.dp)) {
            Text("$latest%", fontSize = 29.sp, fontWeight = FontWeight.Bold, color = colors.text)
            Text(healthLabel(latest), fontSize = 12.sp, color = colors.accent)
            delta?.let { Text("${if (it >= 0) "+" else ""}$it điểm so với lần trước", fontSize = 10.sp, color = colors.muted) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(Modifier.fillMaxWidth().height(78.dp)) {
                for (line in 0..2) {
                    val y = size.height * line / 2f
                    drawLine(colors.border, Offset(0f, y), Offset(size.width, y), strokeWidth = .7.dp.toPx())
                }
                val margin = 3.dp.toPx()
                val offsets = points.mapIndexed { index, value ->
                    val x = if (points.size == 1) size.width / 2 else margin + (size.width - 2 * margin) * index / points.lastIndex
                    Offset(x, (size.height - margin) * (1f - value.second / 100f) + margin / 2)
                }
                if (offsets.size > 1) {
                    val path = Path().apply {
                        moveTo(offsets.first().x, offsets.first().y)
                        offsets.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    val area = Path().apply {
                        addPath(path)
                        lineTo(offsets.last().x, size.height)
                        lineTo(offsets.first().x, size.height)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(colors.accent.copy(alpha = .42f), colors.accent.copy(alpha = .03f))))
                    drawPath(path, colors.accent, style = Stroke(width = 2.dp.toPx()))
                }
                offsets.forEach { drawCircle(colors.accent, 2.8.dp.toPx(), it) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fieldDate(points.first().first, shortFieldDate), fontSize = 10.sp, color = colors.muted)
                if (points.size > 1) Text(fieldDate(points.last().first, shortFieldDate), fontSize = 10.sp, color = colors.muted)
            }
        }
    }
    Text("Trung bình các ô có điểm, theo lần khảo sát.", color = colors.muted, fontSize = 10.sp)
}

private fun formatSurveyValue(value: Double): String =
    if (value == value.toInt().toDouble()) "${value.toInt()}%"
    else String.format(java.util.Locale.forLanguageTag("vi-VN"), "%.1f%%", value)

@Composable
private fun SurveyDialog(
    surveys: List<FieldSurveyEntity>,
    cropChoices: List<Pair<String, String>>,
    initialCropId: String?,
    initialRows: Int,
    initialCols: Int,
    plotAreaM2: Long,
    startInMoisture: Boolean,
    dismiss: () -> Unit,
    save: suspend (List<Int?>, List<Double?>, String, Long?, String?, Int, Int) -> Outcome<Unit>,
    onSaved: (Boolean, String?, Int, Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    val colors = FarmColors
    val defaultCropId = initialCropId?.takeIf { id -> cropChoices.any { it.first == id } }
        ?: if (!startInMoisture) cropChoices.firstOrNull()?.first else null
    val fallbackGrid = FarmZoningPolicy.autoGrid(plotAreaM2) ?: ZoneGrid(2, 2)
    val startGrid = if (FarmZoningPolicy.gridError(plotAreaM2, initialRows, initialCols) == null) {
        ZoneGrid(initialRows.coerceIn(2, 6), initialCols.coerceIn(2, 6))
    } else fallbackGrid
    var moistureMode by rememberSaveable { mutableStateOf(startInMoisture) }
    var chosenCropId by rememberSaveable { mutableStateOf(defaultCropId) }
    var gridRows by rememberSaveable { mutableIntStateOf(startGrid.rows) }
    var gridCols by rememberSaveable { mutableIntStateOf(startGrid.cols) }
    val zoneCount = gridRows * gridCols
    var scoresDraft by rememberSaveable { mutableStateOf(List(zoneCount) { "" }) }
    var moistureDraft by rememberSaveable { mutableStateOf(List(zoneCount) { "" }) }
    var quickScore by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var estimated by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    fun resizeDraft(nextRows: Int, nextCols: Int): Boolean {
        val r = nextRows.coerceIn(FarmZoningPolicy.MIN_GRID_SIDE, FarmZoningPolicy.MAX_GRID_SIDE)
        val c = nextCols.coerceIn(FarmZoningPolicy.MIN_GRID_SIDE, FarmZoningPolicy.MAX_GRID_SIDE)
        val problem = FarmZoningPolicy.gridError(plotAreaM2, r, c)
        if (problem != null) {
            error = problem
            return false
        }
        val nextCount = r * c
        scoresDraft = List(nextCount) { i -> scoresDraft.getOrElse(i) { "" } }
        moistureDraft = List(nextCount) { i -> moistureDraft.getOrElse(i) { "" } }
        gridRows = r
        gridCols = c
        error = ""
        return true
    }

    val previous = remember(surveys, chosenCropId, moistureMode) {
        if (!moistureMode && chosenCropId != null) {
            surveys.firstOrNull { it.cropId == chosenCropId && it.scores().any { s -> s != null } }
                ?: surveys.firstOrNull()
        } else {
            surveys.firstOrNull()
        }
    }
    val values = if (moistureMode) moistureDraft else scoresDraft
    AlertDialog(
        onDismissRequest = { if (!saving) dismiss() },
        title = { Text("Khảo sát thửa đất") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReferenceChip("Sức khỏe cây", !moistureMode, { moistureMode = false; if (chosenCropId == null) chosenCropId = cropChoices.firstOrNull()?.first }, Modifier.weight(1f))
                    ReferenceChip("Độ ẩm đất", moistureMode, { moistureMode = true }, Modifier.weight(1f))
                }
                if (cropChoices.isNotEmpty()) {
                    Text("Loại cây trồng", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (moistureMode) {
                            ReferenceChip("Toàn thửa", chosenCropId == null, { chosenCropId = null }, Modifier.widthIn(min = 78.dp))
                        }
                        cropChoices.forEach { (id, name) ->
                            ReferenceChip(name, chosenCropId == id, { chosenCropId = id }, Modifier.widthIn(min = 72.dp))
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(colors.soft).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Hàng", fontSize = 11.sp, color = colors.muted, modifier = Modifier.padding(start = 4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { resizeDraft(gridRows - 1, gridCols) }, enabled = gridRows > 2, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Outlined.Remove, "Giảm hàng", Modifier.size(14.dp))
                            }
                            Text("$gridRows", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            IconButton(
                                onClick = { resizeDraft(gridRows + 1, gridCols) },
                                enabled = gridRows < FarmZoningPolicy.MAX_GRID_SIDE &&
                                    FarmZoningPolicy.gridError(plotAreaM2, gridRows + 1, gridCols) == null,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Outlined.Add, "Tăng hàng", Modifier.size(14.dp))
                            }
                        }
                    }
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(colors.soft).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Cột", fontSize = 11.sp, color = colors.muted, modifier = Modifier.padding(start = 4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { resizeDraft(gridRows, gridCols - 1) }, enabled = gridCols > 2, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Outlined.Remove, "Giảm cột", Modifier.size(14.dp))
                            }
                            Text("$gridCols", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            IconButton(
                                onClick = { resizeDraft(gridRows, gridCols + 1) },
                                enabled = gridCols < FarmZoningPolicy.MAX_GRID_SIDE &&
                                    FarmZoningPolicy.gridError(plotAreaM2, gridRows, gridCols + 1) == null,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Outlined.Add, "Tăng cột", Modifier.size(14.dp))
                            }
                        }
                    }
                }
                Text(
                    if (moistureMode) "Nhập phần trăm độ ẩm đã đo ở từng vùng ($zoneCount ô). Ví dụ 26,7."
                    else "Chấm sức khỏe cây từ 0–100 cho từng khu ($zoneCount ô) hoặc chấm nhanh toàn bộ.",
                    fontSize = 12.sp
                )
                Text(
                    "Mỗi khu tối thiểu ${FarmZoningPolicy.MIN_ZONE_AREA_M2} m² — thửa ${number(plotAreaM2.toInt())} m² tối đa ${FarmZoningPolicy.maxZones(plotAreaM2)} khu (≈ ${decimalText(plotAreaM2 * 100 / zoneCount, 2)} m²/khu).",
                    fontSize = 10.sp,
                    color = colors.muted
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = quickScore,
                        onValueChange = { input ->
                            quickScore = if (moistureMode) input.replace(',', '.').filter { it.isDigit() || it == '.' }.take(5)
                            else input.filter(Char::isDigit).take(3)
                        },
                        label = { Text(if (moistureMode) "Áp dụng nhanh (%)" else "Điểm nhanh (0–100)", fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = if (moistureMode) KeyboardType.Decimal else KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        val valid = if (moistureMode) quickScore.toDoubleOrNull()?.let { it in 0.0..100.0 } == true
                        else quickScore.toIntOrNull()?.let { it in 0..100 } == true
                        if (valid) {
                            val filled = List(zoneCount) { quickScore }
                            if (moistureMode) moistureDraft = filled else scoresDraft = filled
                            error = ""
                        } else {
                            error = "Nhập giá trị hợp lệ từ 0 đến 100 để áp dụng."
                        }
                    }) { Text("Áp dụng") }
                }
                if (previous != null) TextButton(onClick = {
                    val pr = previous.normalizedRows()
                    val pc = previous.normalizedCols()
                    if (resizeDraft(pr, pc)) {
                        if (moistureMode) moistureDraft = List(pr * pc) { previous.moisture().getOrNull(it)?.toString().orEmpty() }
                        else scoresDraft = List(pr * pc) { previous.scores().getOrNull(it)?.toString().orEmpty() }
                    }
                }) { Text("Dùng số liệu lần trước (${previous.normalizedRows()}×${previous.normalizedCols()})") }
                Column(
                    Modifier.fillMaxWidth().then(if (gridCols >= 4) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(gridRows) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(gridCols) { col ->
                                val index = row * gridCols + col
                                val fieldModifier = if (gridCols >= 4) Modifier.width(68.dp) else Modifier.weight(1f)
                                OutlinedTextField(
                                    values.getOrElse(index) { "" },
                                    { input ->
                                        val clean = if (moistureMode) input.replace(',', '.').filter { it.isDigit() || it == '.' }.take(5)
                                        else input.filter(Char::isDigit).take(3)
                                        val changed = List(zoneCount) { i -> values.getOrElse(i) { "" } }
                                            .toMutableList().apply { set(index, clean) }
                                        if (moistureMode) moistureDraft = changed else scoresDraft = changed
                                    },
                                    label = { Text(terrainZoneName(index, gridCols), fontSize = 11.sp) },
                                    modifier = fieldModifier,
                                    keyboardOptions = KeyboardOptions(keyboardType = if (moistureMode) KeyboardType.Decimal else KeyboardType.Number),
                                    singleLine = true
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(estimated, { estimated = it.filter(Char::isDigit).take(8) }, label = { Text("Sản lượng dự kiến (kg)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it.take(240) }, label = { Text("Ghi chú khảo sát") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                val scores = List(zoneCount) { i -> scoresDraft.getOrElse(i) { "" }.toIntOrNull() }
                val moisture = List(zoneCount) { i -> moistureDraft.getOrElse(i) { "" }.toDoubleOrNull() }
                if (moistureDraft.indices.any { it < zoneCount && moistureDraft[it].isNotBlank() && moisture[it] == null } ||
                    scores.any { it != null && it !in 0..100 } || moisture.any { it != null && it !in 0.0..100.0 } ||
                    (scores.all { it == null } && moisture.all { it == null })
                ) {
                    error = "Nhập ít nhất một số đo hoặc điểm hợp lệ từ 0 đến 100."
                    return@TextButton
                }
                saving = true
                scope.launch {
                    try {
                        when (val outcome = save(scores, moisture, note, estimated.toLongOrNull(), chosenCropId, gridRows, gridCols)) {
                            is Outcome.Ok -> onSaved(
                                moisture.any { it != null } && (moistureMode || scores.all { it == null }),
                                chosenCropId,
                                gridRows,
                                gridCols
                            )
                            is Outcome.Rejected -> error = outcome.reasons.joinToString("\n")
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        error = "Không lưu được khảo sát. Vui lòng thử lại."
                    } finally {
                        saving = false
                    }
                }
            }) { Text(if (saving) "Đang lưu…" else "Lưu khảo sát") }
        },
        dismissButton = { TextButton(onClick = dismiss, enabled = !saving) { Text("Hủy") } }
    )
}

@Composable
private fun FieldWorkDialog(
    task: Boolean,
    initialTitle: String,
    saving: Boolean,
    dismiss: () -> Unit,
    water: (Int, String) -> Unit,
    addTask: (String, Long) -> Unit
) {
    var text by rememberSaveable(initialTitle) { mutableStateOf(initialTitle) }
    var minutes by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(today()) }
    AlertDialog(
        onDismissRequest = { if (!saving) dismiss() },
        title = { Text(if (task) "Lên lịch công việc" else "Ghi lần tưới") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (task) DateField("Ngày thực hiện", date) { date = it }
                else OutlinedTextField(
                    minutes, { minutes = it.filter(Char::isDigit).take(4) },
                    label = { Text("Thời lượng (phút)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(text, { text = it.take(240) }, label = { Text(if (task) "Tên công việc" else "Ghi chú tưới (tùy chọn)") })
            }
        },
        confirmButton = {
            val duration = minutes.toIntOrNull()?.takeIf { it in 1..1440 }
            TextButton(enabled = !saving && (if (task) text.isNotBlank() else duration != null), onClick = {
                if (task) {
                    val dueAt = LocalDate.parse(date, taskDate).atTime(LocalTime.of(9, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    addTask(text, dueAt)
                } else if (duration != null) water(duration, text)
            }) { Text(if (saving) "Đang lưu…" else "Lưu") }
        },
        dismissButton = { TextButton(onClick = dismiss, enabled = !saving) { Text("Hủy") } }
    )
}
