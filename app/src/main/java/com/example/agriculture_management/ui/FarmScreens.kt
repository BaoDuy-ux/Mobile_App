package com.example.agriculture_management.ui

import android.Manifest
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
import com.example.agriculture_management.data.repository.FarmZoningPolicy
import com.example.agriculture_management.platform.file.CropImageStore
import com.example.agriculture_management.platform.location.DeviceLocation
import com.example.agriculture_management.platform.location.GeoPoint
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CropIcon(name: String, modifier: Modifier = Modifier) {
    val forest = Forest
    val color=if(name=="Cà chua" || name=="Ớt") Coral else forest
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
                    },forest)
                    drawLine(forest,point(.49f,.3f),point(.56f,.08f),2.dp.toPx())
                }
                "Ớt" -> {
                    drawPath(androidx.compose.ui.graphics.Path().apply {
                        moveTo(w*.58f,h*.25f);cubicTo(w*.99f,h*.48f,w*.51f,h*.87f,w*.12f,h*.94f)
                        cubicTo(w*.43f,h*.62f,w*.39f,h*.35f,w*.58f,h*.25f);close()
                    },Color(0xFFD83F34))
                    drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(w*.6f,h*.37f);quadraticTo(w*.62f,h*.58f,w*.32f,h*.79f) },
                        Color(0xFFFF9D78),style=androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                    drawPath(androidx.compose.ui.graphics.Path().apply {moveTo(w*.53f,h*.3f);quadraticTo(w*.7f,h*.19f,w*.74f,h*.06f)},forest,style=androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                }
                "Rau muống" -> {
                    drawLine(forest,point(.32f,.97f),point(.66f,.10f),1.5.dp.toPx())
                    leaf(.36f,.84f,.17f,.38f,Leaf);leaf(.45f,.65f,.75f,.13f,forest);leaf(.52f,.87f,.90f,.4f,Leaf)
                }
                else -> {
                    leaf(.46f,.94f,.24f,.2f,forest);leaf(.52f,.91f,.7f,.12f,Leaf)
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
    onActivatePlanting: ((String) -> Unit)? = null,
    onSplitPlot: ((List<com.example.agriculture_management.domain.model.SplitPlotPart>) -> Unit)? = null,
    saving: Boolean = false
) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var confirmAction by remember { mutableStateOf<Pair<String, com.example.agriculture_management.domain.model.PlantingSummary>?>(null) }
    var confirmArchive by remember { mutableStateOf(false) }
    var showSplitDialog by remember { mutableStateOf(false) }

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
                    if(land.location.isNotBlank() || land.latitude != null) {
                        Section("Vị trí")
                        if (land.location.isNotBlank()) Text(land.location,color=Muted)
                        val point = GeoPoint.parse(land.latitude, land.longitude)
                        if (point != null) {
                            Text("Tọa độ: ${point.format()}", color = Muted, fontSize = 12.sp)
                            TextButton(
                                onClick = { DeviceLocation.openInGoogleMaps(context, point) },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                            ) { Text("Mở trên Google Maps", fontSize = 13.sp) }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    PrimaryButton("Thêm vụ trồng",onClick=plant)
                    if (onSplitPlot != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showSplitDialog = true },
                            enabled = !saving && land.area >= FarmZoningPolicy.minSplitSourceAreaM2().toInt(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.GridView, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Chia nhỏ thửa đất")
                        }
                    }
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

    if (showSplitDialog && onSplitPlot != null) {
        val occupiedArea = plantings.orEmpty().sumOf { it.areaM2x100 }
        SplitPlotDialog(
            land = land,
            occupiedAreaM2x100 = occupiedArea,
            saving = saving,
            onDismiss = { showSplitDialog = false },
            onConfirm = { parts ->
                onSplitPlot(parts)
                showSplitDialog = false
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
    },modifier=Modifier.fillMaxWidth().padding(bottom=17.dp).height(54.dp),shape=RoundedCornerShape(12.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Line),colors=ButtonDefaults.outlinedButtonColors(containerColor=FarmColors.surface)) {
        Text(value.ifBlank { "Chọn ngày" },Modifier.weight(1f),color=if(value.isBlank()) Muted else Ink);Icon(Icons.Outlined.CalendarMonth,null,Modifier.size(20.dp))
    }
}

@Composable
fun AddLandScreen(existing: Land?, back: () -> Unit, save: (Land) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var area by rememberSaveable(existing?.id) { mutableStateOf(existing?.area?.toString() ?: "") }
    var location by rememberSaveable(existing?.id) { mutableStateOf(existing?.location ?: "") }
    var note by rememberSaveable(existing?.id) { mutableStateOf(existing?.note ?: "") }
    var photo by rememberSaveable(existing?.id) { mutableStateOf(existing?.photo ?: "") }
    var error by rememberSaveable(existing?.id) { mutableStateOf("") }
    var processingImage by remember { mutableStateOf(false) }
    var latitude by remember(existing?.id) { mutableStateOf(existing?.latitude) }
    var longitude by remember(existing?.id) { mutableStateOf(existing?.longitude) }
    var locating by remember { mutableStateOf(false) }
    var locationNote by remember(existing?.id) { mutableStateOf("") }

    fun fetchCurrentLocation() {
        if (locating) return
        locating = true
        locationNote = "Đang lấy vị trí hiện tại..."
        scope.launch {
            try {
                val point = DeviceLocation.current(context)
                if (point == null) {
                    locationNote = "Không lấy được vị trí hiện tại. Hãy bật GPS cho thiết bị rồi thử lại."
                } else {
                    val address = DeviceLocation.reverseGeocode(context, point)
                    latitude = point.latitude
                    longitude = point.longitude
                    location = (address?.take(120) ?: point.format())
                    locationNote = "Đã lấy vị trí hiện tại: ${point.format()}"
                    error = ""
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                locationNote = "Không lấy được vị trí hiện tại. Hãy bật GPS cho thiết bị rồi thử lại."
            } finally {
                locating = false
            }
        }
    }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (DeviceLocation.hasPermission(context)) fetchCurrentLocation()
        else locationNote = "Cần quyền truy cập vị trí để lấy vị trí hiện tại."
    }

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
        Field("Diện tích (m²)", area, { area = it; error = "" }, "Tối thiểu ${FarmZoningPolicy.MIN_PLOT_AREA_M2} m²", keyboardType = KeyboardType.Number)
        Field("Vị trí", location, { location = it }, "Ví dụ: Xã, Huyện, Tỉnh", trailing = { Icon(Icons.Outlined.LocationOn, null, Modifier.size(18.dp)) })
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    if (DeviceLocation.hasPermission(context)) fetchCurrentLocation()
                    else locationPermission.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    )
                },
                enabled = !locating,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Outlined.MyLocation, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (locating) "Đang lấy vị trí..." else "Lấy vị trí hiện tại", fontSize = 12.sp)
            }
            val point = GeoPoint.parse(latitude, longitude)
            if (point != null) {
                TextButton(
                    onClick = { DeviceLocation.openInGoogleMaps(context, point) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) { Text("Mở Google Maps", fontSize = 12.sp) }
            }
        }
        if (locationNote.isNotBlank()) {
            Text(locationNote, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
        }
        Field("Ghi chú", note, { note = it }, "Ghi chú thêm (tùy chọn)", lines = 3)
        if (error.isNotBlank()) Text(error, color = Coral, modifier = Modifier.padding(bottom = 12.dp))
        PrimaryButton(if (processingImage) "Đang xử lý ảnh..." else "Lưu") {
            if (processingImage) return@PrimaryButton
            val parsed = area.toIntOrNull()
            if (name.isBlank() || parsed == null || parsed.toLong() < FarmZoningPolicy.MIN_PLOT_AREA_M2) {
                error = "Nhập tên thửa đất và diện tích tối thiểu ${FarmZoningPolicy.MIN_PLOT_AREA_M2} m²."
            } else {
                save(
                    (existing ?: Land(System.currentTimeMillis().toString(), "", 0)).copy(
                        name = name.trim(),
                        area = parsed,
                        location = location.trim(),
                        note = note.trim(),
                        photo = photo,
                        latitude = latitude,
                        longitude = longitude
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
            border=androidx.compose.foundation.BorderStroke(1.dp,Line),colors=ButtonDefaults.outlinedButtonColors(containerColor=FarmColors.surface)) {
            Text(value.ifBlank { "Chọn" },Modifier.weight(1f),color=Ink);Icon(Icons.Outlined.ExpandMore,null)
        }
        DropdownMenu(expanded,{expanded=false}) { options.forEach { item -> DropdownMenuItem(text={Text(item)},onClick={choose(item);expanded=false}) } }
    }
    }
}

@Composable
fun SplitPlotDialog(
    land: Land,
    occupiedAreaM2x100: Long,
    saving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (List<com.example.agriculture_management.domain.model.SplitPlotPart>) -> Unit
) {
    val minPartM2 = FarmZoningPolicy.MIN_PLOT_AREA_M2
    val maxParts = minOf(FarmZoningPolicy.MAX_SPLIT_PARTS.toLong(), land.area.toLong() / minPartM2).toInt()
    val canSplit = maxParts >= 2
    val minFirstM2 = maxOf(((occupiedAreaM2x100 + 99L) / 100L).toInt(), minPartM2.toInt()).coerceAtMost(land.area)

    fun distributeEvenly(count: Int): List<String> {
        if (count <= 1) return listOf(land.area.toString())
        val total = land.area.toLong()
        if (minFirstM2.toLong() + (count - 1) * minPartM2 > total) {
            return List(count) { i -> (if (i == 0) minFirstM2.toLong() else minPartM2).toString() }
        }
        val leftover = total - minFirstM2 - (count - 1) * minPartM2
        val share = leftover / count
        val extra = (leftover % count).toInt()
        return List(count) { i ->
            val base = (if (i == 0) minFirstM2.toLong() else minPartM2) + share + if (i < extra) 1L else 0L
            base.toString()
        }
    }

    fun defaultNames(count: Int): List<String> = List(count) { i ->
        "${land.name} - Ô ${'A' + i}"
    }

    var partCount by rememberSaveable(land.id) { mutableIntStateOf(2) }
    var names by remember(land.id) { mutableStateOf(defaultNames(2)) }
    var areas by remember(land.id) { mutableStateOf(distributeEvenly(2)) }
    var error by remember(land.id) { mutableStateOf("") }

    fun setCount(next: Int) {
        if (!canSplit) return
        val clamped = next.coerceIn(2, maxParts)
        partCount = clamped
        names = defaultNames(clamped)
        areas = distributeEvenly(clamped)
        error = ""
    }

    val parsedAreas = areas.map { it.trim().toLongOrNull() ?: 0L }
    val sumArea = parsedAreas.sum()
    val areaMismatch = sumArea != land.area.toLong()
    val firstTooSmall = parsedAreas.firstOrNull()?.let { it < minFirstM2 } == true
    val notEnoughForCount = canSplit && minFirstM2.toLong() + (partCount - 1) * minPartM2 > land.area.toLong()

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Chia nhỏ thửa đất") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Chia \"${land.name}\" (${number(land.area)} m²) thành nhiều thửa đất nhỏ hơn.",
                    fontSize = 12.sp,
                    color = Muted
                )
                if (!canSplit) {
                    Text(
                        "Thửa ${number(land.area)} m² quá nhỏ để chia: mỗi thửa nhỏ cần tối thiểu $minPartM2 m² và thửa gốc cần ít nhất ${FarmZoningPolicy.minSplitSourceAreaM2()} m².",
                        fontSize = 12.sp,
                        color = Coral
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Số thửa:", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        OutlinedButton(
                            onClick = { setCount(partCount - 1) },
                            enabled = !saving && partCount > 2,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(34.dp)
                        ) { Text("−") }
                        Text("$partCount", fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 4.dp))
                        OutlinedButton(
                            onClick = { setCount(partCount + 1) },
                            enabled = !saving && partCount < maxParts,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(34.dp)
                        ) { Text("+") }
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = { areas = distributeEvenly(partCount); error = "" },
                            enabled = !saving,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) { Text("Chia đều", fontSize = 12.sp) }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(2, 3, 4, 5, 6).filter { it <= maxParts }.forEach { preset ->
                            FilterChip(
                                selected = partCount == preset,
                                onClick = { setCount(preset) },
                                label = { Text("$preset thửa", fontSize = 11.sp) }
                            )
                        }
                    }
                    Text(
                        "Mỗi thửa nhỏ tối thiểu $minPartM2 m² — thửa ${number(land.area)} m² chia được tối đa $maxParts thửa.",
                        fontSize = 11.sp,
                        color = Muted
                    )
                    if (occupiedAreaM2x100 > 0L) {
                        Text(
                            "Lưu ý: Thửa 1 giữ các vụ đang trồng nên cần tối thiểu $minFirstM2 m².",
                            fontSize = 11.sp,
                            color = Forest
                        )
                    }
                    if (notEnoughForCount) {
                        Text(
                            "Không đủ diện tích để chia $partCount thửa: thửa 1 cần tối thiểu $minFirstM2 m², các thửa còn lại từ $minPartM2 m².",
                            fontSize = 11.sp,
                            color = Coral
                        )
                    }
                    repeat(partCount) { index ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = names.getOrElse(index) { "" },
                                onValueChange = { next ->
                                    names = names.toMutableList().apply { set(index, next.take(80)) }
                                    error = ""
                                },
                                label = { Text("Tên thửa ${index + 1}", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1.4f)
                            )
                            OutlinedTextField(
                                value = areas.getOrElse(index) { "" },
                                onValueChange = { next ->
                                    areas = areas.toMutableList().apply { set(index, next.filter(Char::isDigit).take(8)) }
                                    error = ""
                                },
                                label = { Text("m²", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                    }
                    Text(
                        "Tổng diện tích: ${number(sumArea)} / ${number(land.area)} m²",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (areaMismatch || firstTooSmall) Coral else Forest
                    )
                }
                if (error.isNotBlank()) {
                    Text(error, fontSize = 12.sp, color = Coral)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && canSplit,
                onClick = {
                    val parts = (0 until partCount).map { i ->
                        com.example.agriculture_management.domain.model.SplitPlotPart(
                            name = names.getOrElse(i) { "" }.trim(),
                            areaM2 = areas.getOrElse(i) { "" }.trim().toLongOrNull() ?: 0L
                        )
                    }
                    when {
                        parts.any { it.name.isBlank() } -> error = "Vui lòng nhập tên cho tất cả thửa nhỏ."
                        parts.any { it.areaM2 < minPartM2 } -> error = "Diện tích mỗi thửa nhỏ phải tối thiểu $minPartM2 m²."
                        parts.sumOf { it.areaM2 } != land.area.toLong() ->
                            error = "Tổng diện tích phải bằng ${number(land.area)} m²."
                        parts.first().areaM2 < minFirstM2 ->
                            error = "Thửa đầu tiên cần tối thiểu $minFirstM2 m² để giữ các vụ đang trồng."
                        else -> onConfirm(parts)
                    }
                }
            ) { Text(if (saving) "Đang chia..." else "Chia thửa") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Hủy") }
        }
    )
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
