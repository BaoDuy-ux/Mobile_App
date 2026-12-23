package com.example.agriculture_management.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agriculture_management.domain.model.CropOption

@Composable
fun CropsScreen(
    crops: List<CropOption>,
    archivedCrops: List<CropOption> = emptyList(),
    saving: Boolean = false,
    back: () -> Unit,
    onCreateCrop: (name: String, variety: String, growthDays: Int?, note: String, photoUri: String) -> Unit,
    onUpdateCrop: (cropId: String, name: String, variety: String, growthDays: Int?, note: String, photoUri: String?) -> Unit,
    onArchiveCrop: (cropId: String) -> Unit,
    onRestoreCrop: ((cropId: String) -> Unit)? = null
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showForm by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var archivingCrop by remember { mutableStateOf<CropOption?>(null) }

    val editingCrop = crops.firstOrNull { it.id == editingId }

    Page(
        title = "Loại cây trồng",
        back = back,
        action = {
            TextButton(onClick = { editingId = null; showForm = true }, enabled = !saving) {
                Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                Text("Thêm")
            }
        }
    ) {
        Text(
            "Quản lý danh mục cây trồng/củ quả kèm hình ảnh thực tế, giống cây và số ngày sinh trưởng dự kiến.",
            color = Muted,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(14.dp))
        Tabs(listOf("Đang dùng (${crops.size})", "Đã ẩn (${archivedCrops.size})"), selectedTab) {
            selectedTab = it
        }
        Spacer(Modifier.height(16.dp))

        if (selectedTab == 1) {
            if (archivedCrops.isEmpty()) {
                FarmCard {
                    Text("Chưa có loại cây trồng nào bị ẩn.", color = Muted)
                }
            } else {
                archivedCrops.forEach { crop ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(FarmColors.surface)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CropThumbnail(crop.name, crop.photoUri, Modifier.size(48.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(crop.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            val meta = buildList {
                                if (crop.variety.isNotBlank()) add("Giống: ${crop.variety}")
                                if (crop.growthDays != null) add("${crop.growthDays} ngày")
                            }.joinToString(" • ")
                            if (meta.isNotBlank()) Text(meta, fontSize = 12.sp, color = Muted)
                        }
                        if (onRestoreCrop != null) {
                            OutlinedButton(
                                enabled = !saving,
                                onClick = { onRestoreCrop(crop.id) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Khôi phục", fontSize = 12.sp, color = Forest)
                            }
                        }
                    }
                }
            }
        } else if (crops.isEmpty()) {
            FarmCard {
                Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Chưa có loại cây trồng nào", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("Hãy thêm loại cây hoặc củ đầu tiên kèm hình ảnh nhận diện.", color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton("＋  Thêm loại cây trồng") { editingId = null; showForm = true }
                }
            }
        } else {
            crops.forEach { crop ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(FarmColors.surface)
                        .clickable(enabled = !saving) {
                            editingId = crop.id
                            showForm = true
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CropThumbnail(crop.name, crop.photoUri, Modifier.size(52.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(crop.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        val meta = buildList {
                            if (crop.variety.isNotBlank()) add("Giống: ${crop.variety}")
                            if (crop.growthDays != null) add("${crop.growthDays} ngày thu hoạch")
                        }.joinToString(" • ")
                        if (meta.isNotBlank()) Text(meta, fontSize = 12.sp, color = Forest)
                        if (crop.note.isNotBlank()) Text(crop.note, fontSize = 11.sp, color = Muted)
                    }
                    IconButton(onClick = { editingId = crop.id; showForm = true }, enabled = !saving) {
                        Icon(Icons.Outlined.Edit, "Sửa cây trồng", tint = Forest, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = { archivingCrop = crop }, enabled = !saving) {
                        Icon(Icons.Outlined.DeleteOutline, "Ẩn cây trồng", tint = Coral, modifier = Modifier.size(19.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            PrimaryButton("＋  Thêm loại cây trồng", pale = true) {
                editingId = null
                showForm = true
            }
        }
    }

    if (showForm) {
        CropFormDialog(
            existing = editingCrop,
            saving = saving,
            onDismiss = { showForm = false },
            onSave = { name, variety, days, note, photoUri ->
                if (editingCrop == null) {
                    onCreateCrop(name, variety, days, note, photoUri.orEmpty())
                } else {
                    onUpdateCrop(editingCrop.id, name, variety, days, note, photoUri)
                }
                showForm = false
            }
        )
    }

    archivingCrop?.let { target ->
        AlertDialog(
            onDismissRequest = { archivingCrop = null },
            title = { Text("Ẩn loại cây trồng?") },
            text = {
                Text("Loại cây \"${target.name}\" sẽ được ẩn khỏi danh sách chọn vụ trồng mới. Các vụ trồng và nhật ký cũ vẫn được giữ nguyên.")
            },
            confirmButton = {
                TextButton(onClick = {
                    onArchiveCrop(target.id)
                    archivingCrop = null
                }) { Text("Ẩn cây", color = Coral) }
            },
            dismissButton = {
                TextButton(onClick = { archivingCrop = null }) { Text("Hủy") }
            }
        )
    }
}

@Composable
fun CropFormDialog(
    existing: CropOption? = null,
    saving: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (name: String, variety: String, growthDays: Int?, note: String, photoUri: String?) -> Unit
) {
    val isNewCrop = existing == null

    var name by rememberSaveable(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var variety by rememberSaveable(existing?.id) { mutableStateOf(existing?.variety ?: "") }
    var growthDaysText by rememberSaveable(existing?.id) { mutableStateOf(existing?.growthDays?.toString() ?: "") }
    var note by rememberSaveable(existing?.id) { mutableStateOf(existing?.note ?: "") }
    var photoUri by rememberSaveable(existing?.id) { mutableStateOf(existing?.photoUri ?: "") }
    var processingImage by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!saving && !processingImage) onDismiss() },
        title = { Text(if (isNewCrop) "Thêm loại cây / củ" else "Cập nhật cây trồng") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    if (isNewCrop) "Hình ảnh cây hoặc củ *" else "Hình ảnh cây hoặc củ",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                LocalPhotoPicker(
                    photoUri = photoUri,
                    targetDirName = "crop_images",
                    filePrefix = "crop",
                    emptyHint = if (isNewCrop) "Nhấn để chọn ảnh cây / củ (bắt buộc)" else "Nhấn để thêm ảnh cây / củ",
                    contentDescription = name.ifBlank { "Ảnh cây trồng" },
                    saving = saving,
                    previewHeight = 132.dp,
                    allowRemove = false,
                    onPhotoChanged = { photoUri = it },
                    onError = { error = it },
                    onProcessingChanged = { processingImage = it }
                )
                Spacer(Modifier.height(14.dp))
                Field("Tên loại cây / củ *", name, { name = it; error = "" }, "Ví dụ: Cà rốt, Khoai tây, Xà lách")
                Field("Giống cây (tùy chọn)", variety, { variety = it }, "Ví dụ: F1 Rạng Đông")
                Field(
                    "Số ngày thu hoạch dự kiến",
                    growthDaysText,
                    { growthDaysText = it; error = "" },
                    "Ví dụ: 45",
                    keyboardType = KeyboardType.Number
                )
                Field("Ghi chú canh tác", note, { note = it }, "Đặc tính, mật độ, phân bón...", lines = 2)
                if (error.isNotBlank()) Text(error, color = Coral, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && !processingImage,
                onClick = {
                    val cleanName = name.trim()
                    val cleanPhoto = photoUri.trim().ifBlank { null }
                    val parsedDays = if (growthDaysText.isBlank()) null else growthDaysText.trim().toIntOrNull()
                    when {
                        cleanName.isEmpty() -> error = "Vui lòng nhập tên loại cây hoặc củ."
                        isNewCrop && cleanPhoto == null ->
                            error = "Vui lòng chọn hoặc chụp hình ảnh cho loại cây hoặc củ."
                        growthDaysText.isNotBlank() && (parsedDays == null || parsedDays <= 0) ->
                            error = "Số ngày sinh trưởng phải là số nguyên dương."
                        else -> onSave(cleanName, variety.trim(), parsedDays, note.trim(), cleanPhoto)
                    }
                }
            ) {
                Text(if (saving || processingImage) "Đang lưu..." else "Lưu")
            }
        },
        dismissButton = {
            TextButton(enabled = !saving && !processingImage, onClick = onDismiss) { Text("Hủy") }
        }
    )
}
