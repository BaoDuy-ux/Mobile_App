package com.example.agriculture_management.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.agriculture_management.data.local.dao.Origin
import com.example.agriculture_management.data.local.dao.PlantingOrigin
import com.example.agriculture_management.data.local.database.FarmDatabaseProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

private fun qrDate(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().toString()

internal fun decimalText(scaled: Long, scale: Int): String =
    BigDecimal.valueOf(scaled, scale).stripTrailingZeros().toPlainString()

internal fun lotOriginText(origin: Origin): String = buildString {
    appendLine(origin.farm.take(100))
    appendLine((origin.cropName ?: "Nông sản").take(100) + " • Lô " + (origin.lotCode ?: "?"))
    origin.plot?.let { appendLine("Thửa: " + it.take(100)) }
    origin.planted?.let { appendLine("Gieo: " + it) }
    if (origin.harvest != null) {
        appendLine("Chăm sóc: " + origin.careCount + " lần")
        appendLine("Thu hoạch: " + qrDate(origin.harvest))
    } else {
        appendLine("Lô điều chỉnh kho • Không có hồ sơ thu hoạch")
    }
    origin.receivedAt?.let { appendLine("Nhập kho: " + qrDate(it)) }
    append("Hạn dùng: " + (origin.expiresOn ?: "Chưa ghi"))
}

internal fun plantingStatusLabel(status: String): String = when (status.trim().uppercase()) {
    "ACTIVE" -> "Đang trồng"
    "PLANNED" -> "Dự kiến"
    "COMPLETED" -> "Đã kết thúc"
    "CANCELLED" -> "Đã hủy"
    else -> status
}

internal fun plantingOriginText(origin: PlantingOrigin): String = buildString {
    appendLine(origin.farm.take(100))
    appendLine("Cây trồng: " + origin.cropName.take(100))
    appendLine("Thửa: " + origin.plot.take(100) + " • " + decimalText(origin.areaM2x100, 2) + " m²")
    appendLine("Gieo: " + origin.plantedOn)
    appendLine("Dự kiến thu hoạch: " + origin.expectedHarvestOn)
    appendLine("Trạng thái: " + plantingStatusLabel(origin.status))
    appendLine("Chăm sóc: " + origin.careCount + " lần")
    append("Đã thu hoạch: " + decimalText(origin.harvestGrams, 3) + " kg")
}

internal fun encodeQrBitmap(content: String, size: Int = 768): Bitmap {
    val matrix = QRCodeWriter().encode(
        content,
        BarcodeFormat.QR_CODE,
        size,
        size,
        mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")
    )
    val pixels = IntArray(size * size) { if (matrix[it % size, it / size]) -16777216 else -1 }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

internal fun saveQrToGallery(context: Context, bitmap: Bitmap, displayName: String): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$displayName.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Nông Sản Xanh")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    return try {
        val written = resolver.openOutputStream(uri)?.use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) } == true
        if (!written) {
            resolver.delete(uri, null, null)
            return false
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    } catch (e: Exception) {
        runCatching { resolver.delete(uri, null, null) }
        false
    }
}

internal fun shareQrBitmap(context: Context, bitmap: Bitmap, fileName: String): Boolean {
    return try {
        val dir = File(context.cacheDir, "qr").apply { mkdirs() }
        val file = File(dir, "$fileName.png")
        file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Mã QR truy xuất nguồn gốc nông sản")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Chia sẻ mã QR"))
        true
    } catch (e: Exception) {
        false
    }
}

@Composable
internal fun QrOriginDialog(title: String, content: String, fileName: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(content) { mutableStateOf<Bitmap?>(null) }
    var error by remember(content) { mutableStateOf("") }
    fun toast(message: String) {
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(content) {
        try {
            bitmap = withContext(Dispatchers.Default) { encodeQrBitmap(content) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "Không thể tạo mã QR cho nội dung này."
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = {
            Row {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    TextButton(enabled = bitmap != null, onClick = {
                        val image = bitmap ?: return@TextButton
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) { saveQrToGallery(context, image, fileName) }
                            toast(if (saved) "Đã lưu ảnh QR vào Thư viện" else "Chưa lưu được ảnh QR")
                        }
                    }) { Text("Lưu ảnh") }
                }
                TextButton(enabled = bitmap != null, onClick = {
                    val image = bitmap ?: return@TextButton
                    scope.launch {
                        val shared = withContext(Dispatchers.IO) { shareQrBitmap(context, image, fileName) }
                        if (!shared) toast("Không thể mở bảng chia sẻ")
                    }
                }) { Text("Chia sẻ") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val image = bitmap
                if (image != null) {
                    Image(image.asImageBitmap(), "Mã QR nguồn gốc", Modifier.fillMaxWidth().aspectRatio(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)))
                    Text(content)
                } else if (error.isNotBlank()) {
                    Text(error)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Đang tạo mã…")
                    }
                }
            }
        }
    )
}

@Composable
internal fun LotOriginQrButton(farmId: String, lotId: String, label: String = "QR nguồn gốc") {
    var open by remember(lotId) { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text(label) }
    if (open) LotOriginQrDialog(farmId, lotId) { open = false }
}

@Composable
internal fun LotOriginQrDialog(farmId: String, lotId: String, onDismiss: () -> Unit) {
    val dao = FarmDatabaseProvider.get(LocalContext.current).harvestAndInventoryDao()
    var content by remember(farmId, lotId) { mutableStateOf<String?>(null) }
    var failed by remember(farmId, lotId) { mutableStateOf(false) }
    LaunchedEffect(farmId, lotId) {
        val origin = runCatching { dao.origin(farmId, lotId) }.getOrNull()
        if (origin == null) failed = true else content = lotOriginText(origin)
    }
    val text = content
    when {
        text != null -> QrOriginDialog("Nguồn gốc lô hàng", text, "qr_lo_${lotId.take(24)}", onDismiss)
        failed -> SimpleQrMessageDialog("Nguồn gốc lô hàng", "Không thể tạo mã cho lô này.", onDismiss)
        else -> SimpleQrMessageDialog("Nguồn gốc lô hàng", "Đang tạo mã…", onDismiss)
    }
}

@Composable
internal fun PlantingOriginQrDialog(farmId: String, plantingId: String, onDismiss: () -> Unit) {
    val dao = FarmDatabaseProvider.get(LocalContext.current).plantingDao()
    var content by remember(farmId, plantingId) { mutableStateOf<String?>(null) }
    var failed by remember(farmId, plantingId) { mutableStateOf(false) }
    LaunchedEffect(farmId, plantingId) {
        val origin = runCatching { dao.plantingOrigin(farmId, plantingId) }.getOrNull()
        if (origin == null) failed = true else content = plantingOriginText(origin)
    }
    val text = content
    when {
        text != null -> QrOriginDialog("Mã QR vụ trồng", text, "qr_vu_${plantingId.take(24)}", onDismiss)
        failed -> SimpleQrMessageDialog("Mã QR vụ trồng", "Không thể tạo mã cho vụ trồng này.", onDismiss)
        else -> SimpleQrMessageDialog("Mã QR vụ trồng", "Đang tạo mã…", onDismiss)
    }
}

@Composable
private fun SimpleQrMessageDialog(title: String, message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } },
        text = { Text(message) }
    )
}
