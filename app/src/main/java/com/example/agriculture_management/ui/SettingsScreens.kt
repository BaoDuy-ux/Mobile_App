package com.example.agriculture_management.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agriculture_management.data.local.entity.UserEntity
import com.example.agriculture_management.data.remote.CloudSyncState
import com.example.agriculture_management.feature.operations.FarmOperationsViewModel
import com.example.agriculture_management.platform.file.FarmPdfExporter
import com.example.agriculture_management.platform.file.FarmPdfInventoryItem
import com.example.agriculture_management.platform.file.FarmPdfReportData
import com.example.agriculture_management.platform.reminder.ReminderNotificationWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.util.AtomicFile
import java.io.File

private fun File.backupLabel(): String =
    if (exists()) java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault())
        .format(java.util.Date(lastModified())) else ""

private fun File.saveSnapshot(json: String) {
    val file = AtomicFile(this)
    val output = file.startWrite()
    try {
        output.write(json.toByteArray(Charsets.UTF_8))
        file.finishWrite(output)
    } catch (e: java.io.IOException) {
        file.failWrite(output)
        throw e
    }
}

@Composable
fun SettingsScreen(
    state: FarmState,
    back: () -> Unit,
    go: (Screen) -> Unit,
    message: (String) -> Unit,
    operationsViewModel: FarmOperationsViewModel? = null,
    onAppearanceChange: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val versionName = remember(context) {
        runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName ?: "1.2.0"
        }.getOrDefault("1.2.0")
    }

    var info by rememberSaveable { mutableStateOf("") }
    var restore by rememberSaveable { mutableStateOf(false) }

    Page("Cài đặt", back) {
        FarmCard {
            MenuRow(Icons.Outlined.AccountCircle, "Hồ sơ cá nhân") { go(Screen.Profile) }; HorizontalDivider(color = Line)
            MenuRow(Icons.Outlined.Straighten, "Đơn vị hiển thị", "kg, m², VNĐ") {
                info = "Ứng dụng sử dụng kilôgam (kg), mét vuông (m²) và Việt Nam đồng (VNĐ)."
            }; HorizontalDivider(color = Line)
            if (onAppearanceChange != null) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.DarkMode, null, tint = Forest, modifier = Modifier.size(21.dp))
                    Text("Giao diện tối", Modifier.weight(1f).padding(start = 13.dp), fontSize = 14.sp)
                    Switch(checked = FarmColors.dark, onCheckedChange = onAppearanceChange)
                }
                HorizontalDivider(color = Line)
            }
            MenuRow(Icons.Outlined.Language, "Ngôn ngữ", "Tiếng Việt") {
                info = "Ứng dụng hỗ trợ Tiếng Việt."
            }; HorizontalDivider(color = Line)
            Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.NotificationsNone, null, tint = Forest, modifier = Modifier.size(21.dp))
                Text("Thông báo nhắc việc", Modifier.weight(1f).padding(start = 13.dp), fontSize = 14.sp)
                Switch(
                    checked = state.notifications,
                    onCheckedChange = { enabled ->
                        state.notifications = enabled
                        state.savePreferences()
                        if (enabled) {
                            ReminderNotificationWorker.schedulePeriodicChecks(context.applicationContext)
                            message("Đã bật thông báo nhắc việc định kỳ")
                        } else {
                            ReminderNotificationWorker.cancelPeriodicChecks(context.applicationContext)
                            message("Đã tắt thông báo nhắc việc định kỳ")
                        }
                    }
                )
            }; HorizontalDivider(color = Line)
            MenuRow(Icons.Outlined.CloudUpload, "Sao lưu dữ liệu") { go(Screen.Backup) }; HorizontalDivider(color = Line)
            MenuRow(Icons.Outlined.Restore, "Khôi phục dữ liệu") { restore = true }; HorizontalDivider(color = Line)
            MenuRow(Icons.Outlined.Info, "Về ứng dụng") {
                info = "Nông Sản Xanh $versionName\n\nỨng dụng quản lý nông trại, thửa đất, cây trồng, mùa vụ, tồn kho và tài chính lưu trữ cục bộ bằng SQLite Room."
            }
        }
        Text(
            "Nông Sản Xanh · Phiên bản $versionName",
            color = Muted,
            fontSize = 11.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 30.dp)
        )
    }

    InfoDialog("Thông tin", info) { info = "" }
    if (restore) {
        AlertDialog(
            onDismissRequest = { restore = false },
            title = { Text("Khôi phục bản sao lưu?") },
            text = { Text("Cập nhật bản ghi trùng mã từ bản sao lưu của nông trại này. Giữ nguyên tài khoản và các bản ghi khác.") },
            confirmButton = {
                TextButton(onClick = {
                    if (operationsViewModel != null) {
                        scope.launch {
                            val json = withContext(Dispatchers.IO) {
                                val file = File(context.filesDir, operationsViewModel.backupFileName)
                                runCatching { AtomicFile(file).readFully().toString(Charsets.UTF_8) }.getOrNull()
                            }
                            if (json == null) message("Chưa có bản sao lưu cho nông trại này.")
                            else operationsViewModel.restoreBackupJson(json) {
                                message("Đã khôi phục dữ liệu của nông trại")
                            }
                        }
                    } else if (state.restore()) {
                        message("Đã khôi phục dữ liệu cục bộ")
                    }
                    restore = false
                }) { Text("Khôi phục") }
            },
            dismissButton = { TextButton(onClick = { restore = false }) { Text("Hủy") } }
        )
    }
}

@Composable
fun BackupScreen(
    state: FarmState,
    back: () -> Unit,
    message: (String) -> Unit,
    operationsViewModel: FarmOperationsViewModel? = null,
    cloudSyncState: CloudSyncState? = null,
    onCloudSyncUp: (() -> Unit)? = null,
    onCloudSyncDown: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localFile = operationsViewModel?.let { File(context.filesDir, it.backupFileName) }
    var lastSaved by remember(localFile) { mutableStateOf("") }
    LaunchedEffect(localFile) {
        lastSaved = withContext(Dispatchers.IO) { localFile?.backupLabel().orEmpty() }
    }
    var pendingImport by remember { mutableStateOf<android.net.Uri?>(null) }
    var confirmCloudRestore by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && operationsViewModel != null) {
            operationsViewModel.exportBackupJson { json ->
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        runCatching {
                            checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))
                                .bufferedWriter(Charsets.UTF_8).use { it.write(json) }
                        }.isSuccess
                    }
                    message(if (ok) "Đã xuất dữ liệu nông trại" else "Không thể ghi tệp sao lưu")
                }
            }
        }
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        pendingImport = it
    }
    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Nhập dữ liệu vào nông trại này?") },
            text = { Text("Chỉ chọn tệp JSON tin cậy. Dữ liệu trùng mã sẽ được cập nhật. Thông tin đăng nhập không thay đổi.") },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Hủy") } },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch {
                        val content = withContext(Dispatchers.IO) {
                            runCatching {
                                checkNotNull(context.contentResolver.openInputStream(uri))
                                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                            }.getOrNull()
                        }
                        if (content == null || operationsViewModel == null) message("Không thể đọc tệp")
                        else operationsViewModel.restoreBackupJson(content) {
                            message("Đã khôi phục dữ liệu từ tệp sao lưu")
                        }
                    }
                }) { Text("Nhập dữ liệu") }
            }
        )
    }

    Page("Sao lưu dữ liệu", back) {
        if (cloudSyncState != null) {
            FarmCard(Modifier.padding(bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(Icons.Outlined.CloudDone, if (cloudSyncState.signedIn) Forest else Muted, 46)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Đồng bộ đám mây Firebase", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        val statusText = when {
                            !cloudSyncState.available -> "Chưa gắn google-services.json (đang lưu cục bộ)"
                            cloudSyncState.syncing -> "Đang đồng bộ dữ liệu..."
                            cloudSyncState.signedIn -> "Đã kết nối: ${cloudSyncState.cloudEmail}"
                            else -> "Đăng nhập bằng email để tự động sao lưu lên mây"
                        }
                        Text(statusText, fontSize = 12.sp, color = Muted)
                        cloudSyncState.lastSyncedAt?.let { ts ->
                            val formatted = java.time.Instant.ofEpochMilli(ts)
                                .atZone(java.time.ZoneId.systemDefault())
                                .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm"))
                            Text("Đồng bộ gần nhất: $formatted", fontSize = 11.sp, color = Forest)
                        }
                        cloudSyncState.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                            Text(err, fontSize = 11.sp, color = Coral)
                        }
                    }
                }
                if (cloudSyncState.available && cloudSyncState.signedIn) {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onCloudSyncUp?.invoke() },
                            enabled = !cloudSyncState.syncing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FarmColors.action, contentColor = Color.White)
                        ) { Text(if (cloudSyncState.syncing) "Đang gửi..." else "Đẩy lên mây", fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = { confirmCloudRestore = true },
                            enabled = !cloudSyncState.syncing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("Tải từ mây", fontSize = 12.sp) }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            IconTile(Icons.Outlined.CloudUpload, Forest, 90)
            Text("Bảo vệ dữ liệu nông trại của bạn", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 22.dp, bottom = 8.dp))
            Text("Chỉ sao lưu dữ liệu nông trại hiện tại. Tệp JSON không chứa thông tin đăng nhập và chưa được mã hóa. Hãy giữ tệp ở nơi riêng tư.", color = Muted, fontSize = 13.sp)
        }
        PrimaryButton("Sao lưu ngay") {
            if (operationsViewModel != null && localFile != null) {
                operationsViewModel.exportBackupJson { json ->
                    scope.launch {
                        val label = withContext(Dispatchers.IO) {
                            runCatching { localFile.saveSnapshot(json); localFile.backupLabel() }.getOrNull()
                        }
                        if (label == null) message("Không thể lưu bản sao lưu cục bộ")
                        else {
                            lastSaved = label
                            state.backupDate = today()
                            state.savePreferences()
                            message("Đã tạo bản sao lưu trên thiết bị")
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Xuất bản sao lưu ra tệp (.json)", pale = true) {
            export.launch("nong-san-xanh-${today().replace('/', '-')}.json")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = { importJson.launch(arrayOf("application/json", "*/*")) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            shape = RoundedCornerShape(13.dp)
        ) {
            Text("Khôi phục từ tệp (.json)", fontWeight = FontWeight.Medium)
        }
        Section("Sao lưu gần đây")
        if (lastSaved.isBlank()) {
            FarmCard { Text("Chưa có bản sao lưu. Hãy tạo bản đầu tiên.", color = Muted) }
        } else {
            FarmCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Outlined.TaskAlt)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(lastSaved, fontWeight = FontWeight.Medium)
                        Text("Bản gần nhất trên thiết bị", color = Muted, fontSize = 12.sp)
                    }
                    Badge("Đã lưu")
                }
            }
        }
        Text(
            "Để chuyển thiết bị, hãy xuất JSON rồi đăng nhập và nhập tệp trên máy mới. Chỉ hỗ trợ bản sao lưu một nông trại có mã kiểm tra. Hãy tạo lại bản lưu trên máy sau khi cập nhật.",
            color = Muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 20.dp)
        )
    }

    if (confirmCloudRestore) {
        AlertDialog(
            onDismissRequest = { confirmCloudRestore = false },
            title = { Text("Khôi phục từ Firebase?") },
            text = { Text("Dữ liệu trên máy sẽ được hợp nhất / khôi phục theo bản sao lưu mới nhất trên đám mây Firebase.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmCloudRestore = false
                    onCloudSyncDown?.invoke()
                }) { Text("Tải về") }
            },
            dismissButton = {
                TextButton(onClick = { confirmCloudRestore = false }) { Text("Hủy") }
            }
        )
    }
}

@Composable
fun ProfileScreen(
    state: FarmState,
    back: () -> Unit,
    operationsViewModel: FarmOperationsViewModel? = null,
    user: UserEntity? = null,
    farmName: String = "",
    farmAddress: String = "",
    cloudSyncState: CloudSyncState? = null,
    onUpdateProfile: (displayName: String, email: String, phone: String, onDone: () -> Unit, onError: (String) -> Unit) -> Unit = { name, email, _, done, _ ->
        operationsViewModel?.updateProfile(name, email)
        done()
    },
    onUpdateFarm: (name: String, address: String, onDone: () -> Unit, onError: (String) -> Unit) -> Unit = { _, _, done, _ -> done() },
    onChangePassword: (currentPassword: String, newPassword: String, onDone: () -> Unit, onError: (String) -> Unit) -> Unit = { _, _, done, _ -> done() },
    onNavigate: ((Screen) -> Unit)? = null,
    logout: () -> Unit
) {
    val shownName = user?.displayName?.ifBlank { state.name } ?: state.name.ifBlank { "Nhà nông" }
    val shownEmail = user?.email?.ifBlank { "Chưa cập nhật email" } ?: "Chưa cập nhật email"
    val shownPhone = user?.phone?.ifBlank { "Chưa cập nhật số điện thoại" } ?: "Chưa cập nhật số điện thoại"
    val shownFarmName = farmName.ifBlank { "Chưa đặt tên nông trại" }
    val shownFarmAddress = farmAddress.ifBlank { "Chưa cập nhật địa chỉ nông trại" }

    var editProfile by rememberSaveable { mutableStateOf(false) }
    var editFarm by rememberSaveable { mutableStateOf(false) }
    var showChangePassword by rememberSaveable { mutableStateOf(false) }
    var editName by rememberSaveable(shownName) { mutableStateOf(shownName) }
    var editEmail by rememberSaveable(user?.email) { mutableStateOf(user?.email.orEmpty()) }
    var editPhone by rememberSaveable(user?.phone) { mutableStateOf(user?.phone.orEmpty()) }
    var editFarmName by rememberSaveable(farmName) { mutableStateOf(farmName) }
    var editFarmAddress by rememberSaveable(farmAddress) { mutableStateOf(farmAddress) }
    var confirmLogout by rememberSaveable { mutableStateOf(false) }

    Page("Hồ sơ cá nhân", back) {
        Box(Modifier.fillMaxWidth().padding(bottom = 24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(100.dp).clip(CircleShape).background(Pale), contentAlignment = Alignment.Center) {
                    LeafMark(Modifier.size(64.dp))
                }
                if (farmName.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(farmName, fontWeight = FontWeight.SemiBold, color = Forest, fontSize = 14.sp)
                }
            }
        }
        FarmCard {
            MenuRow(Icons.Outlined.PersonOutline, shownName, "Chỉnh sửa") {
                editName = shownName
                editEmail = user?.email.orEmpty()
                editPhone = user?.phone.orEmpty()
                editProfile = true
            }; HorizontalDivider(color = Line)
            MenuRow(Icons.Outlined.MailOutline, shownEmail) {
                editName = shownName
                editEmail = user?.email.orEmpty()
                editPhone = user?.phone.orEmpty()
                editProfile = true
            }; HorizontalDivider(color = Line)
            MenuRow(Icons.Outlined.Phone, shownPhone) {
                editName = shownName
                editEmail = user?.email.orEmpty()
                editPhone = user?.phone.orEmpty()
                editProfile = true
            }; HorizontalDivider(color = Line)
            MenuRow(Icons.Outlined.Lock, "Đổi mật khẩu") {
                showChangePassword = true
            }
        }
        Section("Thông tin nông trại")
        FarmCard {
            MenuRow(Icons.Outlined.Eco, shownFarmName, "Chạm để chỉnh sửa") {
                editFarmName = farmName
                editFarmAddress = farmAddress
                editFarm = true
            }; HorizontalDivider(color = Line)
            MenuRow(Icons.Outlined.LocationOn, shownFarmAddress) {
                editFarmName = farmName
                editFarmAddress = farmAddress
                editFarm = true
            }
        }
        if (onNavigate != null) {
            Section("Tiện ích & Cài đặt")
            FarmCard {
                MenuRow(Icons.Outlined.EditNote, "Nhật ký nông trại") { onNavigate(Screen.Logs) }; HorizontalDivider(color = Line)
                MenuRow(Icons.Outlined.Eco, "Quản lý loại cây trồng") { onNavigate(Screen.Crops) }; HorizontalDivider(color = Line)
                MenuRow(Icons.Outlined.Inventory2, "Kho nông sản") { onNavigate(Screen.Inventory) }; HorizontalDivider(color = Line)
                MenuRow(Icons.Outlined.NotificationsNone, "Nhắc việc") { onNavigate(Screen.Reminders) }; HorizontalDivider(color = Line)
                MenuRow(Icons.Outlined.Settings, "Cài đặt & Sao lưu") { onNavigate(Screen.Settings) }; HorizontalDivider(color = Line)
                MenuRow(Icons.Outlined.FileDownload, "Xuất CSV / PDF & Khác") { onNavigate(Screen.More) }
            }
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { confirmLogout = true },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF9E3E0), contentColor = Coral)
        ) { Text("Đăng xuất") }
    }

    if (editProfile) {
        var err by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editProfile = false },
            title = { Text("Cập nhật hồ sơ") },
            text = {
                Column {
                    Field("Họ và tên *", editName, { editName = it; err = "" }, "Nhập họ và tên")
                    Field("Email *", editEmail, { editEmail = it; err = "" }, "nhap@email.com", keyboardType = KeyboardType.Email)
                    Field("Số điện thoại", editPhone, { editPhone = it; err = "" }, "0912345678", keyboardType = KeyboardType.Phone)
                    if (err.isNotBlank()) Text(err, color = Coral, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleanName = editName.trim()
                    val cleanEmail = editEmail.trim()
                    when {
                        cleanName.isBlank() -> err = "Họ và tên không được để trống."
                        cleanEmail.isBlank() || !cleanEmail.contains("@") -> err = "Email không hợp lệ."
                        else -> onUpdateProfile(cleanName, cleanEmail, editPhone.trim(), {
                            state.name = cleanName
                            state.savePreferences()
                            editProfile = false
                        }, { err = it })
                    }
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { editProfile = false }) { Text("Hủy") } }
        )
    }

    if (editFarm) {
        var err by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editFarm = false },
            title = { Text("Thông tin nông trại") },
            text = {
                Column {
                    Field("Tên nông trại *", editFarmName, { editFarmName = it; err = "" }, "Ví dụ: Nông trại Xanh")
                    Field("Địa chỉ nông trại", editFarmAddress, { editFarmAddress = it; err = "" }, "Ví dụ: Đà Lạt, Lâm Đồng", lines = 2)
                    if (err.isNotBlank()) Text(err, color = Coral, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleanName = editFarmName.trim()
                    if (cleanName.isBlank()) {
                        err = "Tên nông trại không được để trống."
                    } else {
                        onUpdateFarm(cleanName, editFarmAddress.trim(), { editFarm = false }, { err = it })
                    }
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { editFarm = false }) { Text("Hủy") } }
        )
    }

    if (showChangePassword) {
        var currentPass by rememberSaveable { mutableStateOf("") }
        var newPass by rememberSaveable { mutableStateOf("") }
        var confirmPass by rememberSaveable { mutableStateOf("") }
        var err by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePassword = false },
            title = { Text("Đổi mật khẩu") },
            text = {
                Column {
                    Field(
                        "Mật khẩu hiện tại",
                        currentPass,
                        { currentPass = it; err = "" },
                        "Nhập mật khẩu cũ",
                        keyboardType = KeyboardType.Password,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    Field(
                        "Mật khẩu mới (tối thiểu 6 ký tự)",
                        newPass,
                        { newPass = it; err = "" },
                        "Nhập mật khẩu mới",
                        keyboardType = KeyboardType.Password,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    Field(
                        "Xác nhận mật khẩu mới",
                        confirmPass,
                        { confirmPass = it; err = "" },
                        "Nhập lại mật khẩu mới",
                        keyboardType = KeyboardType.Password,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    if (err.isNotBlank()) Text(err, color = Coral, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        newPass.length < 6 -> err = "Mật khẩu mới phải từ 6 ký tự."
                        newPass != confirmPass -> err = "Mật khẩu xác nhận không khớp."
                        else -> onChangePassword(currentPass, newPass, { showChangePassword = false }, { err = it })
                    }
                }) { Text("Cập nhật") }
            },
            dismissButton = { TextButton(onClick = { showChangePassword = false }) { Text("Hủy") } }
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Đăng xuất?") },
            text = { Text("Dữ liệu nông trại của bạn vẫn được lưu an toàn trên thiết bị để đăng nhập lại sau.") },
            confirmButton = { TextButton(onClick = { confirmLogout = false; logout() }) { Text("Đăng xuất") } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Ở lại") } }
        )
    }
}

@Composable
fun MoreScreen(
    state: FarmState,
    back: () -> Unit,
    go: (Screen) -> Unit,
    message: (String) -> Unit,
    operationsViewModel: FarmOperationsViewModel? = null,
    farmName: String = "",
    farmAddress: String = "",
    ownerName: String = state.name,
    plotCount: Int = state.lands.size
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val opsState = operationsViewModel?.uiState?.collectAsState()?.value
    val logsToExport = remember(opsState, state.logs.toList()) {
        if (opsState != null) buildRoomLogs(opsState) else state.logs.toList()
    }

    var info by rememberSaveable { mutableStateOf("") }
    var exportDialog by rememberSaveable { mutableStateOf(false) }
    var exportingPdf by remember { mutableStateOf(false) }

    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            message(
                if (runCatching {
                        fun cell(value: String): String {
                            val safe = if (value.startsWith('=') || value.startsWith('+') || value.startsWith('-') || value.startsWith('@')) "'$value" else value
                            return "\"${safe.replace("\"", "\"\"")}\""
                        }
                        val content = "\uFEFFNgày,Hoạt động,Chi tiết,Giá trị,Đơn vị\r\n" +
                            logsToExport.joinToString("\r\n") {
                                val unit = when (it.kind) {
                                    0 -> "kg"
                                    1, 2 -> "VND"
                                    else -> ""
                                }
                                listOf(it.date, it.title, it.detail, it.amount.toString(), unit)
                                    .joinToString(",", transform = ::cell)
                            }
                        checkNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                    }.isSuccess
                ) "Đã xuất nhật ký CSV" else "Không thể xuất tệp"
            )
        }
    }

    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null && !exportingPdf) {
            exportingPdf = true
            val inventoryItems = if (opsState != null) {
                opsState.inventory.map { FarmPdfInventoryItem(it.cropName, it.totalKg) }
            } else {
                state.products.map { FarmPdfInventoryItem(it.name, it.quantity) }
            }
            val reportData = FarmPdfReportData(
                farmName = farmName,
                farmAddress = farmAddress,
                ownerName = ownerName,
                exportedDate = today(),
                plotCount = plotCount,
                totalHarvestGrams = opsState?.report?.totalHarvestGrams
                    ?: (logsToExport.filter { it.kind == 0 }.sumOf { it.amount.toLong() } * 1000L),
                totalRevenueVnd = opsState?.report?.totalRevenueVnd
                    ?: logsToExport.filter { it.kind == 1 }.sumOf { it.amount.toLong() },
                totalExpenseVnd = opsState?.report?.totalExpenseVnd
                    ?: logsToExport.filter { it.kind == 2 }.sumOf { it.amount.toLong() },
                inventory = inventoryItems,
                logs = logsToExport
            )
            scope.launch {
                try {
                    val ok = withContext(Dispatchers.IO) {
                        runCatching {
                            checkNotNull(context.contentResolver.openOutputStream(uri)).use { out ->
                                FarmPdfExporter.writeReportPdf(reportData, out)
                            }
                        }.isSuccess
                    }
                    message(if (ok) "Đã xuất báo cáo PDF" else "Không thể xuất tệp PDF")
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } finally {
                    exportingPdf = false
                }
            }
        }
    }

    Page("Thêm", back) {
        FarmCard {
            MenuRow(Icons.Outlined.Eco, "Quản lý loại cây trồng") { go(Screen.Crops) }
            MenuRow(Icons.Outlined.FileDownload, "Xuất dữ liệu (CSV/PDF)") { exportDialog = true }
            MenuRow(Icons.Outlined.Share, "Chia sẻ ứng dụng") {
                context.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Nông Sản Xanh — Quản lý thửa đất, cây trồng, mùa vụ, nhật ký và kho nông sản.")
                        },
                        "Chia sẻ Nông Sản Xanh"
                    )
                )
            }
            MenuRow(Icons.AutoMirrored.Outlined.HelpOutline, "Hướng dẫn sử dụng") {
                info = "1. Vào Thửa đất → Thêm để tạo thửa đất.\n2. Vào Cây trồng → Thêm để quản lý danh mục cây trồng.\n3. Chọn thửa đất → Thêm vụ trồng.\n4. Dùng Ghi nhanh để ghi thu hoạch, bán hàng (nhập tổng tiền), chi phí hoặc chăm sóc.\n5. Theo dõi tồn kho, nhắc việc và báo cáo doanh thu/sản lượng thực tế."
            }
            MenuRow(Icons.Outlined.VerifiedUser, "Quyền riêng tư & Dữ liệu") {
                info = "Toàn bộ dữ liệu tài khoản, nông trại, thu chi và tồn kho được lưu cục bộ trên thiết bị bằng SQLite Room. Bạn có thể sao lưu/khôi phục qua tệp JSON bất cứ lúc nào."
            }
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Cài đặt", pale = true) { go(Screen.Settings) }
    }

    InfoDialog("Thông tin", info) { info = "" }
    if (exportDialog) {
        AlertDialog(
            onDismissRequest = { exportDialog = false },
            title = { Text("Xuất báo cáo & nhật ký") },
            text = { Text("Chọn định dạng CSV (bảng dữ liệu) hoặc PDF (mẫu báo cáo A4 gồm tổng quan KPI, tồn kho và bảng nhật ký).") },
            confirmButton = {
                TextButton(
                    enabled = !exportingPdf,
                    onClick = {
                        exportDialog = false
                        pdf.launch("bao-cao-nong-san-xanh-${java.time.LocalDate.now()}.pdf")
                    }
                ) { Text("PDF (Báo cáo A4)") }
            },
            dismissButton = {
                TextButton(onClick = { exportDialog = false; csv.launch("nhat-ky-nong-trai.csv") }) { Text("CSV") }
            }
        )
    }
}

@Composable
private fun InfoDialog(title: String, body: String, dismiss: () -> Unit) {
    if (body.isNotBlank()) {
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = { TextButton(onClick = dismiss) { Text("Đã hiểu") } }
        )
    }
}
