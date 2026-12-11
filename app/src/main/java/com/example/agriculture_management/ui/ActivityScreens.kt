package com.example.agriculture_management.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

private val activityColors = listOf(Forest, Coral, Violet, Color(0xFF63A28A), Color(0xFF5C9EA0))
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
            photoUri = harv.photoUri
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
    onDeleteCare: (() -> Unit)? = null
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
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Color.White)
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
                    onDeleteCare = if (allowCare) { { deleteCareTarget = row } } else null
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
    saved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val opsState = operationsViewModel?.uiState?.collectAsState()?.value
    val availableLands = lands.ifEmpty { state.lands }
    val availableCrops = remember(crops, opsState?.inventory) {
        if (crops.isNotEmpty()) crops
        else if (operationsViewModel == null) cropNames.map { CropOption(it, "preview", it) }
        else emptyList()
    }

    var activeKind by rememberSaveable(kind) { mutableIntStateOf(kind.coerceIn(0, 3)) }
    var land by rememberSaveable { mutableStateOf(availableLands.firstOrNull()?.name ?: "") }
    var crop by rememberSaveable { mutableStateOf(availableCrops.firstOrNull()?.name ?: "") }
    var title by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var saleTotalVnd by rememberSaveable { mutableStateOf("") }
    var customerName by rememberSaveable { mutableStateOf("") }
    var expenseCategory by rememberSaveable { mutableStateOf("Vật tư") }
    var careCategory by rememberSaveable { mutableStateOf("Tưới nước") }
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

    LaunchedEffect(availableLands.map { it.name }) {
        if (availableLands.none { it.name == land }) land = availableLands.firstOrNull()?.name.orEmpty()
    }
    LaunchedEffect(availableCrops.map { it.name }) {
        if (availableCrops.none { it.name == crop }) crop = availableCrops.firstOrNull()?.name.orEmpty()
    }

    val saving = opsState?.saving == true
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

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // Header with Back Arrow, Title/Subtitle & Leaf Illustration
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                IconButton(onClick = back, modifier = Modifier.offset(x = (-12).dp)) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Quay lại", tint = Ink)
                }
                Text("Thêm nhật ký", style = MaterialTheme.typography.headlineSmall, color = Ink)
                Text("Ghi lại hoạt động sản xuất của bạn", fontSize = 12.sp, color = Muted)
            }
            Box(
                Modifier
                    .padding(top = 12.dp)
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(Pale.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                LeafMark(Modifier.size(40.dp))
            }
        }

        Spacer(Modifier.height(16.dp))

        // 4 Category Selector Cards
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categoryTabs.forEach { (tabKind, label, icon) ->
                val isSelected = activeKind == tabKind
                val iconTint = if (isSelected) Color.White else (categoryColors[tabKind] ?: Forest)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) Forest else Color.White)
                        .clickable {
                            activeKind = tabKind
                            error = ""
                        }
                        .padding(vertical = 13.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(icon, label, tint = iconTint, modifier = Modifier.size(22.dp))
                    Text(
                        label,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) Color.White else Ink,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Section: Thông tin chung
        Text("Thông tin chung", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink, modifier = Modifier.padding(bottom = 10.dp))

        FarmCard {
            DateField("Ngày thực hiện", date) { date = it; error = "" }

            if (activeKind != 1) {
                ChooseField("Thửa đất", availableLands.map { it.name }, land) { land = it; error = "" }
            } else if (availableLands.isNotEmpty()) {
                ChooseField("Thửa đất tham chiếu (tùy chọn)", availableLands.map { it.name }, land) { land = it; error = "" }
            }

            if (activeKind < 2) {
                if (availableCrops.isEmpty()) {
                    Text("Chưa có loại cây trồng nào. Vui lòng thêm cây trồng trước.", color = Coral, fontSize = 12.sp)
                } else {
                    ChooseField("Loại cây trồng", availableCrops.map { it.name }, crop) { crop = it; error = "" }
                    val chosenCrop = availableCrops.firstOrNull { it.name == crop }
                    if (chosenCrop != null) {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CropThumbnail(chosenCrop.name, chosenCrop.photoUri, Modifier.size(34.dp))
                            Column {
                                Text(chosenCrop.name, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                if (activeKind == 1) {
                                    Text("Tồn kho hiện có: $selectedCropStockKg kg", fontSize = 11.sp, color = Forest)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Dynamic Section per Category
        Text(
            when (activeKind) {
                0 -> "Số lượng thu hoạch"
                1 -> "Thông tin bán hàng"
                2 -> "Chi tiết chi phí"
                else -> "Chi tiết chăm sóc"
            },
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = Ink,
            modifier = Modifier.padding(bottom = 10.dp)
        )

        FarmCard {
            if (activeKind == 2) {
                ChooseField("Hạng mục chi phí", listOf("Vật tư", "Phân bón", "Hạt giống", "Nhân công", "Khác"), expenseCategory) {
                    expenseCategory = it
                }
            }
            if (activeKind == 3) {
                ChooseField("Loại công việc", careCategoryOptions, careCategory) {
                    careCategory = it
                    if (title.isBlank()) title = it
                }
            }
            if (activeKind >= 2) {
                Field(
                    "Nội dung *",
                    title,
                    { title = it; error = "" },
                    if (activeKind == 2) "Ví dụ: Mua phân hữu cơ" else "Ví dụ: Tưới nước buổi sáng"
                )
            }
            if (activeKind < 3) {
                Field(
                    if (activeKind == 2) "Số tiền (VNĐ) *" else "Sản lượng (kg) *",
                    amount,
                    { amount = it; error = "" },
                    "Nhập số lượng",
                    keyboardType = KeyboardType.Number,
                    trailing = {
                        Text(
                            if (activeKind == 2) "đ" else "kg",
                            color = Muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(end = 10.dp)
                        )
                    }
                )
            }
            if (activeKind == 1) {
                Field(
                    "Tổng tiền bán (VNĐ) *",
                    saleTotalVnd,
                    { saleTotalVnd = it; error = "" },
                    "Ví dụ: 350000",
                    keyboardType = KeyboardType.Number,
                    trailing = { Text("đ", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(end = 10.dp)) }
                )
                Field(
                    "Khách hàng (tùy chọn)",
                    customerName,
                    { customerName = it },
                    "Mặc định: Khách lẻ"
                )
            }
        }

        // Optional Photo Attachment Section (for Harvest & Care logs)
        if (activeKind == 0 || activeKind == 3) {
            Spacer(Modifier.height(14.dp))
            Text("Hình ảnh (tùy chọn)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink, modifier = Modifier.padding(bottom = 10.dp))
            FarmCard {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (photoUri.isNotBlank()) {
                        Box(Modifier.size(82.dp).clip(RoundedCornerShape(14.dp)).background(Pale)) {
                            UriPhoto(photoUri, "Ảnh hoạt động", Modifier.fillMaxSize()) {
                                Icon(Icons.Outlined.Image, null, tint = Forest)
                            }
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xCC1E261D))
                                    .clickable { photoUri = "" },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.Close, "Xóa ảnh", tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .size(82.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, Line, RoundedCornerShape(14.dp))
                            .background(Cream)
                            .clickable(enabled = !processingImage && !saving) { showPhotoSourceDialog = true },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (processingImage) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Forest)
                        } else {
                            Icon(Icons.Outlined.CameraAlt, "Thêm ảnh", tint = Muted, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.height(4.dp))
                            Text("Thêm ảnh", fontSize = 11.sp, color = Ink, fontWeight = FontWeight.Medium)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(82.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Pale.copy(alpha = 0.55f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, null, tint = Forest, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Ghi lại hình ảnh giúp bạn quản lý tốt hơn",
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = Ink
                        )
                    }
                }
            }
        }

        // Note Section with 0/200 character counter
        Spacer(Modifier.height(14.dp))
        Text("Ghi chú", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink, modifier = Modifier.padding(bottom = 10.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { if (it.length <= 200) note = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Ví dụ: Rau cải phát triển tốt, chất lượng đẹp...", color = Muted, fontSize = 13.sp) },
            minLines = 3,
            maxLines = 4,
            supportingText = {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    Text("${note.length}/200", fontSize = 11.sp, color = Muted)
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = Line,
                focusedBorderColor = Forest,
                unfocusedContainerColor = Color.White,
                focusedContainerColor = Color.White
            )
        )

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
                val occurredAtMillis = parsedLocalDate?.let { d ->
                    val time = if (d == LocalDate.now()) LocalTime.now() else LocalTime.of(9, 0)
                    d.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }

                when {
                    activeKind != 1 && land.isBlank() -> error = "Vui lòng thêm và chọn thửa đất."
                    activeKind < 2 && crop.isBlank() -> error = "Vui lòng chọn loại nông sản."
                    activeKind < 3 && quantity <= 0 -> error = "Nhập giá trị nguyên lớn hơn 0."
                    activeKind == 1 && quantity > selectedCropStockKg -> error = "Kho chỉ còn $selectedCropStockKg kg $crop."
                    activeKind == 1 && operationsViewModel != null && saleAmountLong <= 0L ->
                        error = "Vui lòng nhập tổng tiền bán lớn hơn 0 đ."
                    activeKind >= 2 && title.isBlank() -> error = "Vui lòng nhập nội dung."
                    activeKind == 0 && selectedCropStockKg.toLong() + quantity > Int.MAX_VALUE ->
                        error = "Khối lượng vượt giới hạn cho phép."
                    else -> {
                        val finalNote = note.trim().ifBlank { "$land • $date" }
                        if (operationsViewModel != null) {
                            val selectedPlotId = availableLands.firstOrNull { it.name == land }?.id
                            val matchedCropId = availableCrops.firstOrNull { it.name == crop }?.id
                            val matchedPlantingByCrop = plantings.firstOrNull {
                                it.plotId == selectedPlotId && (matchedCropId == null || it.cropId == matchedCropId || it.cropName == crop)
                            }
                            val anyPlantingOnPlot = plantings.firstOrNull { it.plotId == selectedPlotId }

                            when (activeKind) {
                                0 -> {
                                    if (matchedPlantingByCrop == null || matchedCropId == null) {
                                        error = "Thửa \"$land\" chưa có vụ trồng \"$crop\". Vui lòng thêm vụ trồng trước khi ghi thu hoạch."
                                    } else {
                                        operationsViewModel.recordHarvest(
                                            plantingId = matchedPlantingByCrop.id,
                                            cropId = matchedCropId,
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
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Forest, contentColor = Color.White)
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
fun ReportScreen(back: () -> Unit, operationsViewModel: FarmOperationsViewModel? = null) {
    val opsState = operationsViewModel?.uiState?.collectAsState()?.value
    val vndFormatter = remember { NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showPeriodMenu by remember { mutableStateOf(false) }

    val availablePeriods = remember(opsState) {
        val currentMonth = LocalDate.now().format(viMonthFormatter)
        val months = buildSet {
            add(currentMonth)
            opsState?.harvests?.forEach { add(formatEpochMonth(it.harvestedAt)) }
            opsState?.sales?.filter { it.status == FarmRecordStatus.POSTED }?.forEach { add(formatEpochMonth(it.soldAt)) }
            opsState?.expenses?.filter { it.status == FarmRecordStatus.POSTED }?.forEach { add(formatEpochMonth(it.paidAt)) }
        }.sortedDescending()
        listOf("Tất cả") + months
    }

    var selectedPeriod by rememberSaveable { mutableStateOf("Tất cả") }
    if (selectedPeriod !in availablePeriods) selectedPeriod = "Tất cả"

    val filteredHarvests = remember(opsState?.harvests, selectedPeriod) {
        (opsState?.harvests ?: emptyList()).filter {
            selectedPeriod == "Tất cả" || formatEpochMonth(it.harvestedAt) == selectedPeriod
        }
    }
    val filteredSales = remember(opsState?.sales, selectedPeriod) {
        (opsState?.sales ?: emptyList()).filter {
            it.status == FarmRecordStatus.POSTED &&
                (selectedPeriod == "Tất cả" || formatEpochMonth(it.soldAt) == selectedPeriod)
        }
    }
    val filteredExpenses = remember(opsState?.expenses, selectedPeriod) {
        (opsState?.expenses ?: emptyList()).filter {
            it.status == FarmRecordStatus.POSTED &&
                (selectedPeriod == "Tất cả" || formatEpochMonth(it.paidAt) == selectedPeriod)
        }
    }

    val totalHarvestGrams = filteredHarvests.sumOf { it.quantityGrams }
    val totalHarvestKg = totalHarvestGrams / 1000L
    val totalRevenueVnd = filteredSales.sumOf { it.totalVnd }
    val totalExpenseVnd = filteredExpenses.sumOf { it.amountVnd }
    val totalInventoryKg = remember(opsState?.inventory) { opsState?.inventory?.sumOf { it.totalKg } ?: 0 }

    val previousPeriod = remember(selectedPeriod, availablePeriods) {
        val idx = availablePeriods.indexOf(selectedPeriod)
        if (selectedPeriod != "Tất cả" && idx > 0 && idx + 1 < availablePeriods.size) {
            availablePeriods[idx + 1]
        } else null
    }
    val prevHarvestKg = remember(opsState?.harvests, previousPeriod) {
        if (previousPeriod == null) 0L
        else (opsState?.harvests ?: emptyList())
            .filter { formatEpochMonth(it.harvestedAt) == previousPeriod }
            .sumOf { it.quantityGrams } / 1000L
    }
    val prevRevenueVnd = remember(opsState?.sales, previousPeriod) {
        if (previousPeriod == null) 0L
        else (opsState?.sales ?: emptyList())
            .filter { it.status == FarmRecordStatus.POSTED && formatEpochMonth(it.soldAt) == previousPeriod }
            .sumOf { it.totalVnd }
    }
    val prevExpenseVnd = remember(opsState?.expenses, previousPeriod) {
        if (previousPeriod == null) 0L
        else (opsState?.expenses ?: emptyList())
            .filter { it.status == FarmRecordStatus.POSTED && formatEpochMonth(it.paidAt) == previousPeriod }
            .sumOf { it.amountVnd }
    }

    val harvestGrowth = remember(totalHarvestKg, prevHarvestKg, previousPeriod, opsState?.report) {
        if (previousPeriod != null) computeGrowthPercent(totalHarvestKg, prevHarvestKg)
        else {
            val ordered = (opsState?.report?.monthlyHarvest ?: emptyList()).sortedBy { it.yearMonth }
            if (ordered.size >= 2) computeGrowthPercent(ordered.last().totalGrams, ordered[ordered.lastIndex - 1].totalGrams) else null
        }
    }
    val revenueGrowth = remember(totalRevenueVnd, prevRevenueVnd, previousPeriod, opsState?.report) {
        if (previousPeriod != null) computeGrowthPercent(totalRevenueVnd, prevRevenueVnd)
        else {
            val ordered = (opsState?.report?.monthlyRevenue ?: emptyList()).sortedBy { it.yearMonth }
            if (ordered.size >= 2) computeGrowthPercent(ordered.last().totalVnd, ordered[ordered.lastIndex - 1].totalVnd) else null
        }
    }
    val expenseGrowth = remember(totalExpenseVnd, prevExpenseVnd, previousPeriod, opsState?.report) {
        if (previousPeriod != null) computeGrowthPercent(totalExpenseVnd, prevExpenseVnd)
        else {
            val ordered = (opsState?.report?.monthlyExpense ?: emptyList()).sortedBy { it.yearMonth }
            if (ordered.size >= 2) computeGrowthPercent(ordered.last().totalVnd, ordered[ordered.lastIndex - 1].totalVnd) else null
        }
    }

    // Grouped Revenue vs Expense series (last 6 months or 4 weeks)
    val groupedFinanceData: List<Triple<String, Long, Long>> = remember(selectedPeriod, filteredSales, filteredExpenses) {
        if (selectedPeriod == "Tất cả") {
            val months = buildSet {
                filteredSales.forEach { add(formatEpochMonth(it.soldAt)) }
                filteredExpenses.forEach { add(formatEpochMonth(it.paidAt)) }
            }.sortedBy {
                val p = it.split("/")
                if (p.size == 2) "${p[1]}-${p[0]}" else it
            }.takeLast(6)
            months.map { m ->
                val rev = filteredSales.filter { formatEpochMonth(it.soldAt) == m }.sumOf { it.totalVnd }
                val exp = filteredExpenses.filter { formatEpochMonth(it.paidAt) == m }.sumOf { it.amountVnd }
                Triple("T${m.substringBefore("/").trimStart('0').ifBlank { m }}", rev, exp)
            }
        } else {
            fun weekOfMonth(epochMs: Long): Int {
                val day = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().dayOfMonth
                return ((day - 1) / 7).coerceIn(0, 3)
            }
            (0..3).map { w ->
                val rev = filteredSales.filter { weekOfMonth(it.soldAt) == w }.sumOf { it.totalVnd }
                val exp = filteredExpenses.filter { weekOfMonth(it.paidAt) == w }.sumOf { it.amountVnd }
                Triple("Tuần ${w + 1}", rev, exp)
            }
        }
    }

    val singleBarData: List<Pair<String, Long>> = remember(tab, selectedPeriod, filteredHarvests, filteredSales, filteredExpenses) {
        if (selectedPeriod == "Tất cả") {
            val months = buildSet {
                filteredHarvests.forEach { add(formatEpochMonth(it.harvestedAt)) }
                filteredSales.forEach { add(formatEpochMonth(it.soldAt)) }
                filteredExpenses.forEach { add(formatEpochMonth(it.paidAt)) }
            }.sortedBy {
                val p = it.split("/")
                if (p.size == 2) "${p[1]}-${p[0]}" else it
            }.takeLast(6)
            months.map { m ->
                val value = when (tab) {
                    1 -> filteredHarvests.filter { formatEpochMonth(it.harvestedAt) == m }.sumOf { it.quantityGrams } / 1000L
                    2 -> filteredSales.filter { formatEpochMonth(it.soldAt) == m }.sumOf { it.totalVnd }
                    else -> filteredExpenses.filter { formatEpochMonth(it.paidAt) == m }.sumOf { it.amountVnd }
                }
                "T${m.substringBefore("/").trimStart('0').ifBlank { m }}" to value
            }
        } else {
            fun weekOfMonth(epochMs: Long): Int {
                val day = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().dayOfMonth
                return ((day - 1) / 7).coerceIn(0, 3)
            }
            (0..3).map { w ->
                val value = when (tab) {
                    1 -> filteredHarvests.filter { weekOfMonth(it.harvestedAt) == w }.sumOf { it.quantityGrams } / 1000L
                    2 -> filteredSales.filter { weekOfMonth(it.soldAt) == w }.sumOf { it.totalVnd }
                    else -> filteredExpenses.filter { weekOfMonth(it.paidAt) == w }.sumOf { it.amountVnd }
                }
                "Tuần ${w + 1}" to value
            }
        }
    }

    val breakdownRows: List<Pair<String, Long>> = remember(tab, selectedPeriod, filteredHarvests, filteredSales, filteredExpenses, opsState?.report) {
        when (tab) {
            1 -> filteredHarvests.groupBy { it.cropName }
                .map { (cropName, items) -> cropName to (items.sumOf { it.quantityGrams } / 1000L) }
                .filter { it.second > 0L }
                .sortedByDescending { it.second }
            2 -> {
                val byCrop = opsState?.report?.revenueByCrop ?: emptyList()
                if (selectedPeriod == "Tất cả" && byCrop.isNotEmpty()) {
                    byCrop.map { it.cropName to (it.totalVnd / 1000L) }.filter { it.second > 0L }
                } else {
                    filteredSales.groupBy { it.customerName?.ifBlank { "Khách lẻ" } ?: "Khách lẻ" }
                        .map { (cust, items) -> cust to (items.sumOf { it.totalVnd } / 1000L) }
                        .filter { it.second > 0L }
                        .sortedByDescending { it.second }
                }
            }
            else -> filteredExpenses.groupBy { it.category }
                .map { (cat, items) -> cat to (items.sumOf { it.amountVnd } / 1000L) }
                .filter { it.second > 0L }
                .sortedByDescending { it.second }
        }
    }

    val harvestKgText = remember(totalHarvestGrams) {
        val kg = totalHarvestGrams / 1000.0
        if (totalHarvestGrams % 1000L == 0L) "${totalHarvestGrams / 1000L} kg"
        else String.format(Locale.forLanguageTag("vi-VN"), "%.1f kg", kg)
    }

    val harvestTotalPoolKg = (totalHarvestKg + totalInventoryKg.toLong()).coerceAtLeast(0L)
    val harvestRatioPercent = if (harvestTotalPoolKg > 0L) {
        ((totalHarvestKg * 100L) / harvestTotalPoolKg).toInt().coerceIn(0, 100)
    } else 0

    val insightText = remember(totalHarvestKg, prevHarvestKg, totalRevenueVnd, totalExpenseVnd) {
        buildReportInsight(totalHarvestKg, prevHarvestKg, totalRevenueVnd, totalExpenseVnd)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Header: "Báo cáo" + Subtitle + Month Pill Dropdown
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("Báo cáo", style = MaterialTheme.typography.headlineSmall, color = Ink)
                Text("Tổng quan hiệu quả sản xuất", fontSize = 12.sp, color = Muted)
            }
            Box {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.dp, Line, RoundedCornerShape(12.dp))
                        .clickable { showPeriodMenu = true }
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Outlined.CalendarMonth, null, tint = Forest, modifier = Modifier.size(15.dp))
                    Text(
                        if (selectedPeriod == "Tất cả") "Tất cả" else "Tháng $selectedPeriod",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink
                    )
                    Icon(Icons.Outlined.KeyboardArrowDown, null, tint = Muted, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(expanded = showPeriodMenu, onDismissRequest = { showPeriodMenu = false }) {
                    availablePeriods.forEach { period ->
                        DropdownMenuItem(
                            text = { Text(if (period == "Tất cả") "Tất cả thời gian" else "Tháng $period") },
                            onClick = {
                                selectedPeriod = period
                                showPeriodMenu = false
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 4 Filter Pills: Tổng quan | Sản lượng | Doanh thu | Chi phí
        val tabLabels = listOf("Tổng quan", "Sản lượng", "Doanh thu", "Chi phí")
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabLabels.forEachIndexed { idx, label ->
                val isSelected = tab == idx
                Box(
                    Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (isSelected) Forest else Color.White)
                        .clickable { tab = idx }
                        .padding(horizontal = 15.dp, vertical = 9.dp)
                ) {
                    Text(
                        label,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) Color.White else Ink
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // 2x2 KPI Summary Cards
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiSparkCard(
                title = "Sản lượng",
                value = harvestKgText,
                icon = Icons.Outlined.Eco,
                accentColor = Forest,
                cardTint = Color(0xFFE7F3E2),
                growthPercent = harvestGrowth,
                sparkPoints = (opsState?.report?.monthlyHarvest ?: emptyList()).sortedBy { it.yearMonth }.map { it.totalGrams.toFloat() },
                modifier = Modifier.weight(1f)
            ) { tab = 1 }
            KpiSparkCard(
                title = "Doanh thu",
                value = "${vndFormatter.format(totalRevenueVnd)} đ",
                icon = Icons.Outlined.MonetizationOn,
                accentColor = Color(0xFFD6982B),
                cardTint = Color(0xFFFCF3DC),
                growthPercent = revenueGrowth,
                sparkPoints = (opsState?.report?.monthlyRevenue ?: emptyList()).sortedBy { it.yearMonth }.map { it.totalVnd.toFloat() },
                modifier = Modifier.weight(1f)
            ) { tab = 2 }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiSparkCard(
                title = "Chi phí",
                value = "${vndFormatter.format(totalExpenseVnd)} đ",
                icon = Icons.Outlined.AccountBalanceWallet,
                accentColor = Coral,
                cardTint = Color(0xFFFBEAE7),
                growthPercent = expenseGrowth,
                sparkPoints = (opsState?.report?.monthlyExpense ?: emptyList()).sortedBy { it.yearMonth }.map { it.totalVnd.toFloat() },
                modifier = Modifier.weight(1f)
            ) { tab = 3 }
            KpiSparkCard(
                title = "Tồn kho",
                value = "${number(totalInventoryKg)} kg",
                icon = Icons.Outlined.Inventory2,
                accentColor = Color(0xFF3E84C2),
                cardTint = Color(0xFFE5F1FB),
                growthPercent = if (totalInventoryKg > 0) null else 0,
                sparkPoints = listOf(0.3f, 0.5f, 0.45f, 0.72f, 0.8f),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(16.dp))

        if (tab == 0) {
            // Grouped Bar Chart Card: "Doanh thu & Chi phí"
            FarmCard {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Doanh thu & Chi phí", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(Forest))
                            Text("Doanh thu", fontSize = 10.sp, color = Muted)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(Coral))
                            Text("Chi phí", fontSize = 10.sp, color = Muted)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))

                if (groupedFinanceData.isEmpty() || groupedFinanceData.all { it.second == 0L && it.third == 0L }) {
                    Text(
                        "Chưa có dữ liệu doanh thu và chi phí trong kỳ \"$selectedPeriod\".",
                        color = Muted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 22.dp)
                    )
                } else {
                    val rawMax = groupedFinanceData.maxOf { maxOf(it.second, it.third) }.coerceAtLeast(100_000L)
                    val roundedMax = ((rawMax + 499_999L) / 500_000L) * 500_000L
                    Row(Modifier.fillMaxWidth().height(155.dp)) {
                        Column(Modifier.fillMaxHeight().width(36.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            (3 downTo 0).forEach { step ->
                                Text(formatCompactVndAxis(roundedMax * step / 3), fontSize = 9.sp, color = Muted)
                            }
                        }
                        Canvas(
                            Modifier.weight(1f).fillMaxHeight()
                                .semantics { contentDescription = "Biểu đồ doanh thu và chi phí" }
                        ) {
                            repeat(4) { i ->
                                val y = size.height * i / 3
                                drawLine(Line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                            }
                            val slot = size.width / groupedFinanceData.size
                            val barW = (slot * 0.28f).coerceAtLeast(8f)
                            groupedFinanceData.forEachIndexed { idx, (_, rev, exp) ->
                                val center = slot * idx + slot / 2f
                                val revH = (size.height * rev.toFloat() / roundedMax.toFloat()).coerceAtLeast(0f)
                                val expH = (size.height * exp.toFloat() / roundedMax.toFloat()).coerceAtLeast(0f)
                                if (revH > 0f) {
                                    drawRoundRect(
                                        color = Forest,
                                        topLeft = Offset(center - barW - 2.dp.toPx(), size.height - revH),
                                        size = Size(barW, revH),
                                        cornerRadius = CornerRadius(6f)
                                    )
                                }
                                if (expH > 0f) {
                                    drawRoundRect(
                                        color = Coral,
                                        topLeft = Offset(center + 2.dp.toPx(), size.height - expH),
                                        size = Size(barW, expH),
                                        cornerRadius = CornerRadius(6f)
                                    )
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 36.dp, top = 8.dp), horizontalArrangement = Arrangement.SpaceAround) {
                        groupedFinanceData.forEach { (label, _, _) -> Text(label, fontSize = 10.sp, color = Muted) }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Harvest Progress Donut Card: "Tiến độ thu hoạch"
            FarmCard {
                Text("Tiến độ thu hoạch", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    CircularProgressRing(
                        percent = harvestRatioPercent,
                        size = 94.dp,
                        strokeWidth = 11.dp,
                        activeColor = Forest,
                        trackColor = Color(0xFFE9EEE4),
                        labelSizeSp = 18
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(Forest))
                            Spacer(Modifier.width(7.dp))
                            Text("Đã thu hoạch", fontSize = 12.sp, color = Muted, modifier = Modifier.weight(1f))
                            Text("${number(totalHarvestKg)} kg", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(Coral))
                            Spacer(Modifier.width(7.dp))
                            Text("Còn lại (Tồn kho)", fontSize = 12.sp, color = Muted, modifier = Modifier.weight(1f))
                            Text("${number(totalInventoryKg)} kg", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                        HorizontalDivider(color = Line)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Tổng:", fontSize = 12.sp, color = Muted, modifier = Modifier.weight(1f))
                            Text("${number(harvestTotalPoolKg)} kg", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                    }
                }
            }
        } else {
            // Focused single-metric chart & breakdown for Sản lượng / Doanh thu / Chi phí tabs
            FarmCard {
                Text(
                    when (tab) {
                        1 -> "Biểu đồ sản lượng (kg)"
                        2 -> "Biểu đồ doanh thu"
                        else -> "Biểu đồ chi phí"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Ink
                )
                Spacer(Modifier.height(14.dp))
                val maxVal = (singleBarData.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
                val roundedMax = if (tab == 1) ((maxVal + 9L) / 10L) * 10L else ((maxVal + 499_999L) / 500_000L) * 500_000L
                if (singleBarData.isEmpty() || singleBarData.all { it.second == 0L }) {
                    Text("Chưa có dữ liệu phát sinh trong kỳ \"$selectedPeriod\".", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 20.dp))
                } else {
                    Row(Modifier.fillMaxWidth().height(155.dp)) {
                        Column(Modifier.fillMaxHeight().width(38.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            (3 downTo 0).forEach { step ->
                                val tick = roundedMax * step / 3
                                Text(if (tab == 1) "$tick" else formatCompactVndAxis(tick), fontSize = 9.sp, color = Muted)
                            }
                        }
                        Canvas(Modifier.weight(1f).fillMaxHeight()) {
                            repeat(4) { i ->
                                val y = size.height * i / 3
                                drawLine(Line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                            }
                            val slot = size.width / singleBarData.size
                            val barColor = when (tab) {
                                1 -> Forest
                                2 -> Color(0xFFD6982B)
                                else -> Coral
                            }
                            singleBarData.forEachIndexed { idx, (_, value) ->
                                val h = size.height * value.toFloat() / roundedMax.toFloat()
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(slot * idx + slot * 0.25f, size.height - h),
                                    size = Size(slot * 0.44f, h),
                                    cornerRadius = CornerRadius(7f)
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 38.dp, top = 8.dp), horizontalArrangement = Arrangement.SpaceAround) {
                        singleBarData.forEach { (label, _) -> Text(label, fontSize = 10.sp, color = Muted) }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            FarmCard {
                Text(
                    when (tab) {
                        1 -> "Sản lượng theo loại cây"
                        2 -> if (selectedPeriod == "Tất cả" && (opsState?.report?.revenueByCrop?.isNotEmpty() == true)) "Doanh thu theo loại cây" else "Doanh thu theo khách hàng"
                        else -> "Chi phí theo hạng mục"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Ink
                )
                Spacer(Modifier.height(14.dp))
                if (breakdownRows.isEmpty()) {
                    Text("Chưa có số liệu phân bổ trong kỳ này.", color = Muted, fontSize = 12.sp)
                } else {
                    val topRows = breakdownRows.take(5)
                    val colors = listOf(Forest, Leaf, Color(0xFF3E84C2), Coral, Violet)
                    val totalSum = topRows.sumOf { it.second }.coerceAtLeast(1L).toFloat()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Canvas(Modifier.size(105.dp)) {
                            var start = -90f
                            topRows.forEachIndexed { i, (_, v) ->
                                val sweep = (v.toFloat() / totalSum) * 360f
                                val gap = if (topRows.size > 1) 3f else 0f
                                drawArc(
                                    colors[i % colors.size],
                                    start,
                                    (sweep - gap).coerceAtLeast(1f),
                                    false,
                                    Offset(10.dp.toPx(), 10.dp.toPx()),
                                    Size(size.width - 20.dp.toPx(), size.height - 20.dp.toPx()),
                                    style = Stroke(16.dp.toPx(), cap = StrokeCap.Butt)
                                )
                                start += sweep
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            topRows.forEachIndexed { i, (label, value) ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(8.dp).background(colors[i % colors.size], CircleShape))
                                    Spacer(Modifier.width(6.dp))
                                    Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(if (tab == 1) "${number(value)} kg" else "${number(value)}k", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Smart Insight Banner
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Pale)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Eco, null, tint = Forest, modifier = Modifier.size(18.dp))
            }
            Text(
                insightText,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = Ink,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Forest, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun InventoryScreen(
    state: FarmState,
    back: () -> Unit,
    crops: List<CropOption> = emptyList(),
    operationsViewModel: FarmOperationsViewModel? = null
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

    Page("Kho nông sản", back) {
        Tabs(
            if (operationsViewModel != null) listOf("Tất cả", "Còn hàng", "Sắp hết", "Theo lô")
            else listOf("Tất cả", "Còn hàng", "Sắp hết"),
            tab
        ) { tab = it }
        Spacer(Modifier.height(20.dp))

        if (operationsViewModel != null) {
            if (tab == 3) {
                if (stockLots.isEmpty()) {
                    Text("Chưa có lô hàng nào trong kho.", color = Muted, modifier = Modifier.padding(vertical = 25.dp))
                } else {
                    stockLots.forEach { lot ->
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
                                    if (!lot.expiresOn.isNullOrBlank()) {
                                        Text("Hạn dùng: ${plantingDate(lot.expiresOn)}", fontSize = 11.sp, color = Coral)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val rows = roomItems.filter {
                    tab == 0 || (tab == 1 && it.totalKg > 0) || (tab == 2 && it.totalKg <= 10)
                }
                rows.forEach { item ->
                    val lotCount = stockLots.count { it.cropId == item.cropId && it.availableGrams > 0L }
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp))
                            .background(Color.White).clickable {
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
            val rows = state.products.filter { tab == 0 || (tab == 1 && it.quantity > 0) || (tab == 2 && it.quantity <= 10) }
            rows.forEach { product ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp))
                        .background(Color.White).clickable {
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
    var selectedLandName by rememberSaveable { mutableStateOf(lands.firstOrNull()?.name ?: "Toàn nông trại") }
    var date by rememberSaveable { mutableStateOf(today()) }
    var error by remember { mutableStateOf("") }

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
                selectedLandName = lands.firstOrNull()?.name ?: "Toàn nông trại"
                date = today()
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
                        val dueMillis = parsedDate.atTime(9, 0)
                            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        val editingTarget = editingReminder
                        if (editingTarget != null) {
                            val originalScope = editingTarget.plotName ?: "Toàn nông trại"
                            val nextPlantingId = when {
                                selectedLandName == originalScope -> editingTarget.plantingId
                                selectedLandName == "Toàn nông trại" -> null
                                else -> {
                                    val plotId = lands.firstOrNull { it.name == selectedLandName }?.id
                                    plantings.firstOrNull { it.plotId == plotId }?.id
                                }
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
                            val matchedPlantingId = plantings.firstOrNull { it.plotId == matchedPlotId }?.id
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
