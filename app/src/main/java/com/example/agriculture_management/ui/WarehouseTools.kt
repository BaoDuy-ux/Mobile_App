package com.example.agriculture_management.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import com.example.agriculture_management.data.local.dao.StockLotDetailRow
import com.example.agriculture_management.data.local.database.FarmDatabaseProvider
import com.example.agriculture_management.data.local.entity.SupplyMove
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.time.*
import java.util.UUID
import kotlinx.coroutines.*

private fun daysLeft(lot: StockLotDetailRow, today: LocalDate): Long? {
    if (lot.availableGrams <= 0) return null
    val day = lot.expiresOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    return day.toEpochDay() - today.toEpochDay()
}

internal fun expiringLots(lots: List<StockLotDetailRow>, today: LocalDate) =
    lots.filter { (daysLeft(it, today) ?: Long.MAX_VALUE) <= 3 }
        .sortedBy { it.expiresOn }

@Composable
internal fun ExpiryBadge(lot: StockLotDetailRow, today: LocalDate) {
    val days = daysLeft(lot, today) ?: return
    if (days <= 3) Text(when {
        days < 0 -> "Đã hết hạn • Không bán"
        days == 0L -> "Hết hạn hôm nay"
        else -> "Còn $days ngày"
    }, color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun WarehouseTools(farmId: String, count: Int, review: () -> Unit) {
    var open by rememberSaveable(farmId) { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text("Kho vật tư • Nhập và xuất")
    }
    if (count > 0) TextButton(onClick = review) {
        Text("$count lô sắp hoặc đã hết hạn • Xem lô", color = MaterialTheme.colorScheme.error)
    }
    if (open) SupplyDialog(farmId) { open = false }
}

private fun quantityText(value: Long) = java.math.BigDecimal.valueOf(value, 3).stripTrailingZeros().toPlainString()
private fun dateText(time: Long) = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toString()

internal fun filterSupplyHistory(moves: List<SupplyMove>, query: String, direction: Int): List<SupplyMove> {
    val keyword = query.trim()
    return moves.filter { move ->
        move.name.contains(keyword, ignoreCase = true) && when (direction) {
            1 -> move.milli > 0
            2 -> move.milli < 0
            else -> true
        }
    }
}

@Composable
private fun SupplyDialog(farmId: String, close: () -> Unit) {
    val db = FarmDatabaseProvider.get(LocalContext.current)
    val dao = db.harvestAndInventoryDao()
    val moves by remember(farmId) { dao.supplies(farmId) }.collectAsState(initial = emptyList())
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("kg") }
    var amount by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var search by rememberSaveable(farmId) { mutableStateOf("") }
    var direction by rememberSaveable(farmId) { mutableIntStateOf(0) }
    val history = remember(moves, search, direction) {
        filterSupplyHistory(moves, search, direction)
    }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun save(sign: Int) {
        val value = runCatching {
            amount.trim().replace(',', '.').takeIf { it.matches(Regex("[0-9]{1,9}([.][0-9]{1,3})?")) }
                ?.toBigDecimal()?.movePointRight(3)?.longValueExact()
        }.getOrNull()
        if (name.isBlank() || unit.isBlank() || value == null || value <= 0) {
            message = "Nhập tên, đơn vị và số lượng dương, tối đa 3 số lẻ."
            return
        }
        val move = SupplyMove(UUID.randomUUID().toString(), farmId, name.trim(), unit.trim().lowercase(),
            sign * value, System.currentTimeMillis())
        busy = true
        scope.launch {
            try {
                val saved = db.withTransaction {
                    val current = dao.balance(farmId, move.name, move.unit)
                    if (current + move.milli < 0) return@withTransaction false
                    dao.saveSupply(move)
                    true
                }
                message = if (saved) "Đã lưu giao dịch" else "Không đủ vật tư để xuất."
                if (saved) amount = ""
            } catch (e: android.database.SQLException) {
                message = "Không thể lưu giao dịch."
            } finally {
                busy = false
            }
        }
    }
    AlertDialog(onDismissRequest = { if (!busy) close() }, title = { Text("Kho vật tư") },
        confirmButton = { TextButton(onClick = close, enabled = !busy) { Text("Đóng") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Tên vật tư") }, singleLine = true)
                OutlinedTextField(unit, { unit = it }, label = { Text("Đơn vị") }, singleLine = true)
                OutlinedTextField(amount, { amount = it }, label = { Text("Số lượng") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { save(1) }, enabled = !busy) { Text("Nhập") }
                    OutlinedButton(onClick = { save(-1) }, enabled = !busy) { Text("Xuất") }
                }
                if (message.isNotBlank()) Text(message)
                Text("Tồn kho • Chạm để chọn", style = MaterialTheme.typography.titleMedium)
                moves.groupBy { it.name to it.unit }.forEach { (key, rows) ->
                    TextButton(onClick = { name = key.first; unit = key.second; message = "" }) {
                        Text(key.first + " • " + quantityText(rows.sumOf { it.milli }) + " " + key.second)
                    }
                }
                Text("Lịch sử", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(search, { search = it }, label = { Text("Tìm tên vật tư") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Tabs(listOf("Tất cả", "Nhập", "Xuất"), direction) { direction = it }
                if (search.isNotEmpty() || direction != 0) {
                    TextButton(onClick = { search = ""; direction = 0 }) { Text("Xóa bộ lọc") }
                }
                if (history.isEmpty()) {
                    Text(if (moves.isEmpty()) "Chưa có giao dịch." else "Không có giao dịch phù hợp.")
                }
                history.forEach {
                    Text(dateText(it.occurredAt) + " • " + it.name + " " +
                        (if (it.milli > 0) "+" else "") + quantityText(it.milli) + " " + it.unit)
                }
            }
        })
}

@Composable
internal fun OriginButton(farmId: String, lot: StockLotDetailRow) {
    var open by remember(lot.lotId) { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("QR nguồn gốc") }
    if (!open) return
    val dao = FarmDatabaseProvider.get(LocalContext.current).harvestAndInventoryDao()
    var details by remember { mutableStateOf("Đang tạo mã…") }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(lot) {
        try {
            val origin = checkNotNull(dao.origin(farmId, lot.lotId))
            details = buildString {
                appendLine(origin.farm.take(100))
                appendLine(lot.cropName.take(100) + " • Lô " + lot.lotCode)
                origin.plot?.let { appendLine("Thửa: " + it.take(100)) }
                origin.planted?.let { appendLine("Gieo: " + it) }
                if (origin.harvest != null) {
                    appendLine("Chăm sóc: " + origin.careCount + " lần")
                    appendLine("Thu hoạch: " + dateText(origin.harvest))
                } else appendLine("Lô điều chỉnh kho • Không có hồ sơ thu hoạch")
                appendLine("Nhập kho: " + dateText(lot.receivedAt))
                append("Hạn dùng: " + (lot.expiresOn ?: "Chưa ghi"))
            }
            val content = details
            bitmap = withContext(Dispatchers.Default) {
                val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 768, 768,
                    mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"))
                val pixels = IntArray(768 * 768) { if (matrix[it % 768, it / 768]) -16777216 else -1 }
                Bitmap.createBitmap(pixels, 768, 768, Bitmap.Config.ARGB_8888)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            details = "Không thể tạo mã cho lô này."
        }
    }
    AlertDialog(onDismissRequest = { open = false }, title = { Text("Nguồn gốc lô hàng") },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Đóng") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                bitmap?.let { Image(it.asImageBitmap(), "QR nguồn gốc", Modifier.fillMaxWidth().aspectRatio(1f)) }
                Text(details)
            }
        })
}
