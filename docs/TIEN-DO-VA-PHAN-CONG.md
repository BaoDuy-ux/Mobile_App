# Tiến Độ & Bảng Phân Công Đồ Án — Nông Sản Xanh (`Mobile_App`)

> **Repository:** `https://github.com/BaoDuy-ux/Mobile_App`  
> **Nền tảng:** Android (Kotlin 2.0.21 · Jetpack Compose · Room 2.7.0 · KSP · WorkManager 2.10.0)  
> **Cấu hình SDK:** `minSdk = 26` · `compileSdk = 36` · `targetSdk = 36` · `Java 21 (CI) / Java 11 bytecode` · `Gradle 8.13` · `AGP 8.12.3`  
> **Phiên bản ứng dụng:** `v1.5.0` (`versionCode = 6`) · **Room Schema:** `v8` (`15 bảng`)\
> **Nhóm thực hiện (3 thành viên):** **Duy** (`BaoDuy-ux`) · **Thiện** (`Đặng Trần Thiện`) · **Minh**  
> **Cập nhật lần cuối:** 2026-12-28 (phát hành `v1.5.0`: gộp PR #19–#22 — cảnh báo hạn dùng, lịch sử vật tư, tồn đủ hạn theo ngày bán, cô lập sao lưu theo nông trại; cập nhật `ComposeFlowTest` theo thông báo bán hàng mới)

---

## 1. Tổng quan hiện trạng đồ án

### 1.1. Tóm tắt đã hoàn thiện
- **Giao diện (UI):** Màn hình Jetpack Compose dùng thanh điều hướng 5 vị trí (`FarmBottomNavBar`) và chung nội dung ở chế độ sáng/tối. `ScreenGallery.kt` xem trước các màn hình hiện tại. Thư mục `ui-review/` lưu bộ 20 ảnh tham chiếu.
- **Theo dõi thửa đất và điều phối:** Ảnh thửa đất có góc nhìn 3D, ranh giới 9 khu và lớp màu theo số đo của từng khu. Bảng điều phối dùng dữ liệu nhắc việc và nhật ký tưới để hiển thị tiến độ và thời lượng tưới.
- **Thiết kế & Tài liệu:** Hoàn thiện `docs/PROJECT-STRUCTURE.md`, sơ đồ ERD 15 bảng (`docs/design/erd.mmd`), Class Diagram (`docs/design/class-diagram.mmd`), `docs/design/DATABASE-API-DESIGN.md`, `docs/design/SQLITE-ROOM-SCHEMA.md`, `README-UI.md`, tài liệu học tập PDF và bộ báo cáo hoàn thiện từng đợt trong `docs/reports/`.
- **Tầng dữ liệu Room (`v8`, 15 bảng):** Schema và lịch sử migration từ v2 đến v8 nằm trong `app/schemas/` và `FarmDatabase.kt`. Migration `5 → 6 → 7 → 8` bổ sung khảo sát thửa đất, độ ẩm theo khu, thời lượng tưới và sổ kho vật tư (`supply_moves`). Sao lưu v8 chứa 15 bảng và đọc được bản sao lưu cũ (v7 trở về trước); migration `2→8` và `7→8` được khóa bằng `FarmDatabaseMigrationTest` (Room `MigrationTestHelper`).
- **Nghiệp vụ lưu trên Room:** Xác thực người dùng cục bộ (`AuthRepository`, cô lập dữ liệu theo nông trại), thửa đất (tìm kiếm/ẩn/khôi phục), cây trồng (ảnh khi tạo mới, ẩn/khôi phục), vòng đời vụ trồng, chăm sóc/thu hoạch kèm ảnh & hạn dùng, kho theo lô FIFO/FEFO (bỏ qua lô hết hạn khi bán), truy xuất QR nguồn gốc lô, kho vật tư nhập/xuất, cảnh báo hạn dùng qua UI & WorkManager, bán hàng và chi phí, nhắc việc qua WorkManager, báo cáo, xuất CSV/PDF và sao lưu/khôi phục JSON.
- **Kiểm thử & CI/CD:** 61 JVM Unit Tests (Robolectric và Room in-memory), JaCoCo, 19 Android Instrumented Tests (gồm 2 migration test cho Room v8), 3 GitHub Actions workflows (`android-ci.yml`, `android-instrumented-tests.yml`, `android-cd.yml`), skill `check-code` và GitHub Release `v1.5.0`.

### 1.2. Cảnh báo khẩn cấp (P0) — Đã xử lý triệt để
Toàn bộ 4 lỗi biên dịch P0 ban đầu (`nowEpochMs`, `collectAsState`, `Text(...)`, `toggleReminder`) đã được khắc phục từ Sprint 1 và được khóa chặt bằng bộ kiểm tra tĩnh trong `.agents/skills/check-code/`.

---

## 2. Bảng tiến độ tổng thể theo phân hệ

**Ước tính tiến độ hiện tại toàn đồ án: ~98%** *(còn kiểm thử APK trên điện thoại thật và hoàn tất slide thuyết trình bảo vệ — xem `S4-04`)*.

| STT | Phân hệ / Module | Hạng mục chính | Trạng thái | Tiến độ | Phụ trách chính | Ghi chú kỹ thuật |
|---:|---|---|---|---:|---|---|
| 1 | **Kiến trúc, Tài liệu & UI** | `FarmDesign`, 20 screens (5-slot nav), `FarmAnalytics`, `ScreenGallery`, ERD, Schema docs | Hoàn thành | 100% | **Duy** | Đã đồng bộ `README-UI.md`, `PROJECT-STRUCTURE.md`, `ui-review/` (20 ảnh), version `1.5.0` |
| 2 | **Quản lý Thửa đất (`LandPlot`)** | Room CRUD, ảnh nội bộ, lưu trữ an toàn & khôi phục thửa đã ẩn | Hoàn thành | 100% | **Duy** | Chặn ẩn khi còn vụ `ACTIVE`/`PLANNED`, hỗ trợ chụp ảnh & khôi phục |
| 3 | **Quản lý Cây trồng & Vụ trồng** | `CropsScreen`, ảnh cây (`Room v4`), vòng đời `PLANNED → ACTIVE → COMPLETED/CANCELLED` | Hoàn thành | 100% | **Duy** | Đã có lịch sử vụ kết thúc, kiểm tra diện tích & chặn hủy vụ đã thu hoạch |
| 4 | **Chăm sóc & Nhật ký (`Activity` / `Logs`)** | `ActivityDao`, `RecordScreen`, `LogsScreen`, sửa/xóa chăm sóc | Hoàn thành | 100% | **Thiện** & **Minh** | 100% đọc/ghi Room, lọc loại & tháng động |
| 5 | **Thu hoạch & Kho (`Harvest` / `Stock`)** | `HarvestAndInventoryDao`, FIFO, tồn đầu kỳ, điều chỉnh kho, xem theo lô | Hoàn thành | 100% | **Thiện** & **Minh** | Mọi biến động đi qua `stock_movements`, chặn tồn âm |
| 6 | **Bán hàng & Chi phí (`Sale` / `Expense`)** | `FinanceDao`, `recordSaleFifo`, `voidSaleAndRestoreStock`, `voidExpense` | Hoàn thành | 100% | **Thiện** | Hủy bán hoàn kho `SALE_VOID_IN` đúng 1 lần; chuẩn `POSTED`/`VOID` |
| 7 | **Nhắc việc & Thông báo (`Reminder` + WorkManager)** | `ReminderDao`, sửa/xóa nhắc việc, `POST_NOTIFICATIONS`, bật/tắt & hủy Worker | Hoàn thành | 100% | **Thiện** | Parse đúng ngày `dd/MM/yyyy`, tự hủy lịch WorkManager khi tắt công tắc |
| 8 | **Báo cáo & Trang chủ (`Report` / `Home`)** | `ReportDao`, `FarmReportSummary`, `ReportScreen`, `HomeScreen` | Hoàn thành | 100% | **Minh** & **Duy** | 100% KPI & biểu đồ cột/tròn tính từ Room theo kỳ động |
| 9 | **Sao lưu, Khôi phục & Xuất file (JSON/CSV/PDF)** | `FarmBackupManager` (15 bảng, schemaVersion 8 + SHA-256 checksum, đọc được bản sao lưu v7 cũ), lưu bản cục bộ bền vững, CSV/PDF | Hoàn thành | 100% | **Thiện** & **Minh** | Kiểm tra checksum và `schemaVersion` trước khi khôi phục |
| 10 | **Tài khoản & Hồ sơ (`Auth` / `Profile` / `Settings`)** | `AuthRepository`, `AuthViewModel`, sửa hồ sơ & nông trại, đổi/đặt lại mật khẩu | Hoàn thành | 100% | **Minh** & **Duy** | Lưu SHA-256 + salt trên Room, che mật khẩu, phiên độc lập theo nông trại |
| 11 | **Kiểm thử tự động & CI/CD** | 61 JVM Unit Tests, JaCoCo, 19 Instrumented Tests (có migration test `2→8` & `7→8`), CI/CD, Emulator workflow, Release `v1.5.0` | Hoàn thành | 100% | **Minh** (QA) & **Thiện** | Android CI & Instrumented Tests xanh trên `main`; Android CD phát hành `v1.5.0`; còn kiểm thử thủ công trên máy thật ở `S4-04` |
| 12 | **Kho vật tư, QR nguồn gốc & Cảnh báo hạn dùng (PR #17)** | `SupplyMove` (`supply_moves`), `WarehouseTools`, `OriginButton` (ZXing QR), `ExpiryBadge`, FEFO bỏ lô hết hạn, thông báo WorkManager, backup v8 | Hoàn thành | 100% | **Minh** & **Thiện** | Room `v8`, migration `7→8`; unit test hạn dùng/vật tư + test tương thích backup v7 |

---

## 3. Phân vai & Phạm vi sở hữu tệp (Tránh xung đột Git)

| Thành viên | Vai trò chính | Nhóm tệp sở hữu chính |
|---|---|---|
| **Duy** (`BaoDuy-ux`) | **Tech Lead · Core Farm/Plot/Planting · Kiến trúc & Merge PR** | `data/repository/LandPlotRepository.kt`, `data/repository/PlantingRepository.kt`, `data/local/dao/*`, `data/local/database/*`, `feature/landplot/*`, `ui/FarmScreens.kt`, `ui/CropScreens.kt`, `ui/AddPlantingScreen.kt`, `ui/GreenFarmApp.kt`, `docs/*`, `app/build.gradle.kts` |
| **Thiện** (`Đặng Trần Thiện`) | **Data Operations · Kho/Tài chính · Thông báo & Backup Room** | `data/local/dao/{ActivityDao,HarvestAndInventoryDao,FinanceDao,ReminderDao,ReportDao}.kt`, `data/repository/{FarmRecordStatus,FarmBackupManager,FarmOperationsRepository}.kt`, `feature/operations/*`, `platform/reminder/*`, `ui/ActivityScreens.kt`, `ui/SettingsScreens.kt` |
| **Minh** | **UI/UX Data Binding · Báo cáo · Auth/Profile · Export & QA/Testing** | `ui/ActivityScreens.kt` (`LogsScreen`, `ReportScreen`, `InventoryScreen`), `ui/WelcomeScreens.kt`, `ui/SettingsScreens.kt`, `app/src/test/**`, `app/src/androidTest/**`, `.github/**`, `.agents/skills/**` |

---

## 4. Bảng phân công công việc chi tiết (Theo Sprint)

### Sprint 1 — Khôi phục Build, Chuẩn hóa Nền tảng & Kích hoạt CI/CD

| Mã | Thành viên | Công việc cụ thể | Tệp liên quan | Tiêu chí hoàn thành (DoD) | Trạng thái |
|---|---|---|---|---|---|
| **S1-01** | **Thiện** | Sửa toàn bộ 4 lỗi biên dịch P0 trên `main` (`nowEpochMs`, `collectAsState`, `Text(...)`, `toggleReminder`) | `data/repository/*`, `GreenFarmApp.kt`, `ActivityScreens.kt` | `./gradlew :app:compileDebugKotlin :app:assembleDebug` pass 100%, CI xanh | [x] |
| **S1-02** | **Thiện** | Chuẩn hóa trạng thái DB khớp ERD (`POSTED`/`VOID` cho Sale & Expense; `PENDING`/`DONE`/`CANCELLED` cho Reminder) và sửa mapping `FarmLog.kind` | `FarmRecordStatus.kt`, `FarmOperationsViewModel.kt` | Log thu hoạch/bán/chi phí/chăm sóc hiển thị đúng icon, màu, đơn vị và bộ lọc | [x] |
| **S1-03** | **Duy** | Sửa lỗi nested `database.withTransaction` trong `LandPlotRepository.updatePlot`; cấu hình `ksp { arg("room.schemaLocation", "$projectDir/schemas") }` và chuyển `work-runtime-ktx` vào `libs.versions.toml` | `LandPlotRepository.kt`, `app/build.gradle.kts`, `gradle/libs.versions.toml` | Không còn cảnh báo Room schema export; dependency quản lý tập trung qua Version Catalog | [x] |
| **S1-04** | **Duy** | Dọn dẹp mã khung thừa (`feature/*Template.kt`, `data/local/demo/*`, `recovery/*`) để tránh nhầm lẫn khi phát triển | `docs/PROJECT-STRUCTURE.md`, `app/src/**` | Cấu trúc thư mục sạch, thay `FarmRepositoryTemplateTest` bằng test nghiệp vụ thật | [x] |
| **S1-05** | **Minh** | Kiểm thử toàn bộ pipeline GitHub Actions (`android-ci.yml`, `android-cd.yml`) và chạy thử skill `check-code` trên máy; hướng dẫn Duy và Thiện cách dùng trước khi push | `.github/workflows/*`, `.agents/skills/check-code/*` | `Android CI` chạy xanh đầy đủ các job (Static Checks, Unit Tests, JaCoCo, Lint, Debug & Release build) | [x] |

---

### Sprint 2 — Nối 100% Nghiệp vụ Lõi với Room (Bỏ dữ liệu mẫu `FarmState`)

| Mã | Thành viên | Công việc cụ thể | Tệp liên quan | Tiêu chí hoàn thành (DoD) | Trạng thái |
|---|---|---|---|---|---|
| **S2-01** | **Duy** | Bổ sung vòng đời vụ trồng: `PLANNED → ACTIVE`, hoàn thành vụ (`COMPLETED`), hủy vụ (`CANCELLED` nếu chưa có thu hoạch), hiển thị lịch sử vụ trên `LandDetailScreen` | `PlantingDao.kt`, `PlantingRepository.kt`, `LandPlotViewModel.kt`, `FarmScreens.kt` | Kết thúc vụ giải phóng diện tích đất trống; không cho hủy vụ đã thu hoạch | [x] |
| **S2-02** | **Duy** | Bổ sung UI lưu trữ / khôi phục thửa đất (chặn lưu trữ khi còn vụ `ACTIVE`/`PLANNED`); nối KPI thật trên `HomeScreen` và tab Nhật ký/Chi phí trên `LandDetailScreen` theo `plotId` | `LandPlotRepository.kt`, `FarmScreens.kt`, `GreenFarmApp.kt` | `HomeScreen` hiển thị sản lượng & doanh thu thật từ Room; đổi tên thửa đất không mất nhật ký | [x] |
| **S2-03** | **Thiện** | Bổ sung ô nhập **đơn giá / tổng tiền bán** và tên khách hàng trong `RecordScreen`; bổ sung nghiệp vụ **hủy phiếu bán hoàn kho (`SALE_VOID_IN`)** và **hủy chi phí (`VOID`)** | `FinanceDao.kt`, `FarmOperationsRepository.kt`, `FarmOperationsViewModel.kt`, `ActivityScreens.kt` | Bán hàng tính đúng `totalVnd`, giảm tồn FIFO; hủy phiếu hoàn lại đúng tồn kho và chỉ hoàn 1 lần | [x] |
| **S2-04** | **Thiện** | Bổ sung nghiệp vụ kho đầy đủ: **tồn đầu kỳ (`OPENING_IN`)**, **điều chỉnh kho có lý do (`ADJUST_IN`/`ADJUST_OUT`)**, và xem chi tiết theo từng lô (`StockLot`) | `HarvestAndInventoryDao.kt`, `FarmOperationsRepository.kt`, `FarmOperationsViewModel.kt` | Mọi thay đổi tồn kho đi qua `stock_movements`; không cho tồn âm | [x] |
| **S2-05** | **Thiện** | Sửa `RemindersScreen` parse đúng ngày chọn (`dd/MM/yyyy` → epoch millis), liên kết `plantingId`, sửa/xóa nhắc việc; xin quyền runtime `POST_NOTIFICATIONS` (Android 13+) và công tắc bật/tắt đồng bộ (kèm hủy lịch `WorkManager`) | `ReminderDao.kt`, `ActivityScreens.kt`, `SettingsScreens.kt`, `ReminderNotificationWorker.kt` | Tạo nhắc việc đúng ngày hạn; nhận thông báo thật trên Android 13+; tắt công tắc thì hủy lịch Worker | [x] |
| **S2-06** | **Minh** | Chuyển `LogsScreen` và `InventoryScreen` đọc/ghi trực tiếp qua `FarmOperationsViewModel` (bỏ đọc/ghi qua `FarmState` / `SharedPreferences`), bổ sung lọc tháng động theo dữ liệu thực tế | `ActivityScreens.kt`, `GreenFarmApp.kt` | Tắt/mở lại app dữ liệu kho và nhật ký giữ nguyên hoàn toàn từ SQLite Room | [x] |

---

### Sprint 3 — Báo cáo Thật, Sao lưu Toàn bộ DB, Tài khoản & Xuất File

| Mã | Thành viên | Công việc cụ thể | Tệp liên quan | Tiêu chí hoàn thành (DoD) | Trạng thái |
|---|---|---|---|---|---|
| **S3-01** | **Minh** | Nối `ReportScreen` với dữ liệu thật từ `FarmReportSummary`: chọn tháng/kỳ thực tế, vẽ biểu đồ cột theo tháng và biểu đồ tròn theo loại cây / hạng mục chi phí, xử lý trạng thái rỗng đẹp | `ReportDao.kt`, `ActivityScreens.kt`, `FarmOperationsRepository.kt` | Số tổng, biểu đồ cột và biểu đồ tròn cập nhật ngay khi ghi thu hoạch/bán/chi phí | [x] |
| **S3-02** | **Thiện** | Hoàn thiện `exportFullBackupJson()` và `restoreFromBackupJson()` cho đầy đủ các bảng theo đúng thứ tự khóa ngoại (hiện là 15 bảng v8; có `schemaVersion`, kiểm tra SHA-256 `checksum`/validate trước khi ghi đè trong 1 transaction); tách `FarmFullDataLayer.kt` thành các file DAO & Repository gọn gàng | `data/local/dao/*`, `data/repository/FarmBackupManager.kt`, `data/repository/FarmOperationsRepository.kt`, `SettingsScreens.kt` | Xuất JSON → khôi phục sang DB trắng nguyên vẹn 15 bảng không lỗi FK; từ chối JSON bị sửa đổi checksum; lưu bền vững bản sao lưu cục bộ | [x] |
| **S3-03** | **Minh** | Hoàn thiện màn hình **Tài khoản / Hồ sơ / Cài đặt**: đăng ký & đăng nhập cục bộ (`AuthRepository`), lưu/hiển thị thông tin thật từ `UserEntity` & `FarmEntity`, che mật khẩu khi nhập, hiển thị đúng `versionName` từ app | `WelcomeScreens.kt`, `SettingsScreens.kt`, `AuthRepository.kt`, `UserDao.kt` | Đổi tên/email/SĐT/nông trại lưu vào Room và giữ sau khi khởi động lại; luồng đăng xuất/đăng nhập hoạt động nhất quán | [x] |
| **S3-04** | **Minh** | Nâng cấp xuất **CSV / PDF** trong `MoreScreen` lấy dữ liệu trực tiếp từ Room (hợp nhất Activity + Harvest + Sale + Expense), giữ bảo vệ CSV formula injection | `SettingsScreens.kt`, `FarmOperationsViewModel.kt` | File CSV mở đúng tiếng Việt UTF-8 trên Excel; PDF định dạng sạch, không tràn dòng/in thừa số `0` | [x] |
| **S3-05** | **Duy** | Rà soát tối ưu UX/UI toàn app: hỗ trợ xoay màn hình (`rememberSaveable`), kiểm tra trạng thái trống (`EmptyScreen`), che mật khẩu, gỡ bỏ mã nối cũ `BindFarmStateToRoom` khỏi ViewModel (`FarmState` chỉ còn giữ tùy chọn nhẹ & fixture Preview/Test) | `ui/*`, `FarmOperationsViewModel.kt`, `ScreenGallery.kt` | Toàn bộ màn hình render sạch không crash, app thật không dùng dữ liệu mẫu hardcoded | [x] |

---

### Sprint 4 — Kiểm thử Tự động, Tối ưu & Đóng gói Nộp Đồ Án

| Mã | Thành viên | Công việc cụ thể | Tệp liên quan | Tiêu chí hoàn thành (DoD) | Trạng thái |
|---|---|---|---|---|---|
| **S4-01** | **Minh** | Viết bộ **Unit Test (JVM)** cho nghiệp vụ: validation diện tích/ngày/số lượng, tính thành tiền bán hàng, FIFO trừ kho, hủy phiếu hoàn kho, báo cáo tổng hợp, `FarmAnalytics`, backup JSON + checksum | `app/src/test/java/com/example/agriculture_management/**` | `./gradlew :app:testDebugUnitTest :app:jacocoTestReport` pass toàn bộ (hiện **61 test cases** >= 20) | [x] |
| **S4-02** | **Thiện** | Viết **Instrumented Room Test** cho `FarmOperationsRepository` & `AuthRepository` (thu hoạch → tạo lô → bán FIFO → bán quá tồn bị từ chối → hủy bán hoàn kho → backup/restore + checksum) | `app/src/androidTest/java/com/example/agriculture_management/FarmOperationsInstrumentedTest.kt`, `AuthAndOperationsIntegrationTest.kt` | Pass toàn bộ test giao dịch Room trên Android SQLite / Emulator | [x] |
| **S4-03** | **Duy** | Rà soát `ComposeFlowTest` & `PlantingFlowTest` phù hợp luồng Room mới; chạy Android Lint về 0 error; cập nhật `ui-review/` & kích hoạt workflow `Android Instrumented Tests` trên PR | `app/src/androidTest/**`, `ui-review/**`, `.github/workflows/android-instrumented-tests.yml` | `./gradlew :app:lintDebug` 0 error; `ui-review/` đủ 20 màn hình mới; Emulator CI chạy xanh | [x] |
| **DL-01** | Minh | Cô lập sao lưu | Cài đặt | Tách dữ liệu theo nông trại, không xuất tài khoản, chặn ghi chéo khi nhập | [x] |
| **KHO-01** | Minh | Lọc lô cần kiểm tra từ cảnh báo hạn dùng | Kho nông sản | Chỉ hiện lô còn hàng đã hết hạn hoặc đến hạn trong 3 ngày, hạn gần nhất trước | [x] |
| **S4-04** | **Cả 3 người** | Sau khi có bản phát hành `v1.5.0`: kiểm thử APK release cài trên điện thoại Android thật, hoàn thiện slide bảo vệ | GitHub Release `v1.5.0`, slide bảo vệ | APK cài chạy mượt trên máy thật, hoàn tất slide bảo vệ | [ ] |
| **S4-05** | **Thiện** | Chốt phát hành `v1.4.0` (Room v8): bump `versionName/versionCode`, thêm `FarmDatabaseMigrationTest` (`2→8`, `7→8`) + test tương thích backup v7, đồng bộ toàn bộ tài liệu/ERD/schema theo Room v8 (15 bảng), tạo tag `v1.4.0` kích hoạt **Android CD** và xác minh GitHub Release + APK/AAB | `app/build.gradle.kts`, `app/src/androidTest/**`, `app/src/test/**`, `docs/**`, `README-UI.md`, tag `v1.4.0` | Android CI xanh; Android Instrumented Tests trên emulator xanh; CD tạo GitHub Release `v1.4.0` kèm APK/AAB + `SHA256SUMS.txt` | [x] |
| **KHO-02** | Minh | Tra cứu lịch sử vật tư | Kho vật tư | Lọc theo tên và chiều nhập, xuất, giữ nguyên số dư | [x] |
| **KHO-03** | Minh | Tồn kho khi bán | Ghi nhanh | Tách lượng đủ hạn và quá hạn theo ngày bán, kiểm tra trước khi ghi | [x] |
| **S4-06** | **Thiện** | Phát hành `v1.5.0`: gộp PR #19–#22, sửa `ComposeFlowTest.saleCannotExceedAvailableStock` theo thông báo bán hàng mới, bump `versionName/versionCode`, đồng bộ số liệu kiểm thử trong tài liệu, tạo tag `v1.5.0` kích hoạt **Android CD** | `app/build.gradle.kts`, `app/src/androidTest/java/com/example/agriculture_management/ComposeFlowTest.kt`, `docs/TIEN-DO-VA-PHAN-CONG.md`, `README-UI.md`, tag `v1.5.0` | Android CI xanh; Android Instrumented Tests trên emulator xanh 19/19; CD tạo GitHub Release `v1.5.0` kèm APK/AAB + `SHA256SUMS.txt` | [x] |
| **S4-07** | **Thiện** | Xuất QR nguồn gốc: lô hàng (Kho + nhật ký thu hoạch), QR vụ trồng (bản đồ thửa ⋮), lưu ảnh vào Thư viện hoặc chia sẻ; bản đồ chia lưới thêm lớp **Cây trồng theo khu** nhiều loại cây/thửa (`plot_crop_zones`, Room v11); cách ly thuốc BVTV (ngày cách ly khi Phun thuốc, chặn thu hoạch sớm, cảnh báo trên thửa) | `data/local/**`, `data/repository/**`, `ui/QrOrigin.kt`, `ui/FieldTerrainView.kt`, `ui/FieldMonitorScreen.kt`, `ui/ActivityScreens.kt`, `ui/GreenFarmApp.kt`, `ui/WarehouseTools.kt`, `res/xml/file_paths.xml`, tests `IsolationPolicyTest`, `QrTextTest`, `FarmOperationsRepositoryTest` | Lưu/chia sẻ QR hoạt động; gán cây cho từng khu lưu Room + sao lưu/khôi phục; phun có cách ly thì chặn thu hoạch đến ngày an toàn; unit tests + `check_all.sh` đạt | [x] |
| **S4-09** | **Thiện** | Rà soát E2E toàn bộ chức năng trên emulator, sửa các lỗi phát hiện được rồi chạy lại tất cả luồng: (1) hiện lỗi trong hộp thoại thay vì nuốt lỗi (đăng ký/đăng nhập/quên mật khẩu, đổi mật khẩu, hồ sơ, thửa đất); (2) diện tích từng khu ở bản đồ thửa và thông báo phân vùng hiển thị 2 chữ số thập phân; (3) lượng có thể bán theo ngày nhập lô (không bán hàng nhập sau ngày bán); (4) thu hoạch để trống ghi chú không còn tự nối "thửa • ngày"; (5) worker nhắc việc chỉ lấy nhắc việc đúng nông trại (`findDueReminders(farmId, deadline)`); (6) lỗi nhỏ: "Sao lưu ngay" lưu ngày sao lưu, câu chữ thông báo định kỳ, "Thêm nhắc việc" mặc định phạm vi "Toàn nông trại", đổi phạm vi nhắc việc gắn vào vụ đang trồng (ACTIVE trước PLANNED), sửa nhắc việc giữ giờ hẹn gốc, xuất kho trừ lô hết hạn trước, sửa nhật ký không giữ giá trị tưới/cách ly cũ, nhập tệp sao lưu sai định dạng báo lỗi thân thiện | `feature/auth/AuthViewModel.kt`, `ui/WelcomeScreens.kt`, `ui/SettingsScreens.kt`, `ui/GreenFarmApp.kt`, `ui/ActivityScreens.kt`, `ui/FieldMonitorScreen.kt`, `ui/FieldTerrainView.kt`, `ui/SaleAvailability.kt`, `data/local/dao/ActivityDao.kt`, `data/local/dao/HarvestAndInventoryDao.kt`, `data/local/dao/ReminderDao.kt`, `data/repository/FarmOperationsRepository.kt`, `data/repository/FarmBackupManager.kt`, `platform/reminder/ReminderNotificationWorker.kt`, tests `FarmOperationsRepositoryTest`, `SaleAvailabilityTest` | Chạy lại E2E trên emulator 211/211 mục đạt (gồm nhóm lỗi D1–D5, lỗi nhỏ, nhắc việc R1–R5, worker F14, smoke 13 màn hình chính S01–S13); `check_all.sh` đạt; Android CI xanh | [x] |

---

## 5. Quy trình làm việc bắt buộc (Git + Skill `check-code` + CI/CD)

Mỗi thành viên (**Minh**, **Thiện**, **Duy**) khi thực hiện bất kỳ task nào đều tuân theo **6 bước sau**:

1. **Cập nhật `main` và tạo nhánh riêng** (không commit trực tiếp lên `main`):
   ```bash
   git checkout main
   git pull origin main
   git checkout -b feat/ten-tinh-nang
   ```
2. **Code đúng phạm vi task** được phân công trong bảng ở Mục 4.
3. **Chạy Skill `check-code` trước khi push**:
   - Windows PowerShell: `.\.agents\skills\check-code\scripts\check_all.ps1`
   - macOS / Linux / Git Bash: `bash .agents/skills/check-code/scripts/check_all.sh`
4. **Cập nhật tiến độ** trong tệp này (`[ ]` → `[x]`) nếu hoàn thành hạng mục.
5. **Push nhánh & mở Pull Request vào `main`** (điền đầy đủ checklist trong `.github/PULL_REQUEST_TEMPLATE.md`).
6. **Kiểm tra GitHub Actions CI (`Android CI`)**:
   - Chỉ yêu cầu review & merge khi **toàn bộ job CI đều PASS** (`Static Code & Project Checks`, `Build, Unit Tests, Coverage & Android Lint`).
   - Sau khi merge bản hoàn thiện cuối, tạo tag `v1.5.0` để kích hoạt **CD (`Android CD`)** tự động đóng gói APK/AAB & tạo GitHub Release.
