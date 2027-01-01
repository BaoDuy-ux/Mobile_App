package com.example.agriculture_management.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.agriculture_management.data.local.dao.ReminderRow
import com.example.agriculture_management.data.repository.FarmRecordStatus
import com.example.agriculture_management.domain.model.CropOption
import com.example.agriculture_management.domain.model.PlantingSummary
import com.example.agriculture_management.feature.operations.FarmOperationsUiState
import com.example.agriculture_management.feature.operations.FarmOperationsViewModel
import com.example.agriculture_management.feature.operations.activityTypeToFarmLogKind
import com.example.agriculture_management.platform.file.CropImageStore
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private val activityColors: List<Color>
    @Composable get() = listOf(Forest, Coral, Violet, Color(0xFF63A28A), Color(0xFF5C9EA0))
private val activityIcons = listOf(
    Icons.Outlined.Eco,
    Icons.Outlined.ShoppingCart,
    Icons.Outlined.AccountBalanceWallet,
    Icons.Outlined.WaterDrop,
    Icons.Outlined.HealthAndSafety
)

private val viDateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val viMonthFormatter = DateTimeFormatter.ofPattern("MM/yyyy")
private val careCategoryOptions = listOf("Tưới nước", "Bón phân", "Phun thuốc", "Chăm sóc khác")

private fun careCategoryToActivityType(category: String): String = when (category) {
    "Tưới nước" -> "WATER"
    "Bón phân" -> "FERTILIZE"
    "Phun thuốc" -> "SPRAY"
    else -> "CARE"
}

private fun activityTypeToCareCategory(type: String): String = when (type.trim().uppercase()) {
    "WATER", "WATERING" -> "Tưới nước"
    "FERTILIZE" -> "Bón phân"
    "SPRAY" -> "Phun thuốc"
    else -> "Chăm sóc khác"
}

private fun formatEpochDate(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().format(viDateFormatter)

private fun formatEpochMonth(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().format(viMonthFormatter)

fun buildRoomLogs(opsState: FarmOperationsUiState): List<FarmLog> {
    val merged = mutableListOf<Pair<Long, FarmLog>>()

    opsState.activities
        .filterNot { it.type.equals("HARVEST", ignoreCase = true) }
        .forEach { act ->
            val kind = activityTypeToFarmLogKind(act.type)
            merged += act.performedAt to FarmLog(
                title = act.title,
                detail = "${act.plotName} • ${act.cropName}" +
                    if (act.note.isNotBlank()) " — ${act.note}" else "",
                date = formatEpochDate(act.performedAt),
                kind = kind,
                amount = 0,
                plotId = act.plotId,
                sourceId = act.id,
                activityType = act.type,
                activityNote = act.note,
                activityPerformedAt = act.performedAt,
                canEditCare = true,
                photoUri = act.photoUri
            )
        }

    opsState.harvests.forEach { harv ->
        merged += harv.harvestedAt to FarmLog(
            title = "Thu hoạch ${harv.cropName.lowercase()}",
            detail = harv.plotName + if (harv.note.isNotBlank()) " • ${harv.note}" else "",
            date = formatEpochDate(harv.harvestedAt),
            kind = 0,
            amount = (harv.quantityGrams / 1000L).toInt(),
            plotId = harv.plotId,
            photoUri = harv.photoUri,
            lotId = harv.lotId.orEmpty()
        )
    }

    opsState.sales.filter { it.status == FarmRecordStatus.POSTED }.forEach { sale ->
        val customer = sale.customerName?.takeIf { it.isNotBlank() } ?: "Khách lẻ"
        merged += sale.soldAt to FarmLog(
            title = "Bán nông sản ($customer)",
            detail = "Đơn hàng #${sale.id.takeLast(5).uppercase()}",
            date = formatEpochDate(sale.soldAt),
            kind = 1,
            amount = sale.totalVnd.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            sourceId = sale.id,
            canVoid = true
        )
    }

    opsState.expenses.filter { it.status == FarmRecordStatus.POSTED }.forEach { exp ->
        merged += exp.paidAt to FarmLog(
            title = exp.description,
            detail = "Danh mục: ${exp.category}",
            date = formatEpochDate(exp.paidAt),
            kind = 2,
            amount = exp.amountVnd.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            sourceId = exp.id,
            canVoid = true
        )
    }

    return merged.sortedByDescending { it.first }.map { it.second }
}

@Composable
fun LogCard(
    log: FarmLog,
    onVoid: (() -> Unit)? = null,
    onEditCare: (() -> Unit)? = null,
    onDeleteCare: (() -> Unit)? = null,
    onQr: (() -> Unit)? = null
) {
    FarmCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!log.photoUri.isNullOrBlank()) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Pale)) {
                    UriPhoto(
                        uriString = log.photoUri,
                        contentDescription = log.title,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        IconTile(activityIcons[log.kind.coerceIn(0, 4)], activityColors[log.kind.coerceIn(0, 4)])
                    }
                }
            } else {
                IconTile(activityIcons[log.kind.coerceIn(0, 4)], activityColors[log.kind.coerceIn(0, 4)])
            }
            Column(Modifier.weight(1f)) {
                Text(log.title, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                Text(log.detail, fontSize = 11.sp, color = Muted)
                Text(log.date, fontSize = 10.sp, color = Muted)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (log.amount != 0) {
                    val amountText = when (log.kind) {
                        0 -> "+${number(log.amount)} kg"
                        1 -> "+${number(log.amount)} đ"
                        2 -> "-${number(log.amount)} đ"
                        else -> "${number(log.amount)}"
                    }
                    val amountColor = when (log.kind) {
                        0, 1 -> Forest
                        2 -> Coral
                        else -> Ink
                    }
                    Text(amountText, color = amountColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
                if (log.canVoid && onVoid != null) {
                    TextButton(
                        onClick = onVoid,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.heightIn(min = 24.dp)
                    ) {
                        Text("Hủy", fontSize = 11.sp, color = Coral)
                    }
                }
                if (onQr != null) {
                    TextButton(
                        onClick = onQr,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.heightIn(min = 24.dp)
                    ) {
                        Text("Mã QR", fontSize = 11.sp, color = Forest)
                    }
                }
                if (log.canEditCare && (onEditCare != null || onDeleteCare != null)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onEditCare != null) {
                            IconButton(
                                onClick = onEditCare,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Outlined.Edit, "Sửa nhật ký", tint = Forest, modifier = Modifier.size(16.dp))
                            }
                        }
                        if (onDeleteCare != null) {
                            IconButton(
                                onClick = onDeleteCare,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, "Xóa nhật ký", tint = Coral, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QuickActionScreen(back: () -> Unit, go: (Screen) -> Unit, record: (Int) -> Unit) {
    Page("Ghi nhanh", back) {
        val names = listOf("Thu hoạch", "Bán hàng", "Chi phí", "Nhật ký")
        listOf(0..1, 2..3).forEach { indices ->
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                indices.forEach { index ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(FarmColors.surface)
                            .clickable { record(index) }.padding(vertical = 30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        IconTile(
                            if (index == 3) Icons.Outlined.EditNote else activityIcons[index],
                            if (index == 3) Violet else activityColors[index],
                            54
                        )
                        Text(names[index], fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 15.dp))
                    }
                }
            }
        }
        Section("Thao tác khác")
        FarmCard(Modifier) {
            MenuRow(Icons.Outlined.AddBusiness, "Thêm thửa đất") { go(Screen.AddLand) }; HorizontalDivider(color = Line)
            MenuRow(Icons.Outlined.Eco, "Quản lý loại cây trồng") { go(Screen.Crops) }; HorizontalDivider(color = Line)
            MenuRow(Icons.Outlined.Spa, "Thêm vụ trồng") { go(Screen.AddPlanting) }; HorizontalDivider(color = Line)
            MenuRow(Icons.Outlined.Inventory2, "Quản lý kho") { go(Screen.Inventory) }; HorizontalDivider(color = Line)
            MenuRow(Icons.Outlined.NotificationsNone, "Nhắc việc") { go(Screen.Reminders) }
        }
    }
}

@Composable
fun LogsScreen(
    state: FarmState,
    back: () -> Unit,
    operationsViewModel: FarmOperationsViewModel? = null,
    farmId: String = "",
    add: () -> Unit
) {
    val opsState = operationsViewModel?.uiState?.collectAsState()?.value
    val sourceLogs = remember(opsState, state.logs.toList()) {
        if (opsState != null) buildRoomLogs(opsState) else state.logs.toList()
    }
    val availableMonths = remember(sourceLogs) {
        val currentMonth = LocalDate.now().format(viMonthFormatter)
        val extracted = sourceLogs.mapNotNull { row ->
            if (row.date.length >= 7) row.date.takeLast(7) else null
        }.distinct()
        listOf("Tất cả") + (listOf(currentMonth) + extracted).distinct()
    }

    var filter by rememberSaveable { mutableStateOf("Tất cả") }
    var month by rememberSaveable { mutableStateOf("Tất cả") }
    if (month !in availableMonths) month = "Tất cả"
    var voidTarget by remember { mutableStateOf<FarmLog?>(null) }
    var editCareTarget by remember { mutableStateOf<FarmLog?>(null) }
    var deleteCareTarget by remember { mutableStateOf<FarmLog?>(null) }
    var qrLotId by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize()) {
        Page("Nhật ký", back) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    ChooseField("Hoạt động", listOf("Tất cả", "Thu hoạch", "Bán hàng", "Chi phí", "Chăm sóc"), filter) { filter = it }
                }
                Box(Modifier.weight(1f)) {
                    ChooseField("Thời gian", availableMonths, month) { month = it }
                }
            }
            val rows = sourceLogs.filter {
                (month == "Tất cả" || it.date.endsWith(month)) &&
                    (filter == "Tất cả" || when (filter) {
                        "Thu hoạch" -> it.kind == 0
                        "Bán hàng" -> it.kind == 1
                        "Chi phí" -> it.kind == 2
                        else -> it.kind >= 3
                    })
            }
            rows.forEach { row ->
                val allowCare = operationsViewModel != null && row.canEditCare && row.sourceId.isNotBlank()
                LogCard(
                    log = row,
                    onVoid = if (operationsViewModel != null && row.canVoid && row.sourceId.isNotBlank()) {
                        { voidTarget = row }
                    } else null,
                    onEditCare = if (allowCare) { { editCareTarget = row } } else null,
                    onDeleteCare = if (allowCare) { { deleteCareTarget = row } } else null,
                    onQr = if (farmId.isNotBlank() && row.kind == 0 && row.lotId.isNotBlank()) {
                        { qrLotId = row.lotId }
                    } else null
                )
                Spacer(Modifier.height(12.dp))
            }
            if (rows.isEmpty()) {
                Text("Chưa có hoạt động nào trong thời gian này.", color = Muted, modifier = Modifier.padding(vertical = 40.dp))
            }
            Spacer(Modifier.height(60.dp))
        }
        FloatingActionButton(
            onClick = add,
            containerColor = Forest,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp)
        ) { Icon(Icons.Outlined.Add, "Thêm hoạt động") }
    }

    voidTarget?.let { target ->
        val isSale = target.kind == 1
        AlertDialog(
            onDismissRequest = { voidTarget = null },
            title = { Text(if (isSale) "Hủy phiếu bán hàng?" else "Hủy khoản chi phí?") },
            text = {
                Text(
                    if (isSale) "Hủy \"${target.title}\" (${number(target.amount)} đ) sẽ hoàn lại số lượng nông sản đã xuất vào đúng lô trong kho và trừ khỏi doanh thu."
                    else "Hủy khoản chi phí \"${target.title}\" (${number(target.amount)} đ)?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (isSale) operationsViewModel?.voidSale(target.sourceId)
                    else operationsViewModel?.voidExpense(target.sourceId)
                    voidTarget = null
                }) { Text("Xác nhận hủy", color = Coral) }
            },
            dismissButton = {
                TextButton(onClick = { voidTarget = null }) { Text("Đóng") }
            }
        )
    }

    editCareTarget?.let { target ->
        var editCategory by remember(target.sourceId) { mutableStateOf(activityTypeToCareCategory(target.activityType)) }
        var editTitle by remember(target.sourceId) { mutableStateOf(target.title) }
        var editNote by remember(target.sourceId) { mutableStateOf(target.activityNote) }
        var editDate by remember(target.sourceId) { mutableStateOf(target.date) }
        var editErr by remember(target.sourceId) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editCareTarget = null },
            title = { Text("Sửa nhật ký chăm sóc") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ChooseField("Loại công việc", careCategoryOptions, editCategory) { editCategory = it }
                    Field("Nội dung *", editTitle, { editTitle = it; editErr = "" }, "Ví dụ: Tưới nước buổi sáng")
                    DateField("Ngày thực hiện", editDate) { editDate = it; editErr = "" }
                    Field("Ghi chú", editNote, { editNote = it }, "Ghi chú thêm...", lines = 2)
                    if (editErr.isNotBlank()) Text(editErr, color = Coral, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsedDate = runCatching { LocalDate.parse(editDate, viDateFormatter) }.getOrNull()
                    if (editTitle.isBlank()) {
                        editErr = "Tiêu đề công việc không được để trống."
                    } else if (parsedDate == null) {
                        editErr = "Ngày không hợp lệ."
                    } else {
                        val existingTime = if (target.activityPerformedAt > 0L) {
                            Instant.ofEpochMilli(target.activityPerformedAt).atZone(ZoneId.systemDefault()).toLocalTime()
                        } else {
                            java.time.LocalTime.of(9, 0)
                        }
                        val nextEpoch = parsedDate.atTime(existingTime)
                            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        operationsViewModel?.updateCareActivity(
                            activityId = target.sourceId,
                            type = careCategoryToActivityType(editCategory),
                            title = editTitle.trim(),
                            note = editNote.trim(),
                            performedAt = nextEpoch
                        ) {
                            editCareTarget = null
                        }
                    }
                }) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { editCareTarget = null }) { Text("Hủy") }
            }
        )
    }

    qrLotId?.let { lotId ->
        LotOriginQrDialog(farmId, lotId) { qrLotId = null }
    }

    deleteCareTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCareTarget = null },
            title = { Text("Xóa nhật ký chăm sóc?") },
            text = { Text("Bạn muốn xóa nhật ký \"${target.title}\" (${target.date})? Thao tác này không thể hoàn tác.") },
            confirmButton = {
                TextButton(onClick = {
                    operationsViewModel?.deleteCareActivity(target.sourceId) {
                        deleteCareTarget = null
                    }
                }) { Text("Xóa", color = Coral) }
            },
            dismissButton = {
                TextButton(onClick = { deleteCareTarget = null }) { Text("Đóng") }
            }
        )
    }
}

@Composable
fun RecordScreen(
    kind: Int,
    state: FarmState,
    back: () -> Unit,
    plantings: List<PlantingSummary> = emptyList(),
    crops: List<CropOption> = emptyList(),
    operationsViewModel: FarmOperationsViewModel? = null,
    lands: List<Land> = state.lands,
    onCreatePlanting: (() -> Unit)? = null,
    saved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val opsState = operationsViewModel?.uiState?.collectAsState()?.value
    val activePlantings = plantings.filter { it.status == "ACTIVE" }
    val harvestablePlantings = plantings.filter { it.status == "ACTIVE" || it.status == "PLANNED" }
    val activePlotIds = activePlantings.map { it.plotId }.toSet()
    val harvestablePlotIds = harvestablePlantings.map { it.plotId }.toSet()
    val availableLands = lands.ifEmpty { state.lands }.sortedWith(
        compareByDescending<Land> { it.id in activePlotIds }
            .thenByDescending { it.id in harvestablePlotIds }
            .thenByDescending { it.area }
    )
    val availableCrops = remember(crops, opsState?.inventory) {
        if (crops.isNotEmpty()) crops
        else if (operationsViewModel == null) cropNames.map { CropOption(it, "preview", it) }
        else emptyList()
    }

    var activeKind by rememberSaveable(kind) { mutableIntStateOf(kind.coerceIn(0, 3)) }
    var selectedPlotId by rememberSaveable { mutableStateOf(availableLands.firstOrNull()?.id.orEmpty()) }
    var selectedPlantingId by rememberSaveable { mutableStateOf("") }
    val land = availableLands.firstOrNull { it.id == selectedPlotId }?.name.orEmpty()
    var crop by rememberSaveable { mutableStateOf(availableCrops.firstOrNull()?.name ?: "") }
    var title by rememberSaveable { mutableStateOf("") }
    var expiry by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var saleTotalVnd by rememberSaveable { mutableStateOf("") }
    var customerName by rememberSaveable { mutableStateOf("") }
    var expenseCategory by rememberSaveable { mutableStateOf("Vật tư") }
    var careCategory by rememberSaveable { mutableStateOf("Tưới nước") }
    var isolationDays by rememberSaveable { mutableStateOf("7") }
    var date by rememberSaveable { mutableStateOf(today()) }
    var note by rememberSaveable { mutableStateOf("") }
    var photoUri by rememberSaveable { mutableStateOf("") }
    var processingImage by remember { mutableStateOf(false) }
    var pendingCaptureUri by rememberSaveable { mutableStateOf<String?>(null) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            processingImage = true
            error = ""
            scope.launch {
                val persisted = CropImageStore.persistImageFromUri(
                    context = context,
                    sourceUri = uri,
                    targetDirName = "activity_images",
                    filePrefix = "act"
                ).getOrNull()
                processingImage = false
                if (persisted != null) photoUri = persisted
                else error = "Không thể đọc ảnh đã chọn. Vui lòng thử lại."
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val tempUri = pendingCaptureUri?.let { android.net.Uri.parse(it) }
        pendingCaptureUri = null
        if (captured && tempUri != null) {
            processingImage = true
            error = ""
            scope.launch {
                val persisted = CropImageStore.persistImageFromUri(
                    context = context,
                    sourceUri = tempUri,
                    cleanupCacheUri = true,
                    targetDirName = "activity_images",
                    filePrefix = "act"
                ).getOrNull()
                processingImage = false
                if (persisted != null) photoUri = persisted
                else error = "Không thể lưu ảnh vừa chụp."
            }
        }
    }

    LaunchedEffect(availableLands.map { it.id }) {
        if (availableLands.none { it.id == selectedPlotId }) selectedPlotId = availableLands.firstOrNull()?.id.orEmpty()
    }
    LaunchedEffect(availableCrops.map { it.name }) {
        if (availableCrops.none { it.name == crop }) crop = availableCrops.firstOrNull()?.name.orEmpty()
    }

    val saving = opsState?.saving == true
    val selectedCropIdForSale = availableCrops.firstOrNull { it.name == crop }?.id
    val saleDay = remember(date) { runCatching { LocalDate.parse(date, viDateFormatter) }.getOrNull() }
    val saleStock = remember(opsState?.stockLots, selectedCropIdForSale, saleDay, activeKind) {
        if (activeKind == 1 && opsState != null && saleDay != null)
            saleAvailability(opsState.stockLots, selectedCropIdForSale, saleDay)
        else null
    }
    val selectedCropStockKg = remember(crop, opsState?.inventory, state.products.toList()) {
        if (opsState != null) {
            opsState.inventory.firstOrNull { it.cropName == crop }?.totalKg ?: 0
        } else {
            state.products.find { it.name == crop }?.quantity ?: 0
        }
    }

    val categoryTabs = listOf(
        Triple(0, "Thu hoạch", Icons.Outlined.Eco),
        Triple(1, "Bán hàng", Icons.Outlined.ShoppingCart),
        Triple(3, "Nhật ký", Icons.Outlined.Description),
        Triple(2, "Chi phí", Icons.Outlined.AccountBalanceWallet)
    )
    val categoryColors = mapOf(
        0 to Forest,
        1 to Color(0xFF3A7BD5),
        3 to Color(0xFF2E9A74),
        2 to Coral
    )

    val recordContext = LocalContext.current
    val plotHarvestPlantings = remember(harvestablePlantings, selectedPlotId) {
        harvestablePlantings.filter { it.plotId == selectedPlotId }
            .sortedWith(compareByDescending<PlantingSummary> { it.status == "ACTIVE" }.thenBy { it.expectedHarvestOn })
    }
    LaunchedEffect(activeKind, selectedPlotId, harvestablePlantings, availableLands.map { it.id }) {
        if (activeKind == 0 && operationsViewModel != null && plotHarvestPlantings.isEmpty()) {
            val firstWithPlanting = availableLands.firstOrNull { it.id in harvestablePlotIds }
            if (firstWithPlanting != null && firstWithPlanting.id != selectedPlotId) {
                selectedPlotId = firstWithPlanting.id
            }
        }
    }
    LaunchedEffect(plotHarvestPlantings) {
        if (plotHarvestPlantings.none { it.id == selectedPlantingId }) {
            selectedPlantingId = plotHarvestPlantings.firstOrNull()?.id.orEmpty()
        }
    }
    val selectedHarvestPlanting = plotHarvestPlantings.firstOrNull { it.id == selectedPlantingId }
        ?: plotHarvestPlantings.firstOrNull()
    fun plantingChoiceLabel(p: PlantingSummary): String = buildString {
        append(p.cropName)
        append(" (")
        append(plantingArea(p.areaM2x100))
        append(" m²)")
        if (p.status == "PLANNED") append(" · Dự kiến")
    }

    ReferencePage {
        Box(Modifier.fillMaxWidth().heightIn(min = 86.dp)) {
            if (FarmColors.dark) {
                Icon(Icons.Outlined.Spa, null, Modifier.align(Alignment.CenterEnd).padding(end = 9.dp).size(51.dp), tint = FarmColors.accent)
            } else ReferenceArt(com.example.agriculture_management.R.drawable.reference_seedling, Modifier.align(Alignment.CenterEnd).size(94.dp, 84.dp))
            Column(Modifier.padding(end = 77.dp)) {
                Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = back), contentAlignment = Alignment.CenterStart) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Quay lại", tint = ReferenceText, modifier = Modifier.size(20.dp))
                }
                Box(Modifier.padding(start = 13.dp)) {
                    ReferenceTitle("Thêm nhật ký", "Ghi lại hoạt động sản xuất của bạn")
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categoryTabs.forEach { (tabKind, label, icon) ->
                val selected = activeKind == tabKind
                Column(
                    Modifier.weight(1f).height(73.dp).clip(RoundedCornerShape(15.dp))
                        .background(if (selected) FarmColors.action else FarmColors.surface)
                        .clickable { activeKind = tabKind; error = "" },
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(icon, null, Modifier.size(23.dp), tint = if (selected && tabKind == 0) Color(0xFFD8ED89) else if (selected) Color.White else categoryColors.getValue(tabKind))
                    Text(label, color = if (selected) Color.White else ReferenceText, fontSize = 11.sp, maxLines = 1)
                }
            }
        }

        HorizontalDivider(color = ReferenceLine)
        Text("Thông tin chung", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ReferenceText)
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            ReferenceFormRow("Ngày thực hiện", date, Icons.Outlined.CalendarToday, click = {
                val initial = runCatching { LocalDate.parse(date, viDateFormatter) }.getOrDefault(LocalDate.now())
                android.app.DatePickerDialog(recordContext, { _, y, m, d ->
                    date = LocalDate.of(y, m + 1, d).format(viDateFormatter)
                    error = ""
                }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
            })
            if (activeKind != 1) ReferenceFormRow(
                "Thửa đất", land.ifBlank { "Chọn thửa đất" }, Icons.Outlined.LocationOn,
                choices = availableLands.map { it.id to it.name }, onChoice = { selectedPlotId = it; error = "" }
            )
            if (activeKind == 0 && operationsViewModel != null) {
                ReferenceFormRow(
                    "Vụ / Loại cây",
                    selectedHarvestPlanting?.let(::plantingChoiceLabel) ?: "Chưa có vụ trồng",
                    Icons.Outlined.Eco,
                    choices = plotHarvestPlantings.map { it.id to plantingChoiceLabel(it) },
                    onChoice = {
                        selectedPlantingId = it
                        plotHarvestPlantings.firstOrNull { p -> p.id == it }?.let { chosen -> crop = chosen.cropName }
                        error = ""
                    }
                )
            } else if (activeKind < 2) {
                ReferenceFormRow(
                    "Loại cây trồng", crop.ifBlank { "Chọn loại cây" }, Icons.Outlined.Eco,
                    choices = availableCrops.map { it.name to it.name }, onChoice = { crop = it; error = "" }
                )
            }
        }
        if (activeKind == 0 && operationsViewModel != null && plotHarvestPlantings.isEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Thửa \"$land\" chưa có vụ trồng để thu hoạch.", color = ReferenceMuted, fontSize = 11.sp)
                if (onCreatePlanting != null) {
                    TextButton(onClick = onCreatePlanting, contentPadding = PaddingValues(0.dp)) {
                        Text("Tạo vụ trồng ngay", fontSize = 12.sp, color = ReferenceGreen)
                    }
                }
            }
        } else if (activeKind == 0 && operationsViewModel != null && selectedHarvestPlanting?.status == "PLANNED") {
            Text("Vụ đang ở trạng thái Dự kiến — sẽ tự động chuyển sang Đang trồng khi lưu thu hoạch.", color = ReferenceGreen, fontSize = 11.sp)
        }
        Text(
            when (activeKind) {
                0 -> "Số lượng thu hoạch"
                1 -> "Thông tin bán hàng"
                2 -> "Chi tiết chi phí"
                else -> "Chi tiết chăm sóc"
            }, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ReferenceText
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (activeKind == 2) ReferenceFormRow("Hạng mục", expenseCategory, Icons.Outlined.Category,
                choices = listOf("Vật tư", "Phân bón", "Hạt giống", "Nhân công", "Khác").map { it to it }, onChoice = { expenseCategory = it })
            if (activeKind == 3) ReferenceFormRow("Công việc", careCategory, Icons.Outlined.Description,
                choices = careCategoryOptions.map { it to it }, onChoice = { careCategory = it; if (title.isBlank()) title = it })
            if (activeKind >= 2) ReferenceEntry("Nội dung", title, { title = it; error = "" }, Icons.Outlined.Edit)
            if (activeKind == 3 && careCategory == "Phun thuốc") {
                ReferenceEntry(
                    "Thời gian cách ly (ngày)", isolationDays,
                    { isolationDays = it.filter(Char::isDigit).take(2); error = "" },
                    Icons.Outlined.HealthAndSafety, "ngày", numeric = true
                )
                Text("Sau khi phun, không thu hoạch trong 1–90 ngày.", color = ReferenceMuted, fontSize = 11.sp)
            }
            if (activeKind == 0) {
                ReferenceFormRow(
                    "Hạn dùng (tùy chọn)",
                    expiry.ifBlank { "Không đặt hạn dùng" },
                    Icons.Outlined.Event,
                    click = {
                        val initial = runCatching {
                            LocalDate.parse(expiry, DateTimeFormatter.ofPattern("d/M/uuuu"))
                        }.getOrElse {
                            runCatching { LocalDate.parse(date, viDateFormatter) }.getOrDefault(LocalDate.now()).plusDays(7)
                        }
                        android.app.DatePickerDialog(recordContext, { _, y, m, d ->
                            expiry = LocalDate.of(y, m + 1, d).format(viDateFormatter)
                            error = ""
                        }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
                    }
                )
                if (expiry.isNotBlank()) {
                    TextButton(
                        onClick = { expiry = ""; error = "" },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.align(Alignment.End)
                    ) { Text("Xóa hạn dùng", fontSize = 11.sp, color = ReferenceMuted) }
                }
            }
            if (activeKind < 3) ReferenceEntry(
                if (activeKind == 2) "Số tiền (VNĐ)" else "Sản lượng (kg)", amount,
                { amount = it.filter(Char::isDigit); error = "" },
                if (activeKind == 2) Icons.Outlined.AccountBalanceWallet else Icons.Outlined.Scale,
                if (activeKind == 2) "đ" else "kg", numeric = true
            )
            if (activeKind == 1) {
                if (saleStock != null) {
                    Text("Có thể bán ngày $date: ${saleStock.kg(saleStock.eligibleGrams)} kg",
                        color = ReferenceGreen, fontSize = 13.sp)
                    if (saleStock.expiredGrams > 0L) {
                        Text("Đã hết hạn: ${saleStock.kg(saleStock.expiredGrams)} kg • Không thể bán",
                            color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                } else if (opsState == null) {
                    Text("Tồn kho: $selectedCropStockKg kg", color = ReferenceGreen, fontSize = 12.sp)
                }
                ReferenceEntry("Tổng tiền bán (VNĐ)", saleTotalVnd, { saleTotalVnd = it.filter(Char::isDigit); error = "" }, Icons.Outlined.Paid, "đ", numeric = true)
                ReferenceEntry("Khách hàng (tùy chọn)", customerName, { customerName = it }, Icons.Outlined.Person)
            }
        }

        if (activeKind == 0 || activeKind == 3) {
            Text("Hình ảnh (tùy chọn)", color = ReferenceText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (photoUri.isNotBlank()) {
                    Box(Modifier.weight(1f).height(89.dp).clip(RoundedCornerShape(12.dp)).background(Pale)) {
                        UriPhoto(photoUri, "Ảnh hoạt động", Modifier.fillMaxSize()) {
                            Icon(Icons.Outlined.Image, null, Modifier.align(Alignment.Center))
                        }
                        IconButton(onClick = { photoUri = "" }, modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(28.dp).clip(CircleShape).background(Color(0xCC1E261D))) {
                            Icon(Icons.Outlined.Close, "Xóa ảnh", Modifier.size(16.dp), tint = Color.White)
                        }
                    }
                }
                Column(
                    Modifier.weight(1f).height(89.dp).clip(RoundedCornerShape(12.dp)).background(FarmColors.surface)
                        .border(1.dp, ReferenceLine, RoundedCornerShape(12.dp))
                        .clickable(enabled = !processingImage && !saving) { showPhotoSourceDialog = true },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                ) {
                    if (processingImage) CircularProgressIndicator(Modifier.size(20.dp), color = ReferenceGreen, strokeWidth = 2.dp)
                    else {
                        Icon(Icons.Outlined.CameraAlt, null, Modifier.size(22.dp), tint = ReferenceMuted)
                        Text("Thêm ảnh", fontSize = 11.sp, color = ReferenceText)
                    }
                }
                Column(
                    Modifier.weight(1f).heightIn(min = 89.dp).clip(RoundedCornerShape(12.dp)).background(FarmColors.soft).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                ) {
                    Icon(Icons.Outlined.WbSunny, null, Modifier.size(19.dp), tint = ReferenceGreen)
                    Text("Ghi lại hình ảnh giúp bạn quản lý tốt hơn", fontSize = 10.sp, lineHeight = 13.sp, color = ReferenceMuted)
                }
            }
        }
        Text("Ghi chú", color = ReferenceText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(FarmColors.surface)
                .border(1.dp, ReferenceLine, RoundedCornerShape(12.dp)).padding(horizontal = 11.dp, vertical = 8.dp)
        ) {
            BasicTextField(
                value = note, onValueChange = { if (it.length <= 200) note = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
                textStyle = androidx.compose.ui.text.TextStyle(color = ReferenceText, fontSize = 12.sp),
                cursorBrush = SolidColor(ReferenceGreen),
                decorationBox = { field ->
                    Box { if (note.isBlank()) Text("Nhập ghi chú", color = ReferenceMuted, fontSize = 12.sp); field() }
                }
            )
            Text("${note.length}/200", Modifier.align(Alignment.End), fontSize = 10.sp, color = ReferenceMuted)
        }

        if (error.isNotBlank()) {
            Text(error, color = Coral, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                if (saving || processingImage) return@Button
                val quantity = amount.trim().toIntOrNull() ?: 0
                val saleAmountLong = saleTotalVnd.trim().toLongOrNull() ?: 0L
                val parsedLocalDate = runCatching { LocalDate.parse(date, viDateFormatter) }.getOrNull()
                val expiryDay = expiry.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                    runCatching {
                        LocalDate.parse(raw, java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu")
                            .withResolverStyle(java.time.format.ResolverStyle.STRICT))
                    }.getOrNull() ?: runCatching {
                        LocalDate.parse(raw, java.time.format.DateTimeFormatter.ofPattern("d/M/uuuu")
                            .withResolverStyle(java.time.format.ResolverStyle.STRICT))
                    }.getOrNull()
                }
                val occurredAtMillis = parsedLocalDate?.let { d ->
                    val time = if (d == LocalDate.now()) LocalTime.now() else LocalTime.of(9, 0)
                    d.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }
                val effectiveHarvestCrop = if (activeKind == 0 && operationsViewModel != null) {
                    selectedHarvestPlanting?.cropName.orEmpty()
                } else crop

                when {
                    activeKind == 0 && expiry.isNotBlank() && (expiryDay == null ||
                        (parsedLocalDate != null && expiryDay < parsedLocalDate)) ->
                        error = "Hạn dùng cần đúng dd/MM/yyyy và không trước ngày thu hoạch."
                    activeKind != 1 && land.isBlank() -> error = "Vui lòng thêm và chọn thửa đất."
                    activeKind < 2 && effectiveHarvestCrop.isBlank() ->
                        error = if (activeKind == 0 && operationsViewModel != null) "Thửa \"$land\" chưa có vụ trồng để thu hoạch."
                        else "Vui lòng chọn loại nông sản."
                    activeKind < 3 && quantity <= 0 -> error = "Nhập giá trị nguyên lớn hơn 0."
                    activeKind == 1 && saleDay == null -> error = "Vui lòng chọn ngày bán hợp lệ."
                    activeKind == 1 && quantity > (saleStock?.wholeKg ?: selectedCropStockKg.toLong()) ->
                        error = "Chỉ có thể bán tối đa ${saleStock?.wholeKg ?: selectedCropStockKg} kg $crop vào ngày $date."
                    activeKind == 1 && operationsViewModel != null && saleAmountLong <= 0L ->
                        error = "Vui lòng nhập tổng tiền bán lớn hơn 0 đ."
                    activeKind == 3 && careCategory == "Phun thuốc" &&
                        isolationDays.toIntOrNull()?.let { it in 1..90 } != true ->
                        error = "Thời gian cách ly thuốc phải từ 1 đến 90 ngày."
                    activeKind >= 2 && title.isBlank() -> error = "Vui lòng nhập nội dung."
                    activeKind == 0 && selectedCropStockKg.toLong() + quantity > Int.MAX_VALUE ->
                        error = "Khối lượng vượt giới hạn cho phép."
                    else -> {
                        val finalNote = note.trim()
                        if (operationsViewModel != null) {
                            val anyPlantingOnPlot = activePlantings.firstOrNull { it.plotId == selectedPlotId }
                                ?: harvestablePlantings.firstOrNull { it.plotId == selectedPlotId }

                            when (activeKind) {
                                0 -> {
                                    val targetPlanting = selectedHarvestPlanting
                                    if (targetPlanting == null) {
                                        error = "Thửa \"$land\" chưa có vụ trồng để thu hoạch. Vui lòng thêm vụ trồng trước."
                                    } else {
                                        operationsViewModel.recordHarvest(
                                            expiresOn = expiryDay?.toString(),
                                            plantingId = targetPlanting.id,
                                            cropId = targetPlanting.cropId,
                                            quantityKg = quantity,
                                            note = finalNote,
                                            harvestedAt = occurredAtMillis,
                                            photoUri = photoUri.ifBlank { null },
                                            onSuccess = saved
                                        )
                                    }
                                }
                                1 -> {
                                    operationsViewModel.recordSale(
                                        cropName = crop,
                                        quantityKg = quantity,
                                        totalAmountVnd = saleAmountLong,
                                        customerName = customerName.ifBlank { "Khách lẻ" },
                                        soldAt = occurredAtMillis,
                                        onSuccess = saved
                                    )
                                }
                                2 -> {
                                    operationsViewModel.recordExpense(
                                        plantingId = anyPlantingOnPlot?.id,
                                        category = expenseCategory,
                                        description = title.trim(),
                                        amountVnd = quantity.toLong(),
                                        paidAt = occurredAtMillis,
                                        onSuccess = saved
                                    )
                                }
                                3 -> {
                                    if (anyPlantingOnPlot == null) {
                                        error = "Thửa \"$land\" chưa có vụ trồng đang hoạt động để gắn nhật ký."
                                    } else {
                                        val actType = careCategoryToActivityType(careCategory)
                                        operationsViewModel.recordCareActivity(
                                            plantingId = anyPlantingOnPlot.id,
                                            type = actType,
                                            title = title.trim(),
                                            note = finalNote,
                                            performedAt = occurredAtMillis,
                                            photoUri = photoUri.ifBlank { null },
                                            isolationDays = if (careCategory == "Phun thuốc") isolationDays.toIntOrNull() else null,
                                            onSuccess = saved
                                        )
                                    }
                                }
                            }
                        } else {
                            state.logs.add(
                                0,
                                FarmLog(
                                    title = when (activeKind) {
                                        0 -> "Thu hoạch ${crop.lowercase()}"
                                        1 -> "Bán ${crop.lowercase()}"
                                        else -> title.trim()
                                    },
                                    detail = if (note.isNotBlank()) "$land • ${note.trim()}" else land,
                                    date = date,
                                    kind = activeKind,
                                    amount = if (activeKind == 1 && saleAmountLong > 0L) saleAmountLong.toInt() else quantity,
                                    photoUri = photoUri.ifBlank { null }
                                )
                            )
                            if (activeKind < 2) {
                                val index = state.products.indexOfFirst { it.name == crop }
                                val updated = Product(crop, selectedCropStockKg + if (activeKind == 0) quantity else -quantity)
                                if (index < 0) state.products.add(updated) else state.products[index] = updated
                            }
                            saved()
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 49.dp),
            shape = CircleShape,
            enabled = !saving && !processingImage,
            colors = ButtonDefaults.buttonColors(containerColor = FarmColors.action, contentColor = Color.White)
        ) {
            Icon(Icons.Outlined.Description, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (saving) "Đang lưu..." else "Lưu nhật ký", fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showPhotoSourceDialog) {
        AlertDialog(
            onDismissRequest = { showPhotoSourceDialog = false },
            title = { Text("Chọn nguồn ảnh") },
            text = { Text("Chụp ảnh trực tiếp bằng camera hoặc chọn ảnh từ thư viện thiết bị.") },
            confirmButton = {
                TextButton(onClick = {
                    showPhotoSourceDialog = false
                    val captureUri = runCatching { CropImageStore.createTempCaptureUri(context) }.getOrNull()
                    if (captureUri == null) {
                        error = "Không thể khởi tạo tệp chụp ảnh."
                    } else {
                        pendingCaptureUri = captureUri.toString()
                        cameraLauncher.launch(captureUri)
                    }
                }) { Text("Chụp ảnh") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPhotoSourceDialog = false
                    galleryPicker.launch(arrayOf("image/*"))
                }) { Text("Thư viện") }
            }
        )
    }
}

@Composable
private fun ReferenceFormRow(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    choices: List<Pair<String, String>> = emptyList(),
    click: (() -> Unit)? = null,
    onChoice: (String) -> Unit = {}
) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(.9f), fontSize = 12.sp, color = ReferenceMuted)
        Box(Modifier.weight(2f)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 42.dp).clip(RoundedCornerShape(11.dp)).background(FarmColors.surface)
                    .border(1.dp, ReferenceLine, RoundedCornerShape(11.dp))
                    .clickable(enabled = click != null || choices.isNotEmpty()) { if (click != null) click() else expanded = true }
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, null, Modifier.size(17.dp), tint = ReferenceGreen)
                Text(value, Modifier.weight(1f), color = ReferenceText, fontSize = 12.sp, maxLines = 1)
                Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(18.dp), tint = ReferenceText)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                choices.forEach { (id, name) ->
                    DropdownMenuItem(text = { Text(name) }, onClick = { onChoice(id); expanded = false })
                }
            }
        }
    }
}

@Composable
private fun ReferenceEntry(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    unit: String = "",
    numeric: Boolean = false
) {
    val requester = remember { androidx.compose.ui.focus.FocusRequester() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 49.dp).clip(RoundedCornerShape(11.dp)).background(FarmColors.surface)
            .border(1.dp, ReferenceLine, RoundedCornerShape(11.dp)).clickable { requester.requestFocus() }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = ReferenceMuted)
        Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
            Text(label, color = ReferenceMuted, fontSize = 10.sp)
            BasicTextField(
                value, onChange, modifier = Modifier.fillMaxWidth().focusRequester(requester).semantics { contentDescription = label },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = ReferenceText, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                cursorBrush = SolidColor(ReferenceGreen),
                keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
                decorationBox = { field ->
                    Box { if (value.isEmpty()) Text(if (numeric) "Nhập số lượng" else "Nhập nội dung", color = ReferenceMuted, fontSize = 15.sp); field() }
                }
            )
        }
        if (unit.isNotBlank()) Text(unit, fontSize = 12.sp, color = ReferenceMuted)
    }
}

@Composable
fun ReportScreen(
    operationsViewModel: FarmOperationsViewModel? = null,
    farmId: String = "",
    openLogs: () -> Unit = {}
) {
    val state = operationsViewModel?.uiState?.collectAsState()?.value
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("farm_report_targets", android.content.Context.MODE_PRIVATE) }
    val currentMonth = java.time.YearMonth.now()
    val monthFormatter = remember { DateTimeFormatter.ofPattern("M/yyyy") }
    var selected by rememberSaveable { mutableStateOf(currentMonth.toString()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var monthMenu by remember { mutableStateOf(false) }
    var targetDialog by remember { mutableStateOf(false) }
    val month = selected.takeIf { it.isNotEmpty() }?.let { java.time.YearMonth.parse(it) }
    val targetKey = "$farmId:$selected"
    var target by remember(targetKey) { mutableStateOf(prefs.getLong(targetKey, 0L)) }

    fun period(epochMs: Long): java.time.YearMonth =
        java.time.YearMonth.from(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

    val harvests = state?.harvests.orEmpty()
    val sales = state?.sales.orEmpty().filter { it.status == FarmRecordStatus.POSTED }
    val expenses = state?.expenses.orEmpty().filter { it.status == FarmRecordStatus.POSTED }
    val harvestByMonth = harvests.groupBy { period(it.harvestedAt) }.mapValues { (_, rows) -> rows.sumOf { it.quantityGrams } }
    val saleByMonth = sales.groupBy { period(it.soldAt) }.mapValues { (_, rows) -> rows.sumOf { it.totalVnd } }
    val expenseByMonth = expenses.groupBy { period(it.paidAt) }.mapValues { (_, rows) -> rows.sumOf { it.amountVnd } }
    val periods = (harvestByMonth.keys + saleByMonth.keys + expenseByMonth.keys + currentMonth).sortedDescending()
    val chartMonth = month ?: periods.first()
    val chartMonths = (5L downTo 0L).map { chartMonth.minusMonths(it) }
    val prevMonth = chartMonth.minusMonths(1)
    fun sumFor(values: Map<java.time.YearMonth, Long>): Long = if (month == null) values.values.sum() else values[month] ?: 0L
    fun monthGrowth(values: Map<java.time.YearMonth, Long>): Int? =
        computeGrowthPercent(values[chartMonth] ?: 0L, values[prevMonth] ?: 0L)

    val harvestGrams = sumFor(harvestByMonth)
    val harvestKg = harvestGrams / 1000L
    val revenue = sumFor(saleByMonth)
    val expense = sumFor(expenseByMonth)
    val stockTrend = state?.report?.stockTrend(chartMonth).orEmpty()
    val stock = if (month == null || month == currentMonth) state?.inventory.orEmpty().sumOf { it.totalKg }.toLong()
        else (stockTrend.lastOrNull() ?: 0L) / 1000L
    val stockGrowth = if (stockTrend.size >= 2) computeGrowthPercent(stockTrend.last(), stockTrend[stockTrend.lastIndex - 1]) else null
    val tabs = listOf("Tổng quan", "Sản lượng", "Doanh thu", "Chi phí")
    val progress = if (target > 0L) (harvestGrams / 10.0 / target).toInt().coerceIn(0, 100) else 0

    ReferencePage {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.weight(1f)) { ReferenceTitle("Báo cáo", "Tổng quan hiệu quả sản xuất") }
            Box {
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(FarmColors.surface).clickable { monthMenu = true }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Outlined.CalendarToday, null, Modifier.size(14.dp), tint = ReferenceText)
                    Text(month?.let { "Tháng ${it.format(monthFormatter)}" } ?: "Tất cả", color = ReferenceText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(15.dp), tint = ReferenceText)
                }
                DropdownMenu(expanded = monthMenu, onDismissRequest = { monthMenu = false }) {
                    DropdownMenuItem(text = { Text("Tất cả") }, onClick = { selected = ""; monthMenu = false })
                    periods.forEach { item ->
                        DropdownMenuItem(text = { Text("Tháng ${item.format(monthFormatter)}") }, onClick = { selected = item.toString(); monthMenu = false })
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            tabs.forEachIndexed { index, label -> ReferenceChip(label, tab == index, { tab = index }, Modifier.weight(if (index == 3) .75f else 1f)) }
        }
        ReferenceMetrics(
            ReferenceMetric(referenceKg(harvestGrams), monthGrowth(harvestByMonth)),
            ReferenceMetric("${number(revenue)} đ", monthGrowth(saleByMonth)),
            ReferenceMetric("${number(expense)} đ", monthGrowth(expenseByMonth)),
            ReferenceMetric("${number(stock)} kg", stockGrowth),
            tinted = true
        )
        val chart = chartMonths.map { item ->
            val label = "T${item.monthValue}"
            when (tab) {
                1 -> Triple(label, (harvestByMonth[item] ?: 0L) / 1000L, 0L)
                2 -> Triple(label, saleByMonth[item] ?: 0L, 0L)
                3 -> Triple(label, expenseByMonth[item] ?: 0L, 0L)
                else -> Triple(label, saleByMonth[item] ?: 0L, expenseByMonth[item] ?: 0L)
            }
        }
        ReferenceBars(if (tab == 0) "Doanh thu & Chi phí" else tabs[tab], chart, if (tab == 0) listOf("Doanh thu", "Chi phí") else listOf(tabs[tab]), inKg = tab == 1)

        if (tab == 0 || tab == 1) {
            ReferenceHarvestProgress(progress, harvestKg, target, onTarget = { targetDialog = true })
        }
        if (tab > 0) {
            val breakdown = when (tab) {
                1 -> harvests.filter { month == null || period(it.harvestedAt) == month }
                    .groupBy { it.cropName }.mapValues { (_, rows) -> rows.sumOf { it.quantityGrams } }
                2 -> sales.filter { month == null || period(it.soldAt) == month }
                    .groupBy { it.customerName.orEmpty().ifBlank { "Khách lẻ" } }.mapValues { (_, rows) -> rows.sumOf { it.totalVnd } }
                else -> expenses.filter { month == null || period(it.paidAt) == month }
                    .groupBy { it.category }.mapValues { (_, rows) -> rows.sumOf { it.amountVnd } }
            }
            if (breakdown.isNotEmpty()) ReferenceCard {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(listOf("", "Theo loại cây", "Theo khách hàng", "Theo hạng mục")[tab], fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    breakdown.entries.sortedByDescending { it.value }.forEach { (label, amount) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f), fontSize = 12.sp)
                            Text(if (tab == 1) referenceKg(amount) else "${number(amount)} đ", fontSize = 12.sp)
                        }
                        LinearProgressIndicator(progress = { amount.toFloat() / breakdown.values.max().coerceAtLeast(1L) }, color = ReferenceGreen, trackColor = ReferenceLine, modifier = Modifier.fillMaxWidth().height(4.dp))
                    }
                }
            }
        }
        val insight = buildReportInsight(harvestKg, (harvestByMonth[prevMonth] ?: 0L) / 1000L, revenue, expense)
        ReferenceCard(Modifier.fillMaxWidth(), FarmColors.soft, onClick = openLogs) {
            Row(Modifier.padding(9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReferenceIcon(Icons.Outlined.Eco, ReferenceGreen)
                Column(Modifier.weight(1f)) {
                    Text(insight, fontSize = 11.sp, color = ReferenceText)
                    Text("Lợi nhuận: ${number(revenue - expense)} đ", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ReferenceGreen)
                }
                Icon(Icons.Outlined.ChevronRight, "Xem nhật ký", tint = ReferenceGreen)
            }
        }
    }
    if (targetDialog) {
        var value by rememberSaveable { mutableStateOf(target.takeIf { it > 0L }?.toString().orEmpty()) }
        AlertDialog(
            onDismissRequest = { targetDialog = false },
            title = { Text("Mục tiêu thu hoạch") },
            text = {
                OutlinedTextField(
                    value, { value = it.filter(Char::isDigit).take(9) }, singleLine = true,
                    label = { Text("Sản lượng mục tiêu (kg)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    target = value.toLongOrNull() ?: 0L
                    prefs.edit().apply { if (target > 0L) putLong(targetKey, target) else remove(targetKey) }.apply()
                    targetDialog = false
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { targetDialog = false }) { Text("Hủy") } }
        )
    }
}

@Composable
fun InventoryScreen(
    state: FarmState,
    back: () -> Unit,
    crops: List<CropOption> = emptyList(),
    operationsViewModel: FarmOperationsViewModel? = null,
    farmId: String = ""
) {
    val opsState = operationsViewModel?.uiState?.collectAsState()?.value
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var dialog by rememberSaveable { mutableStateOf(false) }
    var selectedCropId by rememberSaveable { mutableStateOf("") }
    var selectedCropName by rememberSaveable { mutableStateOf("") }
    var quantity by rememberSaveable { mutableStateOf("") }
    var reason by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    val roomItems = opsState?.inventory ?: emptyList()
    val stockLots = opsState?.stockLots ?: emptyList()
    val tabs = if (operationsViewModel != null) listOf("Tất cả", "Còn hàng", "Theo lô")
        else listOf("Tất cả", "Còn hàng")
    val activeTab = tab.coerceIn(0, tabs.lastIndex)
    val lowStockThresholdKg = 10

    @Composable
    fun LowStockBanner(summary: List<Pair<String, Int>>) {
        if (summary.isEmpty()) return
        Row(
            Modifier.fillMaxWidth().padding(bottom = 14.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Coral.copy(alpha = 0.12f))
                .border(1.dp, Coral.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Outlined.WarningAmber, "Cảnh báo sắp hết", tint = Coral, modifier = Modifier.size(20.dp))
            Text(
                "Cảnh báo sắp hết (${summary.size}): " +
                    summary.joinToString(", ") { (name, kg) -> "$name (${number(kg)} kg)" },
                color = Coral,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }

    var reviewExpiry by rememberSaveable(farmId) { mutableStateOf(false) }
    val today = LocalDate.now()
    val urgent = remember(stockLots, today) { expiringLots(stockLots, today) }

    Page("Kho nông sản", back) {
        if (farmId.isNotEmpty()) WarehouseTools(farmId, urgent.size) {
            tab = 2
            reviewExpiry = true
        }
        Tabs(tabs, activeTab) {
            tab = it
            reviewExpiry = false
        }
        Spacer(Modifier.height(20.dp))

        if (operationsViewModel != null) {
            if (activeTab == 2) {
                val visibleLots = if (reviewExpiry) urgent else stockLots
                if (reviewExpiry) {
                    Text("Đã hết hạn hoặc đến hạn trong 3 ngày", fontWeight = FontWeight.Bold)
                    TextButton(onClick = { reviewExpiry = false }) { Text("Xem tất cả lô") }
                }
                if (reviewExpiry && visibleLots.isEmpty()) {
                    Text("Không còn lô cần kiểm tra.", color = Muted)
                } else if (visibleLots.isEmpty()) {
                    Text("Chưa có lô hàng nào trong kho.", color = Muted, modifier = Modifier.padding(vertical = 25.dp))
                } else {
                    visibleLots.forEach { lot ->
                        val lotPhoto = crops.firstOrNull { it.id == lot.cropId }?.photoUri
                        FarmCard(Modifier.padding(bottom = 12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                CropThumbnail(lot.cropName, lotPhoto, Modifier.size(42.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(lot.lotCode, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        Badge(
                                            if (lot.availableKg > 0) "Còn ${number(lot.availableKg)} kg" else "Đã xuất hết",
                                            if (lot.availableKg > 0) Forest else Muted
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text("${lot.cropName} • Nhập ngày ${formatEpochDate(lot.receivedAt)}", fontSize = 12.sp, color = Muted)
                                    if (farmId.isNotEmpty()) OriginButton(farmId, lot)
                                    if (!lot.expiresOn.isNullOrBlank()) {
                                        Text("Hạn dùng: ${plantingDate(lot.expiresOn)}", fontSize = 11.sp, color = Coral)
                                        ExpiryBadge(lot, today)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val lowStockItems = roomItems.filter { it.totalKg in 1..lowStockThresholdKg }
                LowStockBanner(lowStockItems.map { it.cropName to it.totalKg })
                val rows = roomItems.filter { activeTab == 0 || it.totalKg > 0 }
                rows.forEach { item ->
                    val lotCount = stockLots.count { it.cropId == item.cropId && it.availableGrams > 0L }
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp))
                            .background(FarmColors.surface).clickable {
                                selectedCropId = item.cropId
                                selectedCropName = item.cropName
                                quantity = item.totalKg.toString()
                                reason = ""
                                error = ""
                                dialog = true
                            }.padding(15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CropThumbnail(item.cropName, item.cropPhotoUri)
                        Spacer(Modifier.width(15.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.cropName, fontWeight = FontWeight.Medium)
                            Text(
                                "Còn ${number(item.totalKg)} kg" + if (lotCount > 0) " • $lotCount lô" else "",
                                color = Muted,
                                fontSize = 12.sp
                            )
                        }
                        if (item.totalKg == 0) {
                            Badge("Hết hàng", Muted)
                            Spacer(Modifier.width(8.dp))
                        } else if (item.totalKg <= lowStockThresholdKg) {
                            Badge("Sắp hết", Coral)
                            Spacer(Modifier.width(8.dp))
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp), tint = Muted)
                    }
                }
                if (rows.isEmpty()) {
                    Text("Không có nông sản trong nhóm này.", color = Muted, modifier = Modifier.padding(vertical = 25.dp))
                }
            }
            if (crops.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                PrimaryButton("＋  Cập nhật tồn kho", pale = true) {
                    val first = crops.first()
                    selectedCropId = first.id
                    selectedCropName = first.name
                    quantity = (roomItems.firstOrNull { it.cropId == first.id }?.totalKg ?: 0).toString()
                    reason = ""
                    error = ""
                    dialog = true
                }
            }
        } else {
            val lowStockProducts = state.products.filter { it.quantity in 1..lowStockThresholdKg }
            LowStockBanner(lowStockProducts.map { it.name to it.quantity })
            val rows = state.products.filter { activeTab == 0 || it.quantity > 0 }
            rows.forEach { product ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp))
                        .background(FarmColors.surface).clickable {
                            selectedCropName = product.name
                            quantity = product.quantity.toString()
                            error = ""
                            dialog = true
                        }.padding(15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CropIcon(product.name); Spacer(Modifier.width(15.dp))
                    Column(Modifier.weight(1f)) {
                        Text(product.name, fontWeight = FontWeight.Medium)
                        Text("Còn ${number(product.quantity)} kg", color = Muted, fontSize = 12.sp)
                    }
                    if (product.quantity == 0) {
                        Badge("Hết hàng", Muted)
                        Spacer(Modifier.width(8.dp))
                    } else if (product.quantity <= lowStockThresholdKg) {
                        Badge("Sắp hết", Coral)
                        Spacer(Modifier.width(8.dp))
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp), tint = Muted)
                }
            }
            if (rows.isEmpty()) Text("Không có nông sản trong nhóm này.", color = Muted, modifier = Modifier.padding(vertical = 25.dp))
            Spacer(Modifier.height(14.dp))
            PrimaryButton("＋  Thêm sản phẩm", pale = true) { selectedCropName = ""; quantity = ""; error = ""; dialog = true }
        }
    }

    if (dialog) {
        AlertDialog(
            onDismissRequest = { dialog = false },
            title = { Text("Điều chỉnh tồn kho") },
            text = {
                Column {
                    if (operationsViewModel != null && crops.isNotEmpty()) {
                        ChooseField("Loại cây trồng", crops.map { it.name }, selectedCropName) { chosenName ->
                            val found = crops.firstOrNull { it.name == chosenName }
                            if (found != null) {
                                selectedCropId = found.id
                                selectedCropName = found.name
                                quantity = (roomItems.firstOrNull { it.cropId == found.id }?.totalKg ?: 0).toString()
                            }
                        }
                    } else {
                        Field("Tên nông sản", selectedCropName, { selectedCropName = it }, "Ví dụ: Rau cải")
                    }
                    Field("Khối lượng tồn mới (kg)", quantity, { quantity = it; error = "" }, "0", keyboardType = KeyboardType.Number)
                    if (operationsViewModel != null) {
                        Field("Lý do điều chỉnh", reason, { reason = it }, "Ví dụ: Nhập tồn đầu kỳ / Kiểm kê")
                        val cropLots = stockLots.filter { it.cropId == selectedCropId && it.availableGrams > 0L }
                        if (cropLots.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Các lô hiện còn:", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Forest)
                            cropLots.take(4).forEach { lot ->
                                Text(
                                    "• ${lot.lotCode}: ${number(lot.availableKg)} kg (${formatEpochDate(lot.receivedAt)})",
                                    fontSize = 11.sp,
                                    color = Muted
                                )
                            }
                        }
                    }
                    if (error.isNotBlank()) Text(error, color = Coral)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsed = quantity.trim().toIntOrNull()
                    if (selectedCropName.isBlank() || parsed == null || parsed < 0) {
                        error = "Nhập nông sản và khối lượng >= 0."
                    } else if (operationsViewModel != null && selectedCropId.isNotBlank()) {
                        operationsViewModel.adjustStock(
                            cropId = selectedCropId,
                            targetKg = parsed,
                            reason = reason.ifBlank { "Điều chỉnh tồn kho" }
                        ) {
                            dialog = false
                        }
                    } else {
                        val idx = state.products.indexOfFirst { it.name == selectedCropName }
                        val product = Product(selectedCropName.trim(), parsed)
                        if (idx < 0) state.products.add(product) else state.products[idx] = product
                        state.save()
                        dialog = false
                    }
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text("Hủy") } }
        )
    }
}

@Composable
fun RemindersScreen(
    state: FarmState,
    back: () -> Unit,
    operationsViewModel: FarmOperationsViewModel? = null,
    lands: List<Land> = state.lands,
    plantings: List<PlantingSummary> = emptyList()
) {
    val context = LocalContext.current
    val opsState = operationsViewModel?.uiState?.collectAsState()?.value
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var dialog by rememberSaveable { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<ReminderRow?>(null) }
    var editingLegacyIndex by remember { mutableStateOf<Int?>(null) }
    var deleteRoomTarget by remember { mutableStateOf<ReminderRow?>(null) }
    var deleteLegacyIndex by remember { mutableStateOf<Int?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    var selectedLandName by rememberSaveable { mutableStateOf("Toàn nông trại") }
    var date by rememberSaveable { mutableStateOf(today()) }
    var editTime by remember { mutableStateOf(LocalTime.of(9, 0)) }
    var error by remember { mutableStateOf("") }

    fun plantingOnPlot(plotId: String?): String? =
        plantings.firstOrNull { it.plotId == plotId && it.status == "ACTIVE" }?.id
            ?: plantings.firstOrNull { it.plotId == plotId && it.status == "PLANNED" }?.id
            ?: plantings.firstOrNull { it.plotId == plotId }?.id

    val landChoices = remember(lands) {
        (listOf("Toàn nông trại") + lands.map { it.name }).distinct()
    }

    Box(Modifier.fillMaxSize()) {
        Page("Nhắc việc", back) {
            Tabs(listOf("Tất cả", "Sắp đến hạn", "Đã hoàn thành"), tab) { tab = it }
            Spacer(Modifier.height(18.dp))

            if (operationsViewModel != null && opsState != null) {
                val weekAheadMs = System.currentTimeMillis() + 7L * 86_400_000L
                val rows = opsState.reminders.filter { rem ->
                    val done = rem.status == FarmRecordStatus.DONE
                    tab == 0 || (tab == 2 && done) || (tab == 1 && !done && rem.dueAt <= weekAheadMs)
                }
                rows.forEach { rem ->
                    val done = rem.status == FarmRecordStatus.DONE
                    FarmCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconTile(
                                when {
                                    rem.title.contains("Tưới", ignoreCase = true) -> Icons.Outlined.WaterDrop
                                    rem.title.contains("Thu", ignoreCase = true) -> Icons.Outlined.Eco
                                    else -> Icons.Outlined.NotificationsNone
                                },
                                if (done) Muted else Forest
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(rem.title, fontWeight = FontWeight.Medium)
                                Text(rem.plotName ?: "Toàn nông trại", color = Muted, fontSize = 12.sp)
                                Text(formatEpochDate(rem.dueAt), color = Muted, fontSize = 11.sp)
                            }
                            IconButton(
                                onClick = {
                                    editingReminder = rem
                                    editingLegacyIndex = null
                                    title = rem.title
                                    selectedLandName = rem.plotName ?: "Toàn nông trại"
                                    date = formatEpochDate(rem.dueAt)
                                    editTime = Instant.ofEpochMilli(rem.dueAt).atZone(ZoneId.systemDefault()).toLocalTime()
                                    error = ""
                                    dialog = true
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Outlined.Edit, "Sửa ${rem.title}", tint = Forest, modifier = Modifier.size(17.dp))
                            }
                            IconButton(
                                onClick = { deleteRoomTarget = rem },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, "Xóa ${rem.title}", tint = Coral, modifier = Modifier.size(17.dp))
                            }
                            Checkbox(
                                checked = done,
                                onCheckedChange = { checked -> operationsViewModel.toggleReminder(rem.id, checked) },
                                modifier = Modifier.semantics { contentDescription = "Hoàn thành ${rem.title}" }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                if (rows.isEmpty()) {
                    Text("Chưa có công việc trong nhóm này.", color = Muted, modifier = Modifier.padding(vertical = 24.dp))
                }
            } else {
                val rows = state.reminders.withIndex().filter { (_, r) ->
                    tab == 0 || (tab == 2 && r.done) || (tab == 1 && !r.done && runCatching {
                        LocalDate.parse(r.date, viDateFormatter) <= LocalDate.now().plusDays(7)
                    }.getOrDefault(false))
                }
                rows.forEach { (index, r) ->
                    FarmCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconTile(
                                when {
                                    r.title.contains("Tưới") -> Icons.Outlined.WaterDrop
                                    r.title.contains("Thu") -> Icons.Outlined.Eco
                                    else -> Icons.Outlined.NotificationsNone
                                },
                                if (r.done) Muted else Forest
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.title, fontWeight = FontWeight.Medium)
                                Text(r.land, color = Muted, fontSize = 12.sp)
                                Text(r.date, color = Muted, fontSize = 11.sp)
                            }
                            IconButton(
                                onClick = {
                                    editingLegacyIndex = index
                                    editingReminder = null
                                    title = r.title
                                    selectedLandName = r.land
                                    date = r.date
                                    error = ""
                                    dialog = true
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Outlined.Edit, "Sửa ${r.title}", tint = Forest, modifier = Modifier.size(17.dp))
                            }
                            IconButton(
                                onClick = { deleteLegacyIndex = index },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, "Xóa ${r.title}", tint = Coral, modifier = Modifier.size(17.dp))
                            }
                            Checkbox(
                                checked = r.done,
                                onCheckedChange = { checked ->
                                    state.reminders[index] = r.copy(done = checked)
                                    state.save()
                                },
                                modifier = Modifier.semantics { contentDescription = "Hoàn thành ${r.title}" }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                if (rows.isEmpty()) Text("Chưa có công việc trong nhóm này.", color = Muted, modifier = Modifier.padding(vertical = 24.dp))
            }
            Spacer(Modifier.height(70.dp))
        }
        FloatingActionButton(
            onClick = {
                editingReminder = null
                editingLegacyIndex = null
                title = ""
                selectedLandName = "Toàn nông trại"
                date = today()
                editTime = LocalTime.of(9, 0)
                error = ""
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                        PackageManager.PERMISSION_GRANTED
                    if (!granted) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                dialog = true
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
            containerColor = Forest,
            contentColor = Color.White,
            shape = CircleShape
        ) { Icon(Icons.Outlined.Add, "Thêm nhắc việc") }
    }

    if (dialog) {
        val isEditing = editingReminder != null || editingLegacyIndex != null
        AlertDialog(
            onDismissRequest = { dialog = false },
            title = { Text(if (isEditing) "Chỉnh sửa nhắc việc" else "Thêm nhắc việc") },
            text = {
                Column {
                    Field("Công việc", title, { title = it; error = "" }, "Ví dụ: Tưới nước")
                    ChooseField("Phạm vi", landChoices, selectedLandName) { selectedLandName = it }
                    DateField("Ngày thực hiện", date) { date = it; error = "" }
                    if (error.isNotBlank()) Text(error, color = Coral)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsedDate = runCatching { LocalDate.parse(date, viDateFormatter) }.getOrNull()
                    if (title.isBlank()) {
                        error = "Vui lòng nhập nội dung công việc."
                    } else if (parsedDate == null) {
                        error = "Vui lòng chọn ngày hợp lệ."
                    } else if (operationsViewModel != null) {
                        val dueMillis = parsedDate.atTime(editTime)
                            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        val editingTarget = editingReminder
                        if (editingTarget != null) {
                            val originalScope = editingTarget.plotName ?: "Toàn nông trại"
                            val nextPlantingId = when {
                                selectedLandName == originalScope -> editingTarget.plantingId
                                selectedLandName == "Toàn nông trại" -> null
                                else -> plantingOnPlot(lands.firstOrNull { it.name == selectedLandName }?.id)
                            }
                            operationsViewModel.updateReminder(
                                reminderId = editingTarget.id,
                                plantingId = nextPlantingId,
                                title = title.trim(),
                                dueAtMillis = dueMillis
                            ) {
                                editingReminder = null
                                dialog = false
                            }
                        } else {
                            val matchedPlotId = lands.firstOrNull { it.name == selectedLandName }?.id
                            val matchedPlantingId = plantingOnPlot(matchedPlotId)
                            operationsViewModel.addReminder(
                                plantingId = matchedPlantingId,
                                title = title.trim(),
                                dueAtMillis = dueMillis
                            ) {
                                dialog = false
                            }
                        }
                    } else {
                        val idx = editingLegacyIndex
                        if (idx != null && idx in state.reminders.indices) {
                            val current = state.reminders[idx]
                            state.reminders[idx] = current.copy(title = title.trim(), land = selectedLandName, date = date)
                        } else {
                            state.reminders.add(Reminder(title.trim(), selectedLandName, date))
                        }
                        state.save()
                        editingLegacyIndex = null
                        dialog = false
                    }
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text("Hủy") } }
        )
    }

    deleteRoomTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteRoomTarget = null },
            title = { Text("Xóa nhắc việc?") },
            text = { Text("Bạn muốn xóa nhắc việc \"${target.title}\"?") },
            confirmButton = {
                TextButton(onClick = {
                    operationsViewModel?.deleteReminder(target.id) {
                        deleteRoomTarget = null
                    }
                }) { Text("Xóa", color = Coral) }
            },
            dismissButton = {
                TextButton(onClick = { deleteRoomTarget = null }) { Text("Đóng") }
            }
        )
    }

    deleteLegacyIndex?.let { idx ->
        val itemTitle = state.reminders.getOrNull(idx)?.title.orEmpty()
        AlertDialog(
            onDismissRequest = { deleteLegacyIndex = null },
            title = { Text("Xóa nhắc việc?") },
            text = { Text("Bạn muốn xóa nhắc việc \"$itemTitle\"?") },
            confirmButton = {
                TextButton(onClick = {
                    if (idx in state.reminders.indices) {
                        state.reminders.removeAt(idx)
                        state.save()
                    }
                    deleteLegacyIndex = null
                }) { Text("Xóa", color = Coral) }
            },
            dismissButton = {
                TextButton(onClick = { deleteLegacyIndex = null }) { Text("Đóng") }
            }
        )
    }
}
