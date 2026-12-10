package com.example.agriculture_management.ui

import android.app.DatePickerDialog
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agriculture_management.data.local.dao.FarmReportSummary
import com.example.agriculture_management.data.local.entity.ExpenseEntity
import com.example.agriculture_management.platform.file.CropImageStore
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CropIcon(name: String, modifier: Modifier = Modifier) {
    val color=if(name=="Cà chua" || name=="Ớt") Coral else Forest
    Box(modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(color.copy(alpha=.09f)),contentAlignment=Alignment.Center) {
        if(name=="Khác") Icon(Icons.Outlined.MoreHoriz,null,Modifier.size(30.dp),tint=Muted)
        else Canvas(Modifier.size(34.dp)) {
            val w=size.width;val h=size.height
            fun point(x: Float,y: Float)=androidx.compose.ui.geometry.Offset(w*x,h*y)
            fun leaf(x: Float,y: Float,tipX: Float,tipY: Float,shade: Color) {
                drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(w*x,h*y);quadraticTo(w*(tipX-.35f),h*tipY,w*tipX,h*tipY)
                    quadraticTo(w*(tipX+.27f),h*(y-.13f),w*x,h*y);close()
                },shade)
                drawLine(Color(0xFFD6E9AE),point(x,y),point(tipX,tipY),1.dp.toPx())
            }
            when(name) {
                "Cà chua" -> {
                    drawCircle(Color(0xFFB92E26),w*.36f,point(.5f,.59f))
                    drawCircle(Color(0xFFE14E35),w*.32f,point(.47f,.55f))
                    drawOval(Color(0xFFFF9870),point(.27f,.38f),androidx.compose.ui.geometry.Size(w*.14f,h*.24f))
                    drawPath(androidx.compose.ui.graphics.Path().apply {
                        moveTo(w*.49f,h*.36f);lineTo(w*.24f,h*.24f);lineTo(w*.42f,h*.25f)
                        lineTo(w*.4f,h*.12f);lineTo(w*.53f,h*.25f);lineTo(w*.75f,h*.19f)
                        lineTo(w*.62f,h*.32f);lineTo(w*.71f,h*.4f);lineTo(w*.51f,h*.35f);close()
                    },Forest)
                    drawLine(Forest,point(.49f,.3f),point(.56f,.08f),2.dp.toPx())
                }
                "Ớt" -> {
                    drawPath(androidx.compose.ui.graphics.Path().apply {
                        moveTo(w*.58f,h*.25f);cubicTo(w*.99f,h*.48f,w*.51f,h*.87f,w*.12f,h*.94f)
                        cubicTo(w*.43f,h*.62f,w*.39f,h*.35f,w*.58f,h*.25f);close()
                    },Color(0xFFD83F34))
                    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(w*.6f,h*.37f);quadraticTo(w*.62f,h*.58f,w*.32f,h*.79f) },
                        Color(0xFFFF9D78),style=androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                    drawPath(androidx.compose.ui.graphics.Path().apply {moveTo(w*.53f,h*.3f);quadraticTo(w*.7f,h*.19f,w*.74f,h*.06f)},Forest,style=androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                }
                "Rau muống" -> {
                    drawLine(Forest,point(.32f,.97f),point(.66f,.10f),1.5.dp.toPx())
                    leaf(.36f,.84f,.17f,.38f,Leaf);leaf(.45f,.65f,.75f,.13f,Forest);leaf(.52f,.87f,.90f,.4f,Leaf)
                }
                else -> {
                    leaf(.46f,.94f,.24f,.2f,Forest);leaf(.52f,.91f,.7f,.12f,Leaf)
                    leaf(.49f,.9f,.44f,.05f,Color(0xFF6E9A47));leaf(.42f,.87f,.12f,.40f,Leaf)
                    leaf(.53f,.93f,.86f,.38f,Color(0xFF629846))
                }
            }
        }
    }
}

@Composable
fun UriPhoto(
    uriString: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(14.dp),
    fallback: @Composable () -> Unit
) {
    val context = LocalContext.current
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, uriString) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val raw = uriString?.trim().orEmpty()
            if (raw.isBlank()) null else runCatching {
                val uri = if (raw.startsWith("/")) Uri.fromFile(java.io.File(raw)) else Uri.parse(raw)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                        val scale = minOf(1f, 1000f / info.size.width.coerceAtLeast(1))
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                    }.asImageBitmap()
                } else {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)?.asImageBitmap()
                    }
                }
            }.getOrNull()
        }
    }
    if (bitmap != null) {
        Image(bitmap!!, contentDescription, modifier.clip(shape), contentScale = ContentScale.Crop)
    } else {
        fallback()
    }
}

@Composable
fun CropThumbnail(name: String, photoUri: String?, modifier: Modifier = Modifier.size(46.dp)) {
    UriPhoto(
        uriString = photoUri,
        contentDescription = name,
        modifier = modifier,
        fallback = { CropIcon(name, modifier) }
    )
}

@Composable
fun LandImage(land: Land, modifier: Modifier) {
    UriPhoto(
        uriString = land.photo,
        contentDescription = land.name,
        modifier = modifier,
        fallback = { FarmArt(modifier) }
    )
}

@Composable
fun LocalPhotoPicker(
    photoUri: String,
    targetDirName: String,
    filePrefix: String,
    emptyHint: String,
    contentDescription: String,
    saving: Boolean,
    previewHeight: Dp = 140.dp,
    allowRemove: Boolean = false,
    onPhotoChanged: (String) -> Unit,
    onError: (String) -> Unit,
    onProcessingChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCaptureUri by rememberSaveable { mutableStateOf("") }
    var processingImage by remember { mutableStateOf(false) }

    fun setProcessing(busy: Boolean) {
        processingImage = busy
        onProcessingChanged(busy)
    }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            setProcessing(true)
            onError("")
            scope.launch {
                val saved = CropImageStore.persistImageFromUri(
                    context = context,
                    sourceUri = uri,
                    cleanupCacheUri = false,
                    targetDirName = targetDirName,
                    filePrefix = filePrefix
                )
                setProcessing(false)
                saved.onSuccess(onPhotoChanged).onFailure { err ->
                    onError(err.message ?: "Không thể lưu ảnh đã chọn.")
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val rawUri = pendingCaptureUri
        pendingCaptureUri = ""
        if (captured && rawUri.isNotBlank()) {
            setProcessing(true)
            onError("")
            scope.launch {
                val saved = CropImageStore.persistImageFromUri(
                    context = context,
                    sourceUri = Uri.parse(rawUri),
                    cleanupCacheUri = true,
                    targetDirName = targetDirName,
                    filePrefix = filePrefix
                )
                setProcessing(false)
                saved.onSuccess(onPhotoChanged).onFailure { err ->
                    onError(err.message ?: "Không thể lưu ảnh chụp.")
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(previewHeight)
            .clip(RoundedCornerShape(14.dp))
            .background(Pale.copy(alpha = .55f))
            .clickable(enabled = !processingImage && !saving) {
                galleryPicker.launch(arrayOf("image/*"))
            },
        contentAlignment = Alignment.Center
    ) {
        if (photoUri.isNotBlank()) {
            UriPhoto(
                uriString = photoUri,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                fallback = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconTile(Icons.Outlined.PhotoLibrary)
                        Text("Không đọc được ảnh, nhấn để chọn lại", fontSize = 11.sp, color = Coral)
                    }
                }
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconTile(Icons.Outlined.PhotoCamera)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (processingImage) "Đang xử lý ảnh..." else emptyHint,
                    fontSize = 12.sp,
                    color = Muted
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            enabled = !processingImage && !saving,
            onClick = { galleryPicker.launch(arrayOf("image/*")) },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("Thư viện", fontSize = 12.sp)
        }
        OutlinedButton(
            enabled = !processingImage && !saving,
            onClick = {
                val captureUri = runCatching { CropImageStore.createTempCaptureUri(context) }.getOrNull()
                if (captureUri == null) {
                    onError("Không thể khởi tạo tệp chụp ảnh.")
                } else {
                    pendingCaptureUri = captureUri.toString()
                    cameraLauncher.launch(captureUri)
                }
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Icon(Icons.Outlined.CameraAlt, null, Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("Chụp ảnh", fontSize = 12.sp)
        }
        if (allowRemove && photoUri.isNotBlank()) {
            TextButton(
                enabled = !processingImage && !saving,
                onClick = { onPhotoChanged("") },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text("Xóa ảnh", fontSize = 12.sp, color = Coral)
            }
        }
    }
}

@Composable
fun HomeScreen(
    state: FarmState,
    go: (Screen) -> Unit,
    detail: (String) -> Unit,
    lands: List<Land> = state.lands,
    displayName: String = state.name.ifBlank { "Anh Nông Dân" },
    farmName: String = "",
    cropsCount: Int = 0,
    report: FarmReportSummary = FarmReportSummary(),
    recentLogs: List<FarmLog> = state.logs,
    plantings: List<com.example.agriculture_management.domain.model.PlantingSummary> = emptyList(),
    cropPhotos: Map<String, String?> = emptyMap(),
    inventoryTotalKg: Int = state.products.sumOf { it.quantity },
    pendingReminders: Int = state.reminders.count { !it.done },
    onQuickRecord: (Int) -> Unit = { go(Screen.QuickAction) }
) {
    val vndFormatter = remember { NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")) }
    val greeting = remember { vietnameseGreeting(LocalTime.now().hour) }
    val todayLine = remember { vietnameseFullDate(LocalDate.now()) }

    val harvestKgText = remember(report.totalHarvestGrams) {
        val kg = report.totalHarvestGrams / 1000.0
        if (report.totalHarvestGrams % 1000L == 0L) "${report.totalHarvestGrams / 1000L} kg"
        else String.format(Locale.forLanguageTag("vi-VN"), "%.1f kg", kg)
    }

    val harvestGrowth = remember(report.monthlyHarvest) {
        val ordered = report.monthlyHarvest.sortedBy { it.yearMonth }
        if (ordered.size >= 2) {
            computeGrowthPercent(ordered.last().totalGrams, ordered[ordered.lastIndex - 1].totalGrams)
        } else null
    }
    val revenueGrowth = remember(report.monthlyRevenue) {
        val ordered = report.monthlyRevenue.sortedBy { it.yearMonth }
        if (ordered.size >= 2) {
            computeGrowthPercent(ordered.last().totalVnd, ordered[ordered.lastIndex - 1].totalVnd)
        } else null
    }
    val expenseGrowth = remember(report.monthlyExpense) {
        val ordered = report.monthlyExpense.sortedBy { it.yearMonth }
        if (ordered.size >= 2) {
            computeGrowthPercent(ordered.last().totalVnd, ordered[ordered.lastIndex - 1].totalVnd)
        } else null
    }

    val harvestSpark = remember(report.monthlyHarvest) {
        report.monthlyHarvest.sortedBy { it.yearMonth }.map { it.totalGrams.toFloat() }
    }
    val revenueSpark = remember(report.monthlyRevenue) {
        report.monthlyRevenue.sortedBy { it.yearMonth }.map { it.totalVnd.toFloat() }
    }
    val expenseSpark = remember(report.monthlyExpense) {
        report.monthlyExpense.sortedBy { it.yearMonth }.map { it.totalVnd.toFloat() }
    }

    val featuredPlanting = remember(plantings) {
        plantings.firstOrNull { it.status == "ACTIVE" } ?: plantings.firstOrNull()
    }
    val featuredPlotName = remember(featuredPlanting, lands) {
        featuredPlanting?.let { p -> lands.firstOrNull { it.id == p.plotId }?.name } ?: ""
    }
    val featuredProgress = remember(featuredPlanting) {
        featuredPlanting?.let { computePlantingProgress(it.plantedOn, it.expectedHarvestOn) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Top Header: Avatar + Greeting + Notification Bell
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Pale)
                    .clickable { go(Screen.Profile) },
                contentAlignment = Alignment.Center
            ) {
                FarmArt(Modifier.fillMaxSize(), farmer = true)
            }
            Column(Modifier.weight(1f)) {
                Text(greeting, color = Muted, fontSize = 12.sp)
                Text(
                    "$displayName!",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1
                )
                Text(
                    if (farmName.isNotBlank()) "$todayLine • $farmName" else todayLine,
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
            Box {
                IconButton(
                    onClick = { go(Screen.Reminders) },
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                ) {
                    Icon(Icons.Outlined.NotificationsNone, "Nhắc việc", tint = Ink, modifier = Modifier.size(22.dp))
                }
                if (pendingReminders > 0) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 8.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Coral)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Scenic Hero Banner
        HeroFarmBanner()

        Spacer(Modifier.height(14.dp))

        // Active Season Progress Card ("Vụ mùa hiện tại")
        FarmCard(
            Modifier.clickable {
                if (featuredPlanting != null) detail(featuredPlanting.plotId)
                else go(Screen.AddPlanting)
            }
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Vụ mùa hiện tại", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Ink)
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Xem chi tiết", tint = Muted, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(10.dp))
            if (featuredPlanting != null && featuredProgress != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CropThumbnail(
                        name = featuredPlanting.cropName,
                        photoUri = cropPhotos[featuredPlanting.cropId],
                        modifier = Modifier.size(46.dp)
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            if (featuredPlotName.isNotBlank()) "${featuredPlanting.cropName} - $featuredPlotName"
                            else featuredPlanting.cropName,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = Ink
                        )
                        val remainText = when {
                            featuredPlanting.status == "PLANNED" -> "Dự kiến ${featuredProgress.plantedDisplay}"
                            featuredProgress.daysRemaining > 0 -> "Từ ${featuredProgress.plantedDisplay} • Còn ${featuredProgress.daysRemaining} ngày"
                            else -> "Từ ${featuredProgress.plantedDisplay} • Sẵn sàng thu hoạch"
                        }
                        Text(remainText, fontSize = 11.sp, color = Muted)
                    }
                    CircularProgressRing(
                        percent = featuredProgress.percent,
                        size = 54.dp,
                        strokeWidth = 5.5.dp,
                        activeColor = if (featuredPlanting.status == "PLANNED") Violet else Forest
                    )
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconTile(Icons.Outlined.Spa, Forest, 44)
                    Column(Modifier.weight(1f)) {
                        Text("Chưa có vụ mùa đang trồng", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        Text(
                            if (lands.isEmpty()) "Nhấn để thêm thửa đất & bắt đầu trồng trọt ($cropsCount loại cây)"
                            else "Nhấn để tạo vụ mùa mới trên ${lands.size} thửa đất của bạn",
                            fontSize = 11.sp,
                            color = Forest
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 2x2 KPI Stats Grid with Mini Sparklines
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiSparkCard(
                title = "Sản lượng",
                value = harvestKgText,
                icon = Icons.Outlined.Eco,
                accentColor = Forest,
                cardTint = Color(0xFFE7F3E2),
                growthPercent = harvestGrowth,
                sparkPoints = harvestSpark,
                modifier = Modifier.weight(1f)
            ) { go(Screen.Report) }
            KpiSparkCard(
                title = "Doanh thu",
                value = "${vndFormatter.format(report.totalRevenueVnd)} đ",
                icon = Icons.Outlined.MonetizationOn,
                accentColor = Color(0xFFD6982B),
                cardTint = Color(0xFFFCF3DC),
                growthPercent = revenueGrowth,
                sparkPoints = revenueSpark,
                modifier = Modifier.weight(1f)
            ) { go(Screen.Report) }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiSparkCard(
                title = "Chi phí",
                value = "${vndFormatter.format(report.totalExpenseVnd)} đ",
                icon = Icons.Outlined.AccountBalanceWallet,
                accentColor = Coral,
                cardTint = Color(0xFFFBEAE7),
                growthPercent = expenseGrowth,
                sparkPoints = expenseSpark,
                modifier = Modifier.weight(1f)
            ) { go(Screen.Report) }
            KpiSparkCard(
                title = "Tồn kho",
                value = "${number(inventoryTotalKg)} kg",
                icon = Icons.Outlined.Inventory2,
                accentColor = Color(0xFF3E84C2),
                cardTint = Color(0xFFE5F1FB),
                growthPercent = if (inventoryTotalKg > 0) null else 0,
                sparkPoints = listOf(0.3f, 0.45f, 0.4f, 0.7f, 0.65f),
                modifier = Modifier.weight(1f)
            ) { go(Screen.Inventory) }
        }

        // Quick Actions ("Thao tác nhanh" — 4 tiles)
        Section("Thao tác nhanh")
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickShortcutTile("Thêm nhật ký", Icons.Outlined.EditNote, Forest, Color(0xFFE8F3E3), Modifier.weight(1f)) {
                onQuickRecord(3)
            }
            QuickShortcutTile("Bán hàng", Icons.Outlined.ShoppingCart, Color(0xFFD88A28), Color(0xFFFCF2DD), Modifier.weight(1f)) {
                onQuickRecord(1)
            }
            QuickShortcutTile("Thu hoạch", Icons.Outlined.Agriculture, Forest, Color(0xFFE8F3E3), Modifier.weight(1f)) {
                onQuickRecord(0)
            }
            QuickShortcutTile("Khác", Icons.Outlined.MoreHoriz, Ink, Color(0xFFEDF0EA), Modifier.weight(1f)) {
                go(Screen.QuickAction)
            }
        }

        // Recent Activities ("Hoạt động gần đây")
        Section("Hoạt động gần đây", "Xem tất cả") { go(Screen.Logs) }
        if (recentLogs.isEmpty()) {
            FarmCard(Modifier.clickable { onQuickRecord(0) }) {
                Text("Chưa có hoạt động nào.", fontWeight = FontWeight.Medium)
                Text("Nhấn nút + bên dưới để ghi thu hoạch, bán hàng, nhật ký hoặc chi phí.", fontSize = 12.sp, color = Muted)
            }
        } else {
            recentLogs.take(3).forEach {
                LogCard(it)
                Spacer(Modifier.height(10.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun QuickShortcutTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    tileBg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(tileBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, label, tint = tint, modifier = Modifier.size(21.dp))
        }
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Ink, maxLines = 1)
    }
}

@Composable
fun LandRow(
    land: Land,
    primaryPlanting: com.example.agriculture_management.domain.model.PlantingSummary? = null,
    hasCompletedHistory: Boolean = false,
    onClick: () -> Unit
) {
    val statusLabel: String
    val statusColor: Color
    val statusBg: Color
    when {
        primaryPlanting?.status == "ACTIVE" -> {
            statusLabel = "Đang trồng"
            statusColor = Forest
            statusBg = Color(0xFFE7F3E2)
        }
        primaryPlanting?.status == "PLANNED" -> {
            statusLabel = "Chuẩn bị trồng"
            statusColor = Color(0xFFC48215)
            statusBg = Color(0xFFFCF3DC)
        }
        hasCompletedHistory -> {
            statusLabel = "Đã thu hoạch"
            statusColor = Color(0xFF566B5E)
            statusBg = Color(0xFFECEFE9)
        }
        land.crop.isNotBlank() -> {
            statusLabel = "Đang trồng"
            statusColor = Forest
            statusBg = Color(0xFFE7F3E2)
        }
        else -> {
            statusLabel = "Để trống"
            statusColor = Muted
            statusBg = Color(0xFFF0F2ED)
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(92.dp)) {
            LandImage(land, Modifier.fillMaxSize())
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xB31B261A))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    "${number(land.area)} m²",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(land.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp), tint = Muted)
            }
            Text(
                primaryPlanting?.cropName ?: land.crop.ifBlank { "Chưa chọn cây trồng" },
                fontSize = 12.sp,
                color = Muted,
                maxLines = 1
            )
            Row(
                Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(statusBg)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                Text(statusLabel, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = statusColor)
            }
            if (primaryPlanting != null) {
                if (primaryPlanting.status == "PLANNED") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.CalendarMonth, null, tint = Muted, modifier = Modifier.size(12.dp))
                        Text("Dự kiến: ${plantingDate(primaryPlanting.plantedOn)}", fontSize = 10.sp, color = Muted)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.CalendarMonth, null, tint = Muted, modifier = Modifier.size(12.dp))
                        Text("Gieo trồng: ${plantingDate(primaryPlanting.plantedOn)}", fontSize = 10.sp, color = Muted)
                    }
                    Text("Thu hoạch: ${plantingDate(primaryPlanting.expectedHarvestOn)}", fontSize = 10.sp, color = Muted, modifier = Modifier.padding(start = 16.dp))
                }
            } else if (land.crop.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Outlined.CalendarMonth, null, tint = Muted, modifier = Modifier.size(12.dp))
                    Text("Gieo trồng: ${land.planted} • Thu hoạch: ${land.harvest}", fontSize = 10.sp, color = Muted)
                }
            }
        }
    }
}

@Composable
fun LandListScreen(
    state: FarmState,
    back: () -> Unit,
    add: () -> Unit,
    detail: (String) -> Unit,
    lands: List<Land> = state.lands,
    archivedLands: List<Land> = emptyList(),
    onRestorePlot: ((String) -> Unit)? = null,
    plantings: List<com.example.agriculture_management.domain.model.PlantingSummary> = emptyList(),
    plantingHistory: List<com.example.agriculture_management.domain.model.PlantingSummary> = emptyList(),
    addPlanting: () -> Unit = add,
    openCrops: () -> Unit = {}
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showSummaryDialog by rememberSaveable { mutableStateOf(false) }

    val plantingsByPlot = remember(plantings) { plantings.groupBy { it.plotId } }
    val historyByPlot = remember(plantingHistory) { plantingHistory.groupBy { it.plotId } }

    fun isGrowing(land: Land): Boolean =
        plantingsByPlot[land.id].orEmpty().isNotEmpty() || (plantings.isEmpty() && land.crop.isNotBlank())

    fun isHarvested(land: Land): Boolean =
        !isGrowing(land) && (historyByPlot[land.id].orEmpty().any { it.status == "COMPLETED" } || (plantings.isEmpty() && land.crop.isBlank()))

    val growingCount = lands.count { isGrowing(it) }
    val harvestedCount = lands.count { isHarvested(it) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Header: "Quản lý thửa đất" + Add + Map/Summary icon
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Quản lý thửa đất", style = MaterialTheme.typography.headlineSmall, color = Ink)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = add,
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(Pale)
                ) {
                    Icon(Icons.Outlined.Add, "Thêm thửa đất", tint = Forest, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { showSummaryDialog = true },
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(Color.White)
                ) {
                    Icon(Icons.Outlined.Map, "Tổng quan nông trại", tint = Forest, modifier = Modifier.size(20.dp))
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Tìm thửa đất, loại cây trồng...", color = Muted, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Outlined.Search, "Tìm kiếm", tint = Muted, modifier = Modifier.size(20.dp)) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Outlined.Close, "Xóa tìm kiếm", tint = Muted, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = Line,
                focusedBorderColor = Forest,
                unfocusedContainerColor = Color.White,
                focusedContainerColor = Color.White
            )
        )

        Spacer(Modifier.height(14.dp))

        // Filter Pills with live counts
        val filterLabels = listOf(
            "Tất cả (${lands.size})",
            "Đang trồng ($growingCount)",
            "Đã thu hoạch ($harvestedCount)",
            "Đã ẩn (${archivedLands.size})"
        )
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filterLabels.forEachIndexed { idx, label ->
                val isSelected = selected == idx
                Box(
                    Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (isSelected) Forest else Color.White)
                        .clickable { selected = idx }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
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

        val cleanQuery = searchQuery.trim().lowercase()
        if (selected == 3) {
            val filteredArchived = archivedLands.filter {
                cleanQuery.isBlank() || it.name.lowercase().contains(cleanQuery) || it.location.lowercase().contains(cleanQuery)
            }
            if (filteredArchived.isEmpty()) {
                FarmCard {
                    Text("Chưa có thửa đất nào được lưu trữ.", color = Muted)
                }
            } else {
                filteredArchived.forEach { land ->
                    FarmCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LandImage(land, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(land.name, fontWeight = FontWeight.SemiBold)
                                Text("${number(land.area)} m²", color = Muted, fontSize = 12.sp)
                                if (land.location.isNotBlank()) Text(land.location, color = Muted, fontSize = 11.sp)
                            }
                            if (onRestorePlot != null) {
                                OutlinedButton(
                                    onClick = { onRestorePlot(land.id) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Khôi phục", fontSize = 12.sp, color = Forest)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        } else {
            val filtered = lands.filter { land ->
                val matchesTab = when (selected) {
                    1 -> isGrowing(land)
                    2 -> isHarvested(land)
                    else -> true
                }
                val plotCrops = plantingsByPlot[land.id].orEmpty().joinToString(" ") { it.cropName }
                val matchesSearch = cleanQuery.isBlank() ||
                    land.name.lowercase().contains(cleanQuery) ||
                    land.crop.lowercase().contains(cleanQuery) ||
                    land.location.lowercase().contains(cleanQuery) ||
                    plotCrops.lowercase().contains(cleanQuery)
                matchesTab && matchesSearch
            }
            filtered.forEach { land ->
                val activeOrPlanned = plantingsByPlot[land.id].orEmpty().let { list ->
                    list.firstOrNull { it.status == "ACTIVE" } ?: list.firstOrNull()
                }
                val hasHistory = historyByPlot[land.id].orEmpty().any { it.status == "COMPLETED" }
                LandRow(
                    land = land,
                    primaryPlanting = activeOrPlanned,
                    hasCompletedHistory = hasHistory
                ) { detail(land.id) }
                Spacer(Modifier.height(12.dp))
            }
            if (filtered.isEmpty()) {
                if (lands.isEmpty()) EmptyContent(add)
                else FarmCard {
                    Text("Không tìm thấy thửa đất phù hợp.", fontWeight = FontWeight.Medium)
                    Text("Thử đổi từ khóa tìm kiếm hoặc chọn bộ lọc khác.", fontSize = 12.sp, color = Muted)
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Bottom CTA Card: "Tạo vụ mùa mới"
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Pale)
                .clickable { if (lands.isEmpty()) add() else addPlanting() }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Forest),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Add, "Tạo vụ mùa mới", tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("Tạo vụ mùa mới", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
                Text("Chọn thửa đất và bắt đầu trồng trọt", fontSize = 11.sp, color = Forest)
            }
            LeafMark(Modifier.size(34.dp))
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showSummaryDialog) {
        val totalArea = lands.sumOf { it.area }
        AlertDialog(
            onDismissRequest = { showSummaryDialog = false },
            title = { Text("Tổng quan diện tích") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• Tổng số thửa đất: ${lands.size} thửa")
                    Text("• Tổng diện tích: ${number(totalArea)} m²")
                    Text("• Đang trồng: $growingCount thửa")
                    Text("• Đã thu hoạch / Để trống: ${lands.size - growingCount} thửa")
                }
            },
            confirmButton = {
                TextButton(onClick = { showSummaryDialog = false; openCrops() }) { Text("Quản lý cây trồng") }
            },
            dismissButton = {
                TextButton(onClick = { showSummaryDialog = false }) { Text("Đóng") }
            }
        )
    }
}

@Composable
fun LandDetailScreen(
    land: Land,
    state: FarmState,
    back: () -> Unit,
    edit: () -> Unit,
    plant: () -> Unit,
    plantings: List<com.example.agriculture_management.domain.model.PlantingSummary>? = null,
    plotLogs: List<FarmLog>? = null,
    plotExpenses: List<ExpenseEntity>? = null,
    plantingHistory: List<com.example.agriculture_management.domain.model.PlantingSummary> = emptyList(),
    cropPhotos: Map<String, String?> = emptyMap(),
    onCompletePlanting: ((String) -> Unit)? = null,
    onCancelPlanting: ((String) -> Unit)? = null,
    onArchivePlot: (() -> Unit)? = null,
    onActivatePlanting: ((String) -> Unit)? = null
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var confirmAction by remember { mutableStateOf<Pair<String, com.example.agriculture_management.domain.model.PlantingSummary>?>(null) }
    var confirmArchive by remember { mutableStateOf(false) }

    Page(land.name,back,action={IconButton(onClick=edit) { Icon(Icons.Outlined.Edit,"Chỉnh sửa") }}) {
        LandImage(land,Modifier.fillMaxWidth().height(210.dp))
        Row(Modifier.fillMaxWidth().padding(vertical=18.dp),horizontalArrangement=Arrangement.SpaceBetween) {
            Text("◉  ${number(land.area)} m²",color=Muted,fontSize=13.sp);Badge(if(land.crop.isBlank()) "Để trống" else "Đang trồng")
        }
        Tabs(listOf("Tổng quan","Cây trồng","Nhật ký","Chi phí"),tab) { tab=it }
        Spacer(Modifier.height(20.dp))
        when(tab) {
            0,1 -> {
                if (plantings != null) {
                    if (plantings.isEmpty()) Text("Chưa có vụ trồng trên thửa đất này.", color=Muted)
                    plantings.forEach { row ->
                        val isPlanned = row.status == "PLANNED"
                        FarmCard {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                CropThumbnail(row.cropName, cropPhotos[row.cropId], Modifier.size(44.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(row.cropName, fontWeight=FontWeight.SemiBold)
                                        Badge(if (isPlanned) "Dự kiến" else "Đang trồng", if (isPlanned) Violet else Forest)
                                    }
                                    Text("Diện tích ${plantingArea(row.areaM2x100)} m²", color=Forest, fontSize = 13.sp)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("Ngày trồng: ${plantingDate(row.plantedOn)}", color=Muted, fontSize = 12.sp)
                            Text("Dự kiến thu hoạch: ${plantingDate(row.expectedHarvestOn)}", color=Muted, fontSize = 12.sp)
                            val showActions = (isPlanned && onActivatePlanting != null) ||
                                (!isPlanned && onCompletePlanting != null) ||
                                onCancelPlanting != null
                            if (showActions) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (isPlanned && onActivatePlanting != null) {
                                        OutlinedButton(
                                            onClick = { confirmAction = "ACTIVATE" to row },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) { Text("Kích hoạt vụ", fontSize = 12.sp, color = Forest) }
                                    }
                                    if (!isPlanned && onCompletePlanting != null) {
                                        OutlinedButton(
                                            onClick = { confirmAction = "COMPLETE" to row },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) { Text("Hoàn thành", fontSize = 12.sp, color = Forest) }
                                    }
                                    if (onCancelPlanting != null) {
                                        TextButton(
                                            onClick = { confirmAction = "CANCEL" to row },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) { Text("Hủy vụ", fontSize = 12.sp, color = Coral) }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    if (plantingHistory.isNotEmpty()) {
                        Section("Lịch sử vụ đã kết thúc")
                        plantingHistory.forEach { row ->
                            val isDone = row.status == "COMPLETED"
                            FarmCard {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(row.cropName, fontWeight = FontWeight.Medium)
                                    Badge(if (isDone) "Hoàn thành" else "Đã hủy", if (isDone) Forest else Muted)
                                }
                                Text("Diện tích ${plantingArea(row.areaM2x100)} m²", fontSize = 12.sp, color = Muted)
                                Text(
                                    "Trồng: ${plantingDate(row.plantedOn)} • Kết thúc: ${plantingDate(row.endedOn ?: row.expectedHarvestOn)}",
                                    fontSize = 11.sp,
                                    color = Muted
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                    Section("Ghi chú");Text(land.note.ifBlank { "Chưa có ghi chú" },color=Muted)
                    if(land.location.isNotBlank()) { Section("Vị trí");Text(land.location,color=Muted) }
                    Spacer(Modifier.height(18.dp))
                    PrimaryButton("Thêm vụ trồng",onClick=plant)
                    TextButton(onClick=edit, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Chỉnh sửa thửa đất") }
                    if (onArchivePlot != null) {
                        TextButton(
                            onClick = { confirmArchive = true },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) { Text("Lưu trữ / Ẩn thửa đất", color = Coral) }
                    }
                }
                else if(land.crop.isBlank()) { EmptyContent(plant) }
                else {
                    land.crop.split(", ").forEach { crop ->
                        FarmCard { Row(verticalAlignment=Alignment.CenterVertically) { CropIcon(crop);Spacer(Modifier.width(12.dp));Column { Text(crop,fontWeight=FontWeight.Medium);Text("Diện tích ${number(land.cropAreas[crop] ?: (land.area/land.crop.split(", ").size))} m²",fontSize=12.sp,color=Muted) } } }
                        Spacer(Modifier.height(10.dp))
                    }
                    FarmCard {
                        Row(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) { Text("Ngày trồng",fontSize=11.sp,color=Muted);Text(land.planted,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(top=7.dp)) }
                            Column(Modifier.weight(1f)) { Text("Ngày thu hoạch dự kiến",fontSize=11.sp,color=Muted);Text(land.harvest,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(top=7.dp)) }
                        }
                    }
                    Section("Ghi chú");Text(land.note.ifBlank { "Chưa có ghi chú" },color=Muted)
                    if(land.location.isNotBlank()) { Section("Vị trí");Text(land.location,color=Muted) }
                    Spacer(Modifier.height(26.dp));PrimaryButton("Chỉnh sửa",pale=true,onClick=edit)
                    TextButton(onClick=plant,modifier=Modifier.align(Alignment.CenterHorizontally)) { Text("＋ Thêm vụ trồng") }
                }
            }
            2 -> {
                val logs = plotLogs ?: state.logs.filter { it.plotId == land.id || it.detail == land.name }
                if (logs.isEmpty()) Text("Chưa có hoạt động cho thửa đất này.", color = Muted)
                logs.forEach { LogCard(it); Spacer(Modifier.height(10.dp)) }
            }
            3 -> {
                if (plotExpenses != null) {
                    val total = plotExpenses.sumOf { it.amountVnd }
                    FarmCard {
                        Text("Tổng chi phí", color = Muted)
                        Text("${number(total)} đ", style = MaterialTheme.typography.headlineSmall)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (plotExpenses.isEmpty()) {
                        Text("Chưa có chi phí gắn với vụ trồng trên thửa đất này.", color = Muted)
                    } else {
                        val fmt = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }
                        plotExpenses.forEach { exp ->
                            val dateStr = java.time.Instant.ofEpochMilli(exp.paidAt)
                                .atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(fmt)
                            LogCard(FarmLog(exp.description, "Danh mục: ${exp.category}", dateStr, 2, exp.amountVnd.toInt(), land.id))
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                } else {
                    val costs = state.logs.filter { (it.plotId == land.id || it.detail == land.name) && it.kind == 2 }
                    FarmCard { Text("Tổng chi phí", color = Muted); Text("${number(costs.sumOf { it.amount })} đ", style = MaterialTheme.typography.headlineSmall) }
                    Spacer(Modifier.height(12.dp))
                    costs.forEach { LogCard(it); Spacer(Modifier.height(10.dp)) }
                }
            }
        }
    }

    confirmAction?.let { (actionType, row) ->
        val isActivate = actionType == "ACTIVATE"
        val isComplete = actionType == "COMPLETE"
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = {
                Text(
                    when {
                        isActivate -> "Kích hoạt vụ trồng?"
                        isComplete -> "Hoàn thành vụ trồng?"
                        else -> "Hủy vụ trồng?"
                    }
                )
            },
            text = {
                Text(
                    when {
                        isActivate -> "Chuyển vụ \"${row.cropName}\" (${plantingArea(row.areaM2x100)} m²) từ Dự kiến sang Đang trồng?"
                        isComplete -> "Kết thúc vụ \"${row.cropName}\" và giải phóng ${plantingArea(row.areaM2x100)} m² diện tích đất?"
                        else -> "Hủy vụ \"${row.cropName}\" (${plantingArea(row.areaM2x100)} m²)? Chỉ hủy được nếu vụ chưa ghi thu hoạch."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmAction = null
                    when {
                        isActivate -> onActivatePlanting?.invoke(row.id)
                        isComplete -> onCompletePlanting?.invoke(row.id)
                        else -> onCancelPlanting?.invoke(row.id)
                    }
                }) {
                    Text(
                        when {
                            isActivate -> "Kích hoạt"
                            isComplete -> "Hoàn thành"
                            else -> "Hủy vụ"
                        },
                        color = if (isActivate || isComplete) Forest else Coral
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmAction = null }) { Text("Đóng") }
            }
        )
    }

    if (confirmArchive) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text("Lưu trữ thửa đất?") },
            text = {
                Text("Thửa \"${land.name}\" sẽ được ẩn khỏi danh sách đang quản lý. Chỉ lưu trữ được khi không còn vụ trồng đang hoạt động.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmArchive = false
                    onArchivePlot?.invoke()
                }) { Text("Lưu trữ", color = Coral) }
            },
            dismissButton = {
                TextButton(onClick = { confirmArchive = false }) { Text("Hủy") }
            }
        )
    }
}

@Composable
fun DateField(label: String, value: String, onChange: (String)->Unit) {
    val context=LocalContext.current
    val format=DateTimeFormatter.ofPattern("dd/MM/yyyy")
    Text(label,fontSize=13.sp,fontWeight=FontWeight.Medium,modifier=Modifier.padding(bottom=8.dp))
    OutlinedButton(onClick={
        val initial=runCatching { LocalDate.parse(value,format) }.getOrDefault(LocalDate.now())
        DatePickerDialog(context,{_,y,m,d -> onChange(LocalDate.of(y,m+1,d).format(format)) },initial.year,initial.monthValue-1,initial.dayOfMonth).show()
    },modifier=Modifier.fillMaxWidth().padding(bottom=17.dp).height(54.dp),shape=RoundedCornerShape(12.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Line),colors=ButtonDefaults.outlinedButtonColors(containerColor=Color.White)) {
        Text(value.ifBlank { "Chọn ngày" },Modifier.weight(1f),color=if(value.isBlank()) Muted else Ink);Icon(Icons.Outlined.CalendarMonth,null,Modifier.size(20.dp))
    }
}

@Composable
fun AddLandScreen(existing: Land?, back: () -> Unit, save: (Land) -> Unit) {
    var name by rememberSaveable(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var area by rememberSaveable(existing?.id) { mutableStateOf(existing?.area?.toString() ?: "") }
    var location by rememberSaveable(existing?.id) { mutableStateOf(existing?.location ?: "") }
    var note by rememberSaveable(existing?.id) { mutableStateOf(existing?.note ?: "") }
    var photo by rememberSaveable(existing?.id) { mutableStateOf(existing?.photo ?: "") }
    var error by rememberSaveable(existing?.id) { mutableStateOf("") }
    var processingImage by remember { mutableStateOf(false) }

    Page(if (existing == null) "Thêm thửa đất" else "Chỉnh sửa thửa đất", back) {
        LocalPhotoPicker(
            photoUri = photo,
            targetDirName = "plot_images",
            filePrefix = "plot",
            emptyHint = "Thêm ảnh (tùy chọn)",
            contentDescription = name.ifBlank { "Ảnh thửa đất" },
            saving = false,
            previewHeight = 150.dp,
            allowRemove = true,
            onPhotoChanged = { photo = it },
            onError = { error = it },
            onProcessingChanged = { processingImage = it }
        )
        Spacer(Modifier.height(18.dp))
        Field("Tên thửa đất", name, { name = it; error = "" }, "Ví dụ: Vườn sau nhà")
        Field("Diện tích (m²)", area, { area = it; error = "" }, "Nhập diện tích", keyboardType = KeyboardType.Number)
        Field("Vị trí", location, { location = it }, "Ví dụ: Xã, Huyện, Tỉnh", trailing = { Icon(Icons.Outlined.LocationOn, null, Modifier.size(18.dp)) })
        Field("Ghi chú", note, { note = it }, "Ghi chú thêm (tùy chọn)", lines = 3)
        if (error.isNotBlank()) Text(error, color = Coral, modifier = Modifier.padding(bottom = 12.dp))
        PrimaryButton(if (processingImage) "Đang xử lý ảnh..." else "Lưu") {
            if (processingImage) return@PrimaryButton
            val parsed = area.toIntOrNull()
            if (name.isBlank() || parsed == null || parsed <= 0) {
                error = "Nhập tên thửa đất và diện tích lớn hơn 0."
            } else {
                save(
                    (existing ?: Land(System.currentTimeMillis().toString(), "", 0)).copy(
                        name = name.trim(),
                        area = parsed,
                        location = location.trim(),
                        note = note.trim(),
                        photo = photo
                    )
                )
            }
        }
    }
}

@Composable
fun ChooseField(label: String, options: List<String>, value: String, choose: (String)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
    Text(label,fontSize=13.sp,fontWeight=FontWeight.Medium,modifier=Modifier.padding(bottom=8.dp))
    Box {
        OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth().padding(bottom=17.dp).heightIn(min=52.dp),shape=RoundedCornerShape(12.dp),
            border=androidx.compose.foundation.BorderStroke(1.dp,Line),colors=ButtonDefaults.outlinedButtonColors(containerColor=Color.White)) {
            Text(value.ifBlank { "Chọn" },Modifier.weight(1f),color=Ink);Icon(Icons.Outlined.ExpandMore,null)
        }
        DropdownMenu(expanded,{expanded=false}) { options.forEach { item -> DropdownMenuItem(text={Text(item)},onClick={choose(item);expanded=false}) } }
    }
    }
}

@Composable
fun EmptyContent(add:()->Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical=40.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.size(160.dp).clip(CircleShape).background(Pale.copy(alpha=.6f)),contentAlignment=Alignment.Center) { LeafMark(Modifier.size(100.dp)) }
        Text("Chưa có dữ liệu",style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(top=28.dp,bottom=10.dp))
        Text("Hãy thêm thửa đất hoặc bắt đầu trồng\nvụ mới để quản lý nông trại của bạn.",color=Muted,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(26.dp));PrimaryButton("Bắt đầu thêm",Modifier.widthIn(max=240.dp),onClick=add)
    }
}
@Composable
fun EmptyScreen(back:()->Unit,add:()->Unit) { Page("",back) { Spacer(Modifier.height(45.dp));EmptyContent(add) } }
