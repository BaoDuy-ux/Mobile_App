# Tiến Độ & Bảng Phân Công Đồ Án — Nông Sản Xanh (`Mobile_App`)

> **Repository:** `https://github.com/BaoDuy-ux/Mobile_App`  
> **Nền tảng:** Android (Kotlin 2.0.21 · Jetpack Compose · Room 2.7.0 · KSP · WorkManager 2.10.0)  
> **Cấu hình SDK:** `minSdk = 26` · `compileSdk = 36` · `targetSdk = 36` · `Java 21 (CI) / Java 11 bytecode` · `Gradle 8.13` · `AGP 8.12.3`  
> **Phiên bản ứng dụng:** `v1.3.0` (`versionCode = 4`) · **Room Schema:** `v5` (`13 bảng`)  
> **Nhóm thực hiện (3 thành viên):** **Duy** (`BaoDuy-ux`) · **Thiện** (`Đặng Trần Thiện`) · **Minh**  
> **Cập nhật lần cuối:** 2026-12-23 (đồng bộ tài liệu & `ui-review/` cho bản UI Redesign 5-slot nav + Room `v5`, chuẩn bị phát hành `v1.3.0`)

---

## 1. Tổng quan hiện trạng đồ án

### 1.1. Tóm tắt đã hoàn thiện
- **Giao diện (UI):** Hoàn thiện 20 màn hình Jetpack Compose (`ui/*`) gồm thanh điều hướng 5 vị trí (`FarmBottomNavBar`), màn hình **Ghi nhận (`RecordScreen`)** đính kèm ảnh hoạt động/thu hoạch & tùy chỉnh ngày ghi nhận, **Báo cáo (`ReportScreen`)** với `FarmAnalytics` so sánh kỳ trước, thanh tìm kiếm thửa đất, màn hình quản lý **Loại cây trồng (`CropsScreen`)** độc lập, hỗ trợ chọn/chụp ảnh nội bộ cho cây trồng/thửa đất/nhật ký, đầy đủ trạng thái rỗng, hộp thoại xác nhận, xoay màn hình (`rememberSaveable`), che mật khẩu, `ScreenGallery.kt` và bộ ảnh tham chiếu `ui-review/` (20 ảnh `1080×2400`).
- **Thiết kế & Tài liệu:** Hoàn thiện `docs/PROJECT-STRUCTURE.md`, sơ đồ ERD 13 bảng (`docs/design/erd.mmd`), Class Diagram (`docs/design/class-diagram.md`), `docs/design/DATABASE-API-DESIGN.md`, `docs/design/SQLITE-ROOM-SCHEMA.md`, `README-UI.md`, tài liệu học tập PDF và bộ báo cáo hoàn thiện từng đợt trong `docs/reports/`.
- **Tầng dữ liệu Room (`v5`, 13 Entity):** Đầy đủ 13 bảng với `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5` (bổ sung `photoUri` cho `activities` & `harvests`), xuất schema `2.json` → `5.json` tại `app/schemas/`. Tầng dữ liệu gồm 10 DAO trong `data/local/dao/*` (`AuthAndUserDao`, `CropDao`, `LandPlotDao`, `PlantingDao`, `PlantingReadDao`, `ActivityDao`, `HarvestAndInventoryDao`, `FinanceDao`, `ReminderDao`, `ReportDao`) và 6 lớp trong `data/repository/*` (`AuthRepository`, `LandPlotRepository`, `PlantingRepository`, `FarmRecordStatus`, `FarmBackupManager`, `FarmOperationsRepository`).
- **Nghiệp vụ 100% dữ liệu thật:** Xác thực người dùng cục bộ (`AuthRepository`, SHA-256 + salt, cô lập dữ liệu theo nông trại), Thửa đất (tìm kiếm/ẩn/khôi phục), Cây trồng (ảnh bắt buộc khi tạo mới, ẩn/khôi phục), Vụ trồng (`PLANNED → ACTIVE → COMPLETED/CANCELLED`), Chăm sóc & Thu hoạch (đính kèm ảnh `activity_images/`, sửa/xóa) + Kho theo lô FIFO (`OPENING_IN`/`ADJUST_IN`/`ADJUST_OUT`), Bán hàng + Chi phí + Hủy phiếu hoàn kho (`SALE_VOID_IN`/`VOID`), Nhắc việc + WorkManager (tự hủy lập lịch khi tắt thông báo), Báo cáo biểu đồ thật + `FarmAnalytics`, Xuất CSV/PDF từ Room, Sao lưu/Khôi phục JSON 13 bảng có **SHA-256 checksum & validate `schemaVersion`**.
- **Kiểm thử & CI/CD:** 49 JVM Unit Tests (10 suite Robolectric + Room in-memory) + JaCoCo Coverage + 5 suite Android Instrumented Tests + 3 GitHub Actions workflows (`android-ci.yml`, `android-instrumented-tests.yml`, `android-cd.yml`) + skill `check-code`.

### 1.2. Cảnh báo khẩn cấp (P0) — Đã xử lý triệt để
Toàn bộ 4 lỗi biên dịch P0 ban đầu (`nowEpochMs`, `collectAsState`, `Text(...)`, `toggleReminder`) đã được khắc phục từ Sprint 1 và được khóa chặt bằng bộ kiểm tra tĩnh trong `.agents/skills/check-code/`.

---

## 2. Bảng tiến độ tổng thể theo phân hệ

**Ước tính tiến độ hiện tại toàn đồ án: ~96%** *(code, unit test, Room v5, UI redesign, tài liệu & bộ ảnh `ui-review/` đã đồng bộ; sau khi merge PR chỉ còn bước gắn tag `v1.3.0` để CD phát hành APK/Release & hoàn tất thuyết trình bảo vệ)*.

| STT | Phân hệ / Module | Hạng mục chính | Trạng thái | Tiến độ | Phụ trách chính | Ghi chú kỹ thuật |
|---:|---|---|---|---:|---|---|
| 1 | **Kiến trúc, Tài liệu & UI** | `FarmDesign`, 20 screens (5-slot nav), `FarmAnalytics`, `ScreenGallery`, ERD, Schema docs | Hoàn thành | 100% | **Duy** | Đã đồng bộ `README-UI.md`, `PROJECT-STRUCTURE.md`, `ui-review/` (20 ảnh), version `1.3.0` |
| 2 | **Quản lý Thửa đất (`LandPlot`)** | Room CRUD, ảnh nội bộ, lưu trữ an toàn & khôi phục thửa đã ẩn | Hoàn thành | 100% | **Duy** | Chặn ẩn khi còn vụ `ACTIVE`/`PLANNED`, hỗ trợ chụp ảnh & khôi phục |
| 3 | **Quản lý Cây trồng & Vụ trồng** | `CropsScreen`, ảnh cây (`Room v4`), vòng đời `PLANNED → ACTIVE → COMPLETED/CANCELLED` | Hoàn thành | 100% | **Duy** | Đã có lịch sử vụ kết thúc, kiểm tra diện tích & chặn hủy vụ đã thu hoạch |
| 4 | **Chăm sóc & Nhật ký (`Activity` / `Logs`)** | `ActivityDao`, `RecordScreen`, `LogsScreen`, sửa/xóa chăm sóc | Hoàn thành | 100% | **Thiện** & **Minh** | 100% đọc/ghi Room, lọc loại & tháng động |
| 5 | **Thu hoạch & Kho (`Harvest` / `Stock`)** | `HarvestAndInventoryDao`, FIFO, tồn đầu kỳ, điều chỉnh kho, xem theo lô | Hoàn thành | 100% | **Thiện** & **Minh** | Mọi biến động đi qua `stock_movements`, chặn tồn âm |
| 6 | **Bán hàng & Chi phí (`Sale` / `Expense`)** | `FinanceDao`, `recordSaleFifo`, `voidSaleAndRestoreStock`, `voidExpense` | Hoàn thành | 100% | **Thiện** | Hủy bán hoàn kho `SALE_VOID_IN` đúng 1 lần; chuẩn `POSTED`/`VOID` |
| 7 | **Nhắc việc & Thông báo (`Reminder` + WorkManager)** | `ReminderDao`, sửa/xóa nhắc việc, `POST_NOTIFICATIONS`, bật/tắt & hủy Worker | Hoàn thành | 100% | **Thiện** | Parse đúng ngày `dd/MM/yyyy`, tự hủy lịch WorkManager khi tắt công tắc |
| 8 | **Báo cáo & Trang chủ (`Report` / `Home`)** | `ReportDao`, `FarmReportSummary`, `ReportScreen`, `HomeScreen` | Hoàn thành | 100% | **Minh** & **Duy** | 100% KPI & biểu đồ cột/tròn tính từ Room theo kỳ động |
| 9 | **Sao lưu, Khôi phục & Xuất file (JSON/CSV/PDF)** | `FarmBackupManager` (13 bảng + SHA-256 checksum), lưu bản cục bộ bền vững, CSV/PDF | Hoàn thành | 100% | **Thiện** & **Minh** | Đã tách khỏi `FarmFullDataLayer.kt`, kiểm tra checksum & `schemaVersion` trước transaction |
| 10 | **Tài khoản & Hồ sơ (`Auth` / `Profile` / `Settings`)** | `AuthRepository`, `AuthViewModel`, sửa hồ sơ & nông trại, đổi/đặt lại mật khẩu | Hoàn thành | 100% | **Minh** & **Duy** | Lưu SHA-256 + salt trên Room, che mật khẩu, phiên độc lập theo nông trại |
| 11 | **Kiểm thử tự động & CI/CD** | 42 JVM Unit Tests, JaCoCo, 17 Instrumented Tests, CI/CD & Emulator workflow | Gần hoàn tất | 90% | **Minh** (QA) & cả nhóm | Chạy Emulator CI trên PR; còn bước tạo tag `v1.2.0` & kiểm thử máy thật |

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
| **S3-02** | **Thiện** | Hoàn thiện `exportFullBackupJson()` và `restoreFromBackupJson()` cho đầy đủ 13 bảng theo đúng thứ tự khóa ngoại (có `schemaVersion`, kiểm tra SHA-256 `checksum`/validate trước khi ghi đè trong 1 transaction); tách `FarmFullDataLayer.kt` thành các file DAO & Repository gọn gàng | `data/local/dao/*`, `data/repository/FarmBackupManager.kt`, `data/repository/FarmOperationsRepository.kt`, `SettingsScreens.kt` | Xuất JSON → khôi phục sang DB trắng nguyên vẹn 13 bảng không lỗi FK; từ chối JSON bị sửa đổi checksum; lưu bền vững bản sao lưu cục bộ | [x] |
| **S3-03** | **Minh** | Hoàn thiện màn hình **Tài khoản / Hồ sơ / Cài đặt**: đăng ký & đăng nhập cục bộ (`AuthRepository`), lưu/hiển thị thông tin thật từ `UserEntity` & `FarmEntity`, che mật khẩu khi nhập, hiển thị đúng `versionName` từ app | `WelcomeScreens.kt`, `SettingsScreens.kt`, `AuthRepository.kt`, `UserDao.kt` | Đổi tên/email/SĐT/nông trại lưu vào Room và giữ sau khi khởi động lại; luồng đăng xuất/đăng nhập hoạt động nhất quán | [x] |
| **S3-04** | **Minh** | Nâng cấp xuất **CSV / PDF** trong `MoreScreen` lấy dữ liệu trực tiếp từ Room (hợp nhất Activity + Harvest + Sale + Expense), giữ bảo vệ CSV formula injection | `SettingsScreens.kt`, `FarmOperationsViewModel.kt` | File CSV mở đúng tiếng Việt UTF-8 trên Excel; PDF định dạng sạch, không tràn dòng/in thừa số `0` | [x] |
| **S3-05** | **Duy** | Rà soát tối ưu UX/UI toàn app: hỗ trợ xoay màn hình (`rememberSaveable`), kiểm tra trạng thái trống (`EmptyScreen`), che mật khẩu, gỡ bỏ mã nối cũ `BindFarmStateToRoom` khỏi ViewModel (`FarmState` chỉ còn giữ tùy chọn nhẹ & fixture Preview/Test) | `ui/*`, `FarmOperationsViewModel.kt`, `ScreenGallery.kt` | Toàn bộ màn hình render sạch không crash, app thật không dùng dữ liệu mẫu hardcoded | [x] |

---

### Sprint 4 — Kiểm thử Tự động, Tối ưu & Đóng gói Nộp Đồ Án

| Mã | Thành viên | Công việc cụ thể | Tệp liên quan | Tiêu chí hoàn thành (DoD) | Trạng thái |
|---|---|---|---|---|---|
| **S4-01** | **Minh** | Viết bộ **Unit Test (JVM)** cho nghiệp vụ: validation diện tích/ngày/số lượng, tính thành tiền bán hàng, FIFO trừ kho, hủy phiếu hoàn kho, báo cáo tổng hợp, `FarmAnalytics`, backup JSON 13 bảng + checksum | `app/src/test/java/com/example/agriculture_management/**` | `./gradlew :app:testDebugUnitTest :app:jacocoTestReport` pass toàn bộ (**49 test cases** >= 20) | [x] |
| **S4-02** | **Thiện** | Viết **Instrumented Room Test** cho `FarmOperationsRepository` & `AuthRepository` (thu hoạch → tạo lô → bán FIFO → bán quá tồn bị từ chối → hủy bán hoàn kho → backup/restore 13 bảng + checksum) | `app/src/androidTest/java/com/example/agriculture_management/FarmOperationsInstrumentedTest.kt`, `AuthAndOperationsIntegrationTest.kt` | Pass toàn bộ test giao dịch Room trên Android SQLite / Emulator | [x] |
| **S4-03** | **Duy** | Rà soát `ComposeFlowTest` & `PlantingFlowTest` phù hợp luồng Room mới; chạy Android Lint về 0 error; cập nhật `ui-review/` & kích hoạt workflow `Android Instrumented Tests` trên PR | `app/src/androidTest/**`, `ui-review/**`, `.github/workflows/android-instrumented-tests.yml` | `./gradlew :app:lintDebug` 0 error; `ui-review/` đủ 20 màn hình mới; Emulator CI chạy xanh | [x] |
| **S4-04** | **Cả 3 người** | Sau khi merge PR vào `main`: tạo tag release (`v1.3.0` cho bản PR #14 + Room v5; trước đó đã có `v1.2.0` tại `49ecc9e`) kích hoạt CD workflow (`android-cd.yml`), kiểm thử APK cài trên điện thoại Android thật, hoàn thiện slide bảo vệ | `README-UI.md`, `docs/*`, GitHub Release | Có GitHub Release `v1.3.0` + APK cài chạy mượt trên máy thật, hoàn tất slide bảo vệ | [ ] |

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
   - Sau khi merge bản hoàn thiện cuối, tạo tag `v1.2.0` để kích hoạt **CD (`Android CD`)** tự động đóng gói APK/AAB & tạo GitHub Release.
