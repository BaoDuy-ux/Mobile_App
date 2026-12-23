package com.example.agriculture_management.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agriculture_management.data.local.dao.ActivityRecordRow
import com.example.agriculture_management.data.local.dao.ReminderRow
import com.example.agriculture_management.data.local.dao.FarmReportSummary
import com.example.agriculture_management.data.repository.FarmRecordStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val shortDate = DateTimeFormatter.ofPattern("dd/MM")
private val deadlineDate = DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm")

private data class TaskLane(val id: String, val name: String)

private val lanes = listOf(
    TaskLane(FarmRecordStatus.PENDING, "Cần làm"),
    TaskLane(FarmRecordStatus.IN_PROGRESS, "Đang làm"),
    TaskLane(FarmRecordStatus.IN_REVIEW, "Chờ kiểm tra"),
    TaskLane(FarmRecordStatus.DONE, "Hoàn thành")
)

@Composable
internal fun FarmWorkScreen(
    tasks: List<ReminderRow>,
    logs: List<ActivityRecordRow>,
    report: FarmReportSummary,
    saving: Boolean,
    back: () -> Unit,
    openReminders: () -> Unit,
    openReport: () -> Unit,
    move: (String, String) -> Unit
) {
    val colors = FarmColors
    val total = tasks.count { it.status != FarmRecordStatus.CANCELLED }
    val done = tasks.count { it.status == FarmRecordStatus.DONE }
    val progress = if (total == 0) 0 else done * 100 / total
    ReferencePage {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Quay lại") }
            Box(Modifier.weight(1f)) { ReferenceTitle("Điều phối nông trại") }
            TextButton(onClick = openReminders) { Text("Nhắc việc") }
        }
        ReferenceCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressRing(progress, size = 53.dp, activeColor = colors.accent, trackColor = colors.soft)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Tiến độ công việc", fontWeight = FontWeight.Bold, color = colors.text)
                    Text("$done/$total việc hoàn thành", fontSize = 12.sp, color = colors.muted)
                }
                TextButton(onClick = openReport) { Text("Báo cáo") }
            }
        }
        FieldTaskBoard(tasks, saving, move)
        ReferenceCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FieldIrrigationChart(logs)
            }
        }
        ReferenceCard(Modifier.fillMaxWidth(), onClick = openReport) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Tổng sản lượng và doanh thu", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("${referenceKg(report.totalHarvestGrams)} · ${number(report.totalRevenueVnd)} đ", fontSize = 18.sp, color = colors.accent)
                Text("Xem biểu đồ và lọc theo kỳ trong Báo cáo", fontSize = 11.sp, color = colors.muted)
            }
        }
    }
}

@Composable
internal fun FieldTaskBoard(
    tasks: List<ReminderRow>,
    saving: Boolean,
    onMove: (String, String) -> Unit
) {
    var board by rememberSaveable { mutableStateOf(true) }
    val grouped = tasks.filter { it.status != FarmRecordStatus.CANCELLED }
        .sortedBy { it.dueAt }.groupBy { FarmRecordStatus.normalizeReminder(it.status) }
    val colors = FarmColors
    Text("Bảng công việc", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.text)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        lanes.forEach { lane ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(colors.soft).padding(7.dp)) {
                Text(number(grouped[lane.id].orEmpty().size), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.accent)
                Text(lane.name, fontSize = 9.sp, color = colors.text, minLines = 2)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReferenceChip("Theo cột", board, { board = true }, Modifier.weight(1f))
        ReferenceChip("Danh sách", !board, { board = false }, Modifier.weight(1f))
    }
    if (board) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            lanes.forEach { lane ->
                ReferenceCard(Modifier.width(208.dp), colors.surface) {
                    Column(Modifier.fillMaxWidth().padding(9.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val items = grouped[lane.id].orEmpty()
                        Text(lane.name, fontWeight = FontWeight.SemiBold, color = colors.accent, fontSize = 13.sp)
                        if (items.isEmpty()) Text("Chưa có việc", fontSize = 11.sp, color = colors.muted)
                        items.forEach { TaskBoardRow(it, lane, saving, onMove) }
                    }
                }
            }
        }
    } else {
        if (grouped.isEmpty()) Text("Chưa có công việc.", fontSize = 12.sp, color = colors.muted)
        lanes.forEach { lane ->
            grouped[lane.id].orEmpty().takeIf { it.isNotEmpty() }?.let { items ->
                Text(lane.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.accent)
                items.forEach { TaskBoardRow(it, lane, saving, onMove) }
            }
        }
    }
}

@Composable
private fun TaskBoardRow(task: ReminderRow, current: TaskLane, saving: Boolean, move: (String, String) -> Unit) {
    var menu by remember(task.id) { mutableStateOf(false) }
    val colors = FarmColors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(colors.soft)
        .padding(start = 8.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(task.title, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            val due = Instant.ofEpochMilli(task.dueAt).atZone(ZoneId.systemDefault()).format(deadlineDate)
            Text(due, fontSize = 10.sp, color = colors.muted)
            task.plotName?.let { Text(it, fontSize = 10.sp, color = colors.muted) }
        }
        Box {
            IconButton(onClick = { menu = true }, enabled = !saving, modifier = Modifier.size(42.dp)) {
                Icon(Icons.Outlined.MoreHoriz, "Đổi trạng thái ${task.title}", tint = colors.accent)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                lanes.filter { it.id != current.id }.forEach { lane ->
                    DropdownMenuItem(text = { Text(lane.name) }, onClick = { menu = false; move(task.id, lane.id) })
                }
            }
        }
    }
}

@Composable
internal fun FieldIrrigationChart(logs: List<ActivityRecordRow>) {
    val colors = FarmColors
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val days = (6L downTo 0L).map(today::minusDays)
    val measured = logs.asSequence().filter { it.type == "WATER" && it.irrigationMinutes != null }.groupBy {
        Instant.ofEpochMilli(it.performedAt).atZone(zone).toLocalDate()
    }
    val points = days.map { day -> measured[day].orEmpty().sumOf { it.irrigationMinutes?.toLong() ?: 0L } }
    Text("Thời lượng tưới · 7 ngày", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.text)
    val max = points.maxOrNull() ?: 0L
    if (max == 0L) {
        Text("Chưa ghi thời lượng tưới trong 7 ngày qua.", color = colors.muted, fontSize = 11.sp)
        return
    }
    Text("${number(points.sum())} phút", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = colors.text)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        points.forEachIndexed { index, minutes ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(72.dp).widthIn(max = 31.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp)).background(colors.soft), contentAlignment = Alignment.BottomCenter) {
                    if (minutes > 0) Box(Modifier.fillMaxWidth().fillMaxHeight(minutes.toFloat() / max)
                        .clip(RoundedCornerShape(7.dp)).background(colors.action))
                }
                Spacer(Modifier.height(4.dp))
                Text(days[index].format(shortDate), fontSize = 9.sp, color = colors.muted, maxLines = 1)
                if (minutes > 0) Text(number(minutes), fontSize = 9.sp, color = colors.accent)
            }
        }
    }
}
