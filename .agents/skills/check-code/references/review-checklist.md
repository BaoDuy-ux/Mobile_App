# Checklist Review Code — Đồ Án Nông Sản Xanh (`Mobile_App`)

Tài liệu tham khảo cho skill `check-code`. Khi review `git diff`, đối chiếu từng mục liên quan đến các tệp vừa chỉnh sửa.

## 1. Kiến trúc & Tầng dữ liệu (Room / SQLite)
- **Kiểu dữ liệu số chính xác:**
  - Diện tích lưu `Long` theo đơn vị `1/100 m²` (`areaM2x100`).
  - Khối lượng lưu `Long` theo đơn vị `gram` (`quantityGrams`, `quantityDeltaGrams`).
  - Tiền lưu `Long` theo đồng VND nguyên (`totalVnd`, `amountVnd`, `unitPriceVndPerKg`).
  - Không dùng `Float` / `Double` cho tiền tệ hoặc tồn kho lưu trong DB.
- **Transaction & Toàn vẹn dữ liệu:**
  - Mọi thao tác ghi nhiều bảng (tạo vụ + kiểm tra diện tích, thu hoạch + tạo lô + nhập kho, bán hàng FIFO + trừ kho, hủy phiếu + hoàn kho, khôi phục backup) phải nằm trong **một** `database.withTransaction { ... }`.
  - Không lồng hai block `database.withTransaction` thừa bên trong nhau.
  - Không gọi Notification/Toast/UI side-effect ở giữa transaction database.
- **Đồng hồ & ID:**
  - Dùng `AppClock.nowEpochMs()` (không gọi `nowMillis()` — không tồn tại trên `AppClock`).
  - Liên kết nghiệp vụ bằng ID (`plotId`, `cropId`, `plantingId`, `lotId`), không lọc/khớp bằng tên hiển thị (`land.name`, `cropName`) trừ khi hiển thị UI.
- **Trạng thái khớp thiết kế ERD (`docs/design/DATABASE-API-DESIGN.md`):**
  - `Planting.status`: `PLANNED`, `ACTIVE`, `COMPLETED`, `CANCELLED`.
  - `Sale.status` & `Expense.status`: `POSTED`, `VOID` (tránh trộn lẫn `COMPLETED`/`PAID`/`VOIDED`).
  - `Reminder.status`: `PENDING`, `DONE`, `CANCELLED`.
- **Schema Migration:**
  - Nếu thêm/sửa cột hoặc bảng `@Entity`, phải tăng `version` trong `FarmDatabase` và cung cấp `Migration` (hoặc giải thích rõ trong PR), không tự ý `fallbackToDestructiveMigration()` làm mất dữ liệu người dùng.

## 2. Giao diện Jetpack Compose & ViewModel
- **Thu thập `StateFlow` đúng cách:**
  - Luôn dùng `val uiState by viewModel.uiState.collectAsState()` (hoặc `collectAsStateWithLifecycle()`), không truy cập trực tiếp property của state trên đối tượng `StateFlow`.
- **Thứ tự khai báo & Chống lỗi runtime:**
  - Hàm cục bộ (`fun message(...)`, `fun back()`, ...) phải được khai báo trước mọi `LaunchedEffect` / callback gọi tới nó.
  - Không bỏ sót `CancellationException` khi `catch (e: Exception)` trong coroutine — luôn `catch (e: CancellationException) { throw e }`.
- **Chống double-submit & Trạng thái màn hình:**
  - Các nút lưu dữ liệu cần chặn nhấn lặp khi `saving == true`.
  - State biểu mẫu dùng `rememberSaveable` để không mất dữ liệu khi xoay màn hình.
- **Khả năng tương thích Android (`minSdk = 26`, `compileSdk = 36`):**
  - Mọi lời gọi API >= 33 (như `POST_NOTIFICATIONS`) phải kiểm tra `Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU` và quyền runtime.
  - Không giải mã bitmap hoặc đọc/ghi file trên Main Thread (dùng `Dispatchers.IO`).

## 3. Kiểm thử & CI/CD
- Logic tính toán / validate mới trong `domain/` hoặc `data/repository/` phải có ít nhất 1 test case trong `app/src/test/` (JVM) hoặc `app/src/androidTest/` (Room/Compose).
- Đảm bảo cả 3 target đều biên dịch sạch: `compileDebugKotlin`, `compileDebugUnitTestKotlin`, `compileDebugAndroidTestKotlin`.
- Đảm bảo `testDebugUnitTest`, `lintDebug`, và `assembleDebug` đều PASS.
- Không commit `local.properties`, file `*.keystore` / `*.jks`, API key, hoặc ảnh/build rác chưa được `.gitignore` loại trừ.
- Cập nhật trạng thái task trong `docs/TIEN-DO-VA-PHAN-CONG.md` nếu hoàn thành hạng mục.
