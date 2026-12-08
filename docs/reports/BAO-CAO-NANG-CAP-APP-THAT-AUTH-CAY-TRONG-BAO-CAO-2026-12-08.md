# Báo cáo nâng cấp ứng dụng sang dữ liệu thật: Auth Database, Cây trồng, Sản lượng & Doanh thu

**Ngày lập:** 08/12/2026  
**Nhánh làm việc:** `fix/s1-03-s1-04-cleanup`  
**Phạm vi:** Nâng cấp Room Database (v2 → v3), xây dựng hệ thống Đăng nhập/Đăng ký/Hồ sơ thật, tách riêng Quản lý Loại cây trồng, loại bỏ giao diện/dữ liệu mẫu trên các màn hình, và nối toàn bộ Sản lượng, Doanh thu, Nhật ký, Kho, Nhắc việc, Báo cáo, Xuất file & Backup sang SQLite Room.

---

## 1. Tóm tắt các hạng mục đã hoàn thiện

1. **Xây dựng Database & Hệ thống Đăng nhập/Đăng ký/Hồ sơ thật (Room v3):**
   - Bổ sung `phone`, `passwordHash` (băm SHA-256 kèm salt ngẫu nhiên qua `PasswordHasher`) vào `UserEntity` (`app_users`).
   - Xây dựng `AuthRepository` + `SharedPrefsAuthSessionStore` + `AuthViewModel` hỗ trợ: Đăng ký tài khoản (tự tạo `FarmEntity` riêng cho từng tài khoản), Đăng nhập bằng Email hoặc SĐT, Quên/Đặt lại mật khẩu, Cập nhật hồ sơ (Tên, Email, SĐT), Đổi mật khẩu, Giữ phiên đăng nhập và Đăng xuất.
   - Viết `FarmDatabase.MIGRATION_2_3` (nâng từ `version = 2` lên `version = 3`), xuất schema mới tại `app/schemas/com.example.agriculture_management.data.local.database.FarmDatabase/3.json`.

2. **Tách riêng Quản lý Loại cây trồng (`Crop`) khỏi Thửa đất (`LandPlot`):**
   - Nâng cấp `CropEntity` & `CropOption` bổ sung `variety` (giống cây), `growthDays` (số ngày dự kiến thu hoạch), `note` (ghi chú canh tác).
   - Bổ sung `createCrop`, `updateCrop`, `archiveCrop` vào `CropDao`, `PlantingRepository` và `LandPlotViewModel`.
   - Tạo màn hình `CropsScreen` & hộp thoại `CropFormDialog` (`ui/CropScreens.kt`), thêm `Screen.Crops`.
   - Sửa thẻ **"Loại cây trồng"** trên `HomeScreen` trỏ đúng sang `Screen.Crops` (thay vì `Screen.Lands`), tách menu trên `QuickActionScreen` & `MoreScreen`, thêm nút `＋ Thêm loại cây trồng mới` và tự gợi ý ngày thu hoạch theo `growthDays` trong `AddPlantingScreen`, đồng thời chuyển dropdown nông sản ở `RecordScreen` sang đọc `crops` thật từ Room.

3. **Loại bỏ giao diện mẫu & dữ liệu giả (`FarmState.seed()`):**
   - `FarmState` mặc định khởi tạo rỗng cho app thật (`seedPreview = false`); giữ `seedPreview = true` riêng cho `ScreenGallery` `@Preview` và `ComposeFlowTest`.
   - `GreenFarmApp` truyền `ensureDefaultFarmOnInit = false` và cô lập dữ liệu theo `activeFarmId` của từng tài khoản (`key(route, activeFarmId)`), không còn tự tạo 3 thửa đất giả cho người dùng mới.
   - Gỡ toàn bộ nhãn/popup *"giao diện mẫu"*, *"trải nghiệm giao diện"*, *"chưa kết nối tài khoản"* trên `WelcomeScreens.kt`, `SettingsScreens.kt`, `ActivityScreens.kt`.

4. **Chuyển Sản lượng, Doanh thu, Nhật ký, Kho, Nhắc việc, Báo cáo & Backup sang 100% dữ liệu thật:**
   - **HomeScreen:** Hiển thị tên người dùng/nông trại thật, số lượng loại cây thật, tổng sản lượng thật (`kg`), tổng doanh thu thật (`đ`) và hoạt động gần đây từ Room.
   - **RecordScreen:** Thêm ô nhập **Tổng tiền bán (VNĐ)**, **Khách hàng**, **Hạng mục chi phí**, **Loại chăm sóc**, kiểm tra tồn kho thật từ Room, không còn truyền `totalAmountVnd = 0L`.
   - **ReportScreen:** Loại bỏ hoàn toàn mảng số liệu giả (`130 kg`, `900.000 đ`, `250.000 đ`). Lọc kỳ động (`Tất cả` hoặc từng tháng có phát sinh), hiển thị Lợi nhuận ròng, biểu đồ cột theo tháng/tuần thật và biểu đồ tròn theo loại cây / khách hàng / hạng mục chi phí từ Room.
   - **LogCard & LogsScreen:** Sửa lỗi hiển thị sai đơn vị tiền bán hàng (`đ` thay vì `kg`), hợp nhất nhật ký chăm sóc + thu hoạch + bán hàng + chi phí trực tiếp từ Room, lọc theo loại & tháng động.
   - **LandDetailScreen:** Tab Nhật ký & Chi phí lọc chính xác theo `plotId` và `plantingId` từ Room.
   - **InventoryScreen & RemindersScreen:** Đọc/ghi trực tiếp vào `stock_lots`/`stock_movements` (qua `adjustStockToKg`) và `reminders` (parse đúng ngày chọn `dd/MM/yyyy`, xin quyền `POST_NOTIFICATIONS` trên Android 13+).
   - **BackupScreen & MoreScreen:** Nâng cấp `exportFullBackupJson` / `restoreFromBackupJson` bao phủ 13 bảng (kèm chọn tệp `.json` để khôi phục), xuất CSV/PDF trực tiếp từ dữ liệu Room.

---

## 2. Danh sách tệp chính đã tạo / chỉnh sửa

- **Tạo mới:**
  - `app/src/main/java/com/example/agriculture_management/core/PasswordHasher.kt`
  - `app/src/main/java/com/example/agriculture_management/data/repository/AuthRepository.kt`
  - `app/src/main/java/com/example/agriculture_management/feature/auth/AuthViewModel.kt`
  - `app/src/main/java/com/example/agriculture_management/ui/CropScreens.kt`
  - `app/schemas/com.example.agriculture_management.data.local.database.FarmDatabase/3.json`
  - `app/src/test/java/com/example/agriculture_management/data/repository/AuthAndPasswordUnitTest.kt`
  - `app/src/androidTest/java/com/example/agriculture_management/AuthAndOperationsIntegrationTest.kt`
- **Cập nhật chính:**
  - Tầng DB & Repo: `UserEntity.kt`, `CropEntity.kt`, `Planting.kt`, `UserDao.kt`, `FarmDao.kt`, `CropDao.kt`, `LandPlotDao.kt`, `PlantingDao.kt`, `FarmDatabase.kt`, `FarmDatabaseProvider.kt`, `PlantingRepository.kt`, `FarmFullDataLayer.kt`
  - Tầng ViewModel & UI: `LandPlotViewModel.kt`, `FarmOperationsViewModel.kt`, `FarmState.kt`, `WelcomeScreens.kt`, `FarmScreens.kt`, `AddPlantingScreen.kt`, `ActivityScreens.kt`, `SettingsScreens.kt`, `GreenFarmApp.kt`, `ScreenGallery.kt`
  - Test & Tài liệu: `LandPlotAndPlantingValidationTest.kt`, `ComposeFlowTest.kt`, `docs/PROJECT-STRUCTURE.md`, `docs/TIEN-DO-VA-PHAN-CONG.md`

---

## 3. Kết quả kiểm tra (`check-code` với JDK 21 JBR)

| Hạng mục | Kết quả | Chi tiết |
|---|---|---|
| Static Checks (`check_all.ps1`) | **PASS** (1 WARN có sẵn) | Đã hết cảnh báo `totalAmountVnd = 0L` ở `ActivityScreens.kt`; chỉ còn 1 WARN regex trên `PlantingRepository.kt` |
| Compile (`main` + `unitTest` + `androidTest`) | **PASS** | Biên dịch sạch cả 3 target và xuất Room schema v3 (`3.json`) |
| JVM Unit Tests (`:app:testDebugUnitTest`) | **PASS (14/14 tests)** | `AuthAndPasswordUnitTest` (2), `LandPlotAndPlantingValidationTest` (8), `FarmOperationsStatusAndLogKindTest` (3), `ExampleUnitTest` (1) — 0 fail, 0 skip |
| Android Lint (`:app:lintDebug`) | **PASS** | Không lỗi |
| Debug APK (`:app:assembleDebug`) | **PASS** | Đóng gói APK Debug thành công |
| Android Instrumented Tests (`connectedDebugAndroidTest`) | **Chưa chạy trên thiết bị** | Đã biên dịch sạch cùng `:app:compileDebugAndroidTestKotlin`; cần chạy trên emulator/điện thoại Android thật để kiểm thử giao diện và Migration v2→v3 trên máy |
