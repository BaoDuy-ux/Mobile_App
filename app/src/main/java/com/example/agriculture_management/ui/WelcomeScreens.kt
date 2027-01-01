package com.example.agriculture_management.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SplashScreen(next: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.offset((-80).dp, (-90).dp).size(245.dp).clip(CircleShape).background(Pale.copy(alpha = .5f)))
        FarmArt(Modifier.fillMaxWidth().fillMaxHeight(.34f).align(Alignment.BottomCenter))
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(.72f).padding(horizontal = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            LeafMark(Modifier.size(112.dp))
            Spacer(Modifier.height(20.dp))
            Text("Nông Sản Xanh", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(15.dp))
            Text(
                "Quản lý nông nghiệp\nDễ dàng hơn mỗi ngày",
                color = Muted,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(44.dp))
            PrimaryButton("Bắt đầu", Modifier.widthIn(max = 230.dp), onClick = next)
        }
    }
}

@Composable
fun OnboardingScreen(next: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val titles = listOf(
        "Quản lý toàn bộ\ntrong tầm tay",
        "Chăm sóc cây trồng\nđúng thời điểm",
        "Hiểu mùa vụ\nqua từng con số",
        "Nông trại của bạn,\nluôn ở bên bạn"
    )
    val descriptions = listOf(
        "Theo dõi thửa đất, cây trồng, chi phí, doanh thu và năng suất một cách dễ dàng.",
        "Ghi lại hoạt động mỗi ngày và lên lịch tưới nước, bón phân, thu hoạch.",
        "Theo dõi sản lượng và kết quả mùa vụ qua báo cáo trực quan.",
        "Bắt đầu với thửa đất đầu tiên và cùng vun trồng một mùa vụ xanh."
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(26.dp)) {
        TextButton(onClick = next, modifier = Modifier.align(Alignment.End)) { Text("Bỏ qua", color = Ink) }
        Spacer(Modifier.height(28.dp))
        FarmArt(Modifier.fillMaxWidth().aspectRatio(1.15f).clip(CircleShape), farmer = true)
        Spacer(Modifier.height(36.dp))
        Text(titles[page], style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(16.dp))
        Text(descriptions[page], color = Muted, style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.fillMaxWidth().padding(vertical = 30.dp), horizontalArrangement = Arrangement.Center) {
            repeat(4) {
                Box(Modifier.padding(5.dp).size(if (it == page) 9.dp else 7.dp).clip(CircleShape).background(if (it == page) Forest else Line))
            }
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton(if (page == 3) "Bắt đầu ngay" else "Tiếp tục") { if (page < 3) page++ else next() }
    }
}

@Composable
fun LoginScreen(
    loading: Boolean = false,
    authError: String? = null,
    onLogin: (identifier: String, password: String) -> Unit = { _, _ -> },
    onRegister: (displayName: String, email: String, phone: String, password: String, farmName: String) -> Unit = { _, _, _, _, _ -> },
    onResetPassword: (email: String, phone: String, newPassword: String, onDone: () -> Unit, onError: (String) -> Unit) -> Unit = { _, _, _, d, _ -> d() },
    previewOnlyEnter: (() -> Unit)? = null
) {
    var isRegisterMode by rememberSaveable { mutableStateOf(false) }
    var displayName by rememberSaveable { mutableStateOf("") }
    var farmName by rememberSaveable { mutableStateOf("") }
    var identifier by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var visible by rememberSaveable { mutableStateOf(false) }
    var localError by remember { mutableStateOf("") }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }

    val displayedError = localError.ifBlank { authError.orEmpty() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(42.dp))
        LeafMark(Modifier.size(56.dp))
        Spacer(Modifier.height(20.dp))
        Text(
            if (isRegisterMode) "Tạo tài khoản mới" else "Đăng nhập",
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            if (isRegisterMode) "Đăng ký để lưu trữ và quản lý nông trại của riêng bạn trên thiết bị"
            else "Đăng nhập để tiếp tục quản lý thửa đất, cây trồng và doanh thu",
            color = Muted,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 20.dp)
        )

        Tabs(listOf("Đăng nhập", "Đăng ký"), if (isRegisterMode) 1 else 0) { tab ->
            isRegisterMode = (tab == 1)
            localError = ""
        }
        Spacer(Modifier.height(18.dp))

        if (isRegisterMode) {
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it; localError = "" },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Họ và tên *", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Outlined.PersonOutline, null) },
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = farmName,
                onValueChange = { farmName = it; localError = "" },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Tên nông trại (tùy chọn)", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Outlined.Eco, null) },
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = identifier,
            onValueChange = { identifier = it; localError = "" },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = {
                Text(if (isRegisterMode) "Email *" else "Email hoặc số điện thoại", fontSize = 14.sp)
            },
            leadingIcon = { Icon(Icons.Outlined.MailOutline, null) },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = KeyboardType.Email
            ),
            shape = RoundedCornerShape(12.dp)
        )
        Spacer(Modifier.height(12.dp))

        if (isRegisterMode) {
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it; localError = "" },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Số điện thoại (tùy chọn)", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Outlined.Phone, null) },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = KeyboardType.Phone
                ),
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = password,
            onValueChange = { password = it; localError = "" },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(if (isRegisterMode) "Mật khẩu (tối thiểu 6 ký tự) *" else "Mật khẩu", fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Outlined.Lock, null) },
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        if (visible) "Ẩn mật khẩu" else "Hiện mật khẩu"
                    )
                }
            },
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            shape = RoundedCornerShape(12.dp)
        )

        if (isRegisterMode) {
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it; localError = "" },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Nhập lại mật khẩu *", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                shape = RoundedCornerShape(12.dp)
            )
        } else {
            TextButton(
                onClick = { showResetDialog = true },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Quên mật khẩu?", fontSize = 12.sp)
            }
        }

        if (displayedError.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(displayedError, color = Coral, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
        }

        Spacer(Modifier.height(16.dp))
        Button(
            enabled = !loading,
            onClick = {
                if (isRegisterMode) {
                    when {
                        displayName.isBlank() -> localError = "Vui lòng nhập họ và tên."
                        identifier.isBlank() || !identifier.contains("@") -> localError = "Vui lòng nhập email hợp lệ."
                        password.length < 6 -> localError = "Mật khẩu phải có ít nhất 6 ký tự."
                        password != confirmPassword -> localError = "Mật khẩu xác nhận không khớp."
                        else -> {
                            onRegister(displayName.trim(), identifier.trim(), phone.trim(), password, farmName.trim())
                            previewOnlyEnter?.invoke()
                        }
                    }
                } else {
                    if (identifier.isBlank() || password.isBlank()) {
                        localError = "Vui lòng nhập email/số điện thoại và mật khẩu."
                    } else {
                        onLogin(identifier.trim(), password)
                        previewOnlyEnter?.invoke()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            shape = RoundedCornerShape(13.dp),
            colors = ButtonDefaults.buttonColors(containerColor = FarmColors.action, contentColor = androidx.compose.ui.graphics.Color.White)
        ) {
            Text(
                when {
                    loading -> "Đang xử lý..."
                    isRegisterMode -> "Tạo tài khoản"
                    else -> "Đăng nhập"
                },
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(Modifier.height(16.dp))
        TextButton(
            enabled = !loading,
            onClick = {
                isRegisterMode = !isRegisterMode
                localError = ""
            }
        ) {
            Text(
                if (isRegisterMode) "Đã có tài khoản? Đăng nhập ngay" else "Chưa có tài khoản? Đăng ký ngay",
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showResetDialog) {
        ResetPasswordDialog(
            loading = loading,
            onDismiss = { showResetDialog = false },
            onSubmit = { resetEmail, resetPhone, newPass, onFail ->
                onResetPassword(resetEmail, resetPhone, newPass, { showResetDialog = false }, onFail)
            }
        )
    }
}

@Composable
private fun ResetPasswordDialog(
    loading: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (email: String, phone: String, newPassword: String, onError: (String) -> Unit) -> Unit
) {
    var email by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var err by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        title = { Text("Đặt lại mật khẩu") },
        text = {
            Column {
                Field("Email đã đăng ký *", email, { email = it; err = "" }, "nhap@email.com")
                Field("Số điện thoại xác nhận (nếu có)", phone, { phone = it; err = "" }, "0912345678", keyboardType = KeyboardType.Phone)
                Field("Mật khẩu mới (tối thiểu 6 ký tự) *", newPassword, { newPassword = it; err = "" }, "Nhập mật khẩu mới")
                if (err.isNotBlank()) Text(err, color = Coral, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !loading,
                onClick = {
                    when {
                        email.isBlank() || !email.contains("@") -> err = "Nhập email hợp lệ."
                        newPassword.length < 6 -> err = "Mật khẩu mới phải từ 6 ký tự."
                        else -> onSubmit(email.trim(), phone.trim(), newPassword) { err = it }
                    }
                }
            ) { Text("Xác nhận") }
        },
        dismissButton = {
            TextButton(enabled = !loading, onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Preview(showBackground = true, device = "spec:width=393dp,height=852dp,dpi=440")
@Composable
private fun SplashPreview() { FarmTheme { SplashScreen {} } }
