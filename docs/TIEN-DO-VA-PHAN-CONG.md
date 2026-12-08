# Tiến Độ & Bảng Phân Công Đồ Án — Nông Sản Xanh (`Mobile_App`)

> **Repository:** `https://github.com/BaoDuy-ux/Mobile_App`  
> **Nền tảng:** Android (Kotlin 2.0.21 · Jetpack Compose · Room 2.7.0 · KSP · WorkManager 2.10.0)  
> **Cấu hình SDK:** `minSdk = 26` · `compileSdk = 36` · `targetSdk = 36` · `Java 11` · `Gradle 8.13` · `AGP 8.12.3`  
> **Nhóm thực hiện (3 thành viên):** **Duy** (`BaoDuy-ux`) · **Thiện** (`Đặng Trần Thiện`) · **Minh**  
> **Cập nhật lần cuối:** 2026-12-06 (dựa trên commit mới nhất `591979a` trên `main`)

---

## 1. Tổng quan hiện trạng đồ án

### 1.1. Tóm tắt đã đạt được
- **Giao diện (UI):** Hoàn thành khung 18 màn hình tham chiếu bằng Jetpack Compose (`ui/*`), có `ScreenGallery.kt` và ảnh đối chiếu trong `ui-review/`.
- **Thiết kế & Tài liệu:** Hoàn thiện tài liệu kiến trúc mã nguồn (`docs/PROJECT-STRUCTURE.md`), sơ đồ ERD 13 bảng (`docs/design/erd.mmd`), Class Diagram (`docs/design/class-diagram.mmd`), thiết kế Database & API (`docs/design/DATABASE-API-DESIGN.md`), và Room Schema (`docs/design/SQLITE-ROOM-SCHEMA.md`).
- **Tầng dữ liệu Room (13 Entity):** Đã khai báo đầy đủ 13 bảng trong `FarmDatabase` (version 2) và nối hoàn chỉnh luồng **Thửa đất (`LandPlot`) + Vụ trồng (`Planting`)** với Room, transaction kiểm tra diện tích, kèm test `PlantingRepositoryTest` và `PlantingFlowTest`.
- **Tầng vận hành & thông báo (đang tích hợp):** Đã bổ sung 5 DAO mới (`ActivityDao`, `HarvestAndInventoryDao`, `FinanceDao`, `ReminderDao`, `ReportDao`), `FarmOperationsRepository` (FIFO bán hàng, thu hoạch, chi phí, nhắc việc, báo cáo, backup JSON), `FarmOperationsViewModel`, và `ReminderNotificationWorker` (WorkManager).

### 1.2. Cảnh báo khẩn cấp (P0) — Đang lỗi biên dịch trên `main`
Các commit ngày `2026-11-18` (`5546d28` → `591979a`) được đẩy thẳng lên `main` khi chưa có CI, hiện gây **4 lỗi biên dịch chặn build** cần sửa ngay lập tức trước khi tách nhánh làm tiếp:

| Mức | Tệp & Vị trí | Lỗi cụ thể | Hướng xử lý | Phụ trách | Trạng thái |
|---|---|---|---|---|---|
| **P0** | `data/local/FarmFullDataLayer.kt` (dòng 406, 411, 435, 498, 570, 595, 612, 629, 646, 731, 749, 766, 767) | Gọi `clock.nowMillis()` nhưng `AppClock` chỉ khai báo `nowEpochMs()` | Đổi toàn bộ `clock.nowMillis()` → `clock.nowEpochMs()` | **Thiện** | [x] Đã sửa |
| **P0** | `ui/GreenFarmApp.kt` (dòng 48–50, 60) | `val opsState = operationsViewModel.uiState` là `StateFlow` (thiếu `.collectAsState()`); gọi `message(it)` ở dòng 50 trước khi khai báo `fun message()` ở dòng 60 | Dùng `val opsState by operationsViewModel.uiState.collectAsState()` và đưa `fun message(...)` lên trước `LaunchedEffect` | **Thiện** | [x] Đã sửa |
| **P0** | `ui/ActivityScreens.kt` (dòng 163) | Lỗi cú pháp `Tif (...) ... else ext(...)` do chèn `if` làm gãy lời gọi `Text(...)` | Viết lại `Text(if (hasRealReport && opsState != null) ... else ..., style = ..., modifier = ...)` | **Thiện** | [x] Đã sửa |
| **P0** | `ui/ActivityScreens.kt` (dòng 256) | Truy cập `rem.done` không tồn tại trên `ReminderRow` (chỉ có `status: String`) | Truyền trực tiếp giá trị `it` từ `Checkbox(onCheckedChange = { checked -> ... toggleReminder(rem.id, checked) })` | **Thiện** | [x] Đã sửa |

---

## 2. Bảng tiến độ tổng thể theo phân hệ

**Ước tính tiến độ hiện tại toàn đồ án: ~52%**

| STT | Phân hệ / Module | Hạng mục chính | Trạng thái | Tiến độ | Phụ trách chính | Ghi chú kỹ thuật |
|---:|---|---|---|---:|---|---|
| 1 | **Kiến trúc, Tài liệu & UI 18 màn hình** | `FarmDesign`, 18 screens, `ScreenGallery`, ERD, Schema docs | Đã xong nền tảng | 90% | **Duy** | Cần đồng bộ version app & cập nhật doc sau khi nối hết Room |
| 2 | **Quản lý Thửa đất (`LandPlot`)** | Room CRUD, `LandPlotViewModel`, kiểm tra diện tích | Đang hoàn thiện | 85% | **Duy** | Đã xóa nested `withTransaction` thừa; cần thêm UI lưu trữ/xóa thửa đất (chặn khi còn vụ `ACTIVE`) |
| 3 | **Quản lý Vụ trồng (`Planting`)** | Tạo vụ + 5 cây mặc định + kiểm tra diện tích & ngày | Đang hoàn thiện | 75% | **Duy** | Thiếu thao tác đổi trạng thái `PLANNED → ACTIVE → COMPLETED / CANCELLED` và lịch sử vụ đã kết thúc |
| 4 | **Chăm sóc & Nhật ký (`Activity` / `Logs`)** | `ActivityDao`, `RecordScreen`, `LogsScreen` | Lỗi tích hợp | 45% | **Thiện** & **Minh** | Lệch mã `FarmLog.kind` trong `BindFarmStateToRoom` so với `LogCard`/`LogsScreen`; vẫn ghi song song vào `FarmState` |
| 5 | **Thu hoạch & Kho (`Harvest` / `Stock`)** | `HarvestAndInventoryDao`, FIFO xuất kho, `InventoryScreen` | Đang làm | 50% | **Thiện** & **Minh** | `InventoryScreen` vẫn sửa trực tiếp `FarmState`; thiếu nhập tồn đầu kỳ (`OPENING_IN`), điều chỉnh kho (`ADJUST_IN/OUT`), xem theo lô |
| 6 | **Bán hàng & Chi phí (`Sale` / `Expense`)** | `FinanceDao`, `recordSaleFifo`, `recordExpense` | Lỗi tích hợp | 40% | **Thiện** | `RecordScreen` đang truyền `totalAmountVnd = 0L` (thiếu ô nhập giá bán); thiếu hủy phiếu bán hoàn kho (`SALE_VOID_IN`) & hủy chi phí (`VOID`); lệch status (`COMPLETED`/`PAID` vs `POSTED`) |
| 7 | **Nhắc việc & Thông báo (`Reminder` + WorkManager)** | `ReminderDao`, `ReminderNotificationWorker`, `RemindersScreen` | Lỗi build | 50% | **Thiện** | Lỗi `rem.done`; đang hardcode hạn `+ 24h` thay vì parse ngày chọn; chưa xin quyền runtime `POST_NOTIFICATIONS` (Android 13+) |
| 8 | **Báo cáo & Trang chủ (`Report` / `Home`)** | `ReportDao`, `FarmReportSummary`, `ReportScreen`, `HomeScreen` | Đang làm | 30% | **Minh** & **Duy** | Biểu đồ cột/tròn và KPI trên `HomeScreen` (`130 kg`, `900.000 đ`) vẫn là số liệu mẫu |
| 9 | **Sao lưu, Khôi phục & Xuất file (JSON/CSV/PDF)** | `BackupScreen`, `MoreScreen`, `exportFullBackupJson` | Đang làm | 35% | **Thiện** & **Minh** | Backup Room mới xuất 4/13 bảng và restore 3/13 bảng (nguy cơ lỗi FK); CSV/PDF vẫn đọc từ `FarmState` |
| 10 | **Tài khoản & Hồ sơ (`Auth` / `Profile` / `Settings`)** | `LoginScreen`, `ProfileScreen`, `SettingsScreen` | Chưa nối thật | 25% | **Minh** | Đăng nhập/đăng ký đang là dialog mẫu; `ProfileScreen` hardcode email/SĐT; `SettingsScreen` ghi cứng bản `1.0` |
| 11 | **Kiểm thử tự động (Unit + UI Test) & CI/CD** | GitHub Actions CI/CD, Skill `check-code`, Unit/Instrumented Test | Mới thiết lập | 35% | **Minh** (QA) & cả nhóm | Mới có 3 unit test mẫu + 2 suite instrumented test; cần bổ sung unit test cho toàn bộ Repository/ViewModel |

---

## 3. Phân vai & Phạm vi sở hữu tệp (Tránh xung đột Git)

Để 3 người code song song hiệu quả và ít conflict khi merge PR:

| Thành viên | Vai trò chính | Nhóm tệp sở hữu chính |
|---|---|---|
| **Duy** (`BaoDuy-ux`) | **Tech Lead · Core Farm/Plot/Planting · Kiến trúc & Merge PR** | `data/repository/LandPlotRepository.kt`, `data/repository/PlantingRepository.kt`, `data/local/dao/*`, `data/local/database/*`, `feature/landplot/*`, `ui/FarmScreens.kt`, `ui/AddPlantingScreen.kt`, `ui/GreenFarmApp.kt` (điều phối chung), `docs/*`, `app/build.gradle.kts` |
| **Thiện** (`Đặng Trần Thiện`) | **Data Operations · Kho/Tài chính · Thông báo & Backup Room** | `data/local/FarmFullDataLayer.kt` (tách dần ra từng DAO/Repo), `feature/operations/*`, `platform/reminder/*`, `ui/ActivityScreens.kt` (`RecordScreen`, `RemindersScreen`), `ui/SettingsScreens.kt` (`BackupScreen`) |
| **Minh** | **UI/UX Data Binding · Báo cáo · Auth/Profile · Export & QA/Testing** | `ui/ActivityScreens.kt` (`LogsScreen`, `ReportScreen`, `InventoryScreen`), `ui/WelcomeScreens.kt`, `ui/SettingsScreens.kt` (`ProfileScreen`, `SettingsScreen`, `MoreScreen`), `app/src/test/**`, `app/src/androidTest/**`, `.github/**`, `.agents/skills/**` |

> **Quy tắc phối hợp khi sửa chung tệp (`GreenFarmApp.kt`, `ActivityScreens.kt`, `SettingsScreens.kt`):**  
> Luôn `git pull origin main` trước khi tạo branch mới, tách nhỏ màn hình sang tệp riêng nếu cần, và gửi PR nhỏ theo từng task để Duy/nhóm review nhanh.

---

## 4. Bảng phân công công việc chi tiết (Theo Sprint)

### Sprint 1 — Khôi phục Build, Chuẩn hóa Nền tảng & Kích hoạt CI/CD *(Ưu tiên cao nhất)*

| Mã | Thành viên | Công việc cụ thể | Tệp liên quan | Tiêu chí hoàn thành (DoD) | Trạng thái |
|---|---|---|---|---|---|
| **S1-01** | **Thiện** | Sửa toàn bộ 4 lỗi biên dịch P0 trên `main` (`nowEpochMs`, `collectAsState`, `Text(...)`, `toggleReminder`) | `FarmFullDataLayer.kt`, `GreenFarmApp.kt`, `ActivityScreens.kt` | `./gradlew :app:compileDebugKotlin :app:assembleDebug` pass 100%, CI xanh | [x] |
| **S1-02** | **Thiện** | Chuẩn hóa trạng thái DB khớp ERD (`POSTED`/`VOID` cho Sale & Expense; `PENDING`/`DONE`/`CANCELLED` cho Reminder) và sửa mapping `FarmLog.kind` trong `BindFarmStateToRoom` | `FarmFullDataLayer.kt`, `FarmOperationsViewModel.kt` | Log thu hoạch/bán/chi phí/chăm sóc hiển thị đúng icon, màu, đơn vị và bộ lọc | [x] |
| **S1-03** | **Duy** | Sửa lỗi nested `database.withTransaction` trong `LandPlotRepository.updatePlot`; cấu hình `ksp { arg("room.schemaLocation", "$projectDir/schemas") }` và chuyển `work-runtime-ktx` vào `libs.versions.toml` | `LandPlotRepository.kt`, `app/build.gradle.kts`, `gradle/libs.versions.toml` | Không còn cảnh báo Room schema export; dependency quản lý tập trung qua Version Catalog | [x] |
| **S1-04** | **Duy** | Dọn dẹp hoặc phân tách rõ mã khung thừa (`feature/*Template.kt`, `data/local/demo/*`, `recovery/*`) để tránh nhầm lẫn khi phát triển | `feature/*Template.kt`, `data/local/demo/*`, `docs/PROJECT-STRUCTURE.md` | Cấu trúc thư mục sạch, `FarmRepositoryTemplateTest` được thay/cập nhật tương ứng | [x] |
| **S1-05** | **Minh** | Kiểm thử toàn bộ pipeline GitHub Actions (`android-ci.yml`, `android-cd.yml`) và chạy thử skill `check-code` trên máy; hướng dẫn Duy và Thiện cách dùng trước khi push | `.github/workflows/*`, `.agents/skills/check-code/*` | PR thử nghiệm chạy xanh đầy đủ các job CI và sinh artifact APK Debug | [ ] |

---

### Sprint 2 — Nối 100% Nghiệp vụ Lõi với Room (Bỏ dữ liệu mẫu `FarmState`)

| Mã | Thành viên | Công việc cụ thể | Tệp liên quan | Tiêu chí hoàn thành (DoD) | Trạng thái |
|---|---|---|---|---|---|
| **S2-01** | **Duy** | Bổ sung vòng đời vụ trồng: hoàn thành vụ (`COMPLETED`), hủy vụ (`CANCELLED` nếu chưa có thu hoạch), hiển thị lịch sử vụ trên `LandDetailScreen` | `PlantingDao.kt`, `PlantingRepository.kt`, `LandPlotViewModel.kt`, `FarmScreens.kt` | Kết thúc vụ giải phóng diện tích đất trống; không cho hủy vụ đã thu hoạch | [x] |
| **S2-02** | **Duy** | Bổ sung UI lưu trữ / xóa thửa đất (kèm kiểm tra không có vụ `ACTIVE` trước khi lưu trữ); nối KPI thật trên `HomeScreen` và tab Nhật ký/Chi phí trên `LandDetailScreen` theo `plotId` | `LandPlotRepository.kt`, `FarmScreens.kt`, `GreenFarmApp.kt` | `HomeScreen` hiển thị sản lượng & doanh thu thật từ Room; đổi tên thửa đất không mất nhật ký | [x] |
| **S2-03** | **Thiện** | Bổ sung ô nhập **đơn giá / tổng tiền bán** và tên khách hàng trong `RecordScreen`; bổ sung nghiệp vụ **hủy phiếu bán hoàn kho (`SALE_VOID_IN`)** và **hủy chi phí (`VOID`)** | `FarmFullDataLayer.kt`, `FarmOperationsViewModel.kt`, `ActivityScreens.kt` | Bán hàng tính đúng `totalVnd`, giảm tồn FIFO; hủy phiếu hoàn lại đúng tồn kho và chỉ hoàn 1 lần | [x] |
| **S2-04** | **Thiện** | Bổ sung nghiệp vụ kho đầy đủ: **tồn đầu kỳ (`OPENING_IN`)**, **điều chỉnh kho có lý do (`ADJUST_IN`/`ADJUST_OUT`)**, và xem chi tiết theo từng lô (`StockLot`) | `FarmFullDataLayer.kt`, `FarmOperationsViewModel.kt` | Mọi thay đổi tồn kho đi qua `stock_movements`; không cho tồn âm | [x] |
| **S2-05** | **Thiện** | Sửa `RemindersScreen` parse đúng ngày chọn (`dd/MM/yyyy` → epoch millis) và liên kết `plantingId`; bổ sung xin quyền runtime `POST_NOTIFICATIONS` (Android 13+) và công tắc bật/tắt thông báo đồng bộ với `ReminderNotificationWorker` | `ActivityScreens.kt`, `SettingsScreens.kt`, `ReminderNotificationWorker.kt` | Tạo nhắc việc đúng ngày hạn; nhận thông báo thật trên Android 13+; tắt công tắc thì Worker không gửi | [x] |
| **S2-06** | **Minh** | Chuyển `LogsScreen` và `InventoryScreen` đọc/ghi trực tiếp qua `FarmOperationsViewModel` (bỏ đọc/ghi qua `FarmState` / `SharedPreferences`), bổ sung lọc tháng động theo dữ liệu thực tế | `ActivityScreens.kt`, `GreenFarmApp.kt` | Tắt/mở lại app dữ liệu kho và nhật ký giữ nguyên hoàn toàn từ SQLite Room | [x] |

---

### Sprint 3 — Báo cáo Thật, Sao lưu Toàn bộ DB, Tài khoản & Xuất File

| Mã | Thành viên | Công việc cụ thể | Tệp liên quan | Tiêu chí hoàn thành (DoD) | Trạng thái |
|---|---|---|---|---|---|
| **S3-01** | **Minh** | Nối `ReportScreen` với dữ liệu thật từ `FarmReportSummary`: chọn tháng/kỳ thực tế, vẽ biểu đồ cột theo tuần/tháng và biểu đồ tròn theo loại cây / hạng mục chi phí, xử lý trạng thái rỗng đẹp | `ActivityScreens.kt`, `FarmFullDataLayer.kt` (`ReportDao` nếu cần thêm query theo kỳ) | Số tổng, biểu đồ cột và biểu đồ tròn cập nhật ngay khi ghi thu hoạch/bán/chi phí | [x] |
| **S3-02** | **Thiện** | Hoàn thiện `exportFullBackupJson()` và `restoreFromBackupJson()` cho đầy đủ 13 bảng theo đúng thứ tự khóa ngoại (có `schemaVersion`, kiểm tra checksum/validate trước khi ghi đè trong 1 transaction); tách `FarmFullDataLayer.kt` thành các file DAO & Repository gọn gàng | `FarmFullDataLayer.kt` → `dao/*`, `repository/*`, `SettingsScreens.kt` | Xuất JSON → xóa dữ liệu → nhập lại khôi phục nguyên vẹn 13 bảng không lỗi FK *(Đã nâng cấp JSON 13 bảng; còn bước tách `FarmFullDataLayer.kt`)* | [ ] |
| **S3-03** | **Minh** | Hoàn thiện màn hình **Tài khoản / Hồ sơ / Cài đặt**: cho phép đăng ký & đăng nhập cục bộ (hoặc kết nối Firebase Auth nếu giảng viên yêu cầu), lưu/hiển thị thông tin thật từ `UserEntity`, hiển thị đúng `versionName` từ app | `WelcomeScreens.kt`, `SettingsScreens.kt`, `UserDao.kt` | Đổi tên/email/SĐT lưu vào Room và giữ sau khi khởi động lại; luồng đăng xuất/đăng nhập hoạt động nhất quán | [x] |
| **S3-04** | **Minh** | Nâng cấp xuất **CSV / PDF** trong `MoreScreen` lấy dữ liệu trực tiếp từ Room (hợp nhất Activity + Harvest + Sale + Expense), giữ bảo vệ CSV formula injection | `SettingsScreens.kt`, `FarmOperationsViewModel.kt` | File CSV mở đúng tiếng Việt UTF-8 trên Excel; PDF không lỗi tràn dòng/ký tự | [x] |
| **S3-05** | **Duy** | Rà soát tối ưu UX/UI toàn app: hỗ trợ xoay màn hình, kiểm tra trạng thái trống (`EmptyScreen`), dark/light contrast, accessibility `contentDescription`, loại bỏ hoàn toàn `FarmState` cũ khi đã chuyển hết sang Room | `ui/*`, `ScreenGallery.kt` | Cả 18 màn hình render sạch không crash, không dùng dữ liệu mẫu hardcoded | [ ] |

---

### Sprint 4 — Kiểm thử Tự động, Tối ưu & Đóng gói Nộp Đồ Án

| Mã | Thành viên | Công việc cụ thể | Tệp liên quan | Tiêu chí hoàn thành (DoD) | Trạng thái |
|---|---|---|---|---|---|
| **S4-01** | **Minh** | Viết bộ **Unit Test (JVM)** cho nghiệp vụ: validation diện tích/ngày/số lượng, tính thành tiền bán hàng, FIFO trừ kho, báo cáo tổng hợp, backup JSON parser | `app/src/test/java/com/example/agriculture_management/**` | `./gradlew :app:testDebugUnitTest` pass toàn bộ với >= 20 test cases nghiệp vụ | [ ] |
| **S4-02** | **Thiện** | Viết **Instrumented Room Test** cho `FarmOperationsRepository` (thu hoạch → tạo lô → bán FIFO → bán quá tồn bị từ chối → hủy bán hoàn kho → backup/restore 13 bảng) | `app/src/androidTest/java/com/example/agriculture_management/FarmOperationsRepositoryTest.kt` | Pass toàn bộ test giao dịch Room trên emulator | [ ] |
| **S4-03** | **Duy** | Cập nhật `ComposeFlowTest` & `PlantingFlowTest` phù hợp luồng Room mới; chụp lại bộ ảnh `ui-review/` mới nhất; rà soát Android Lint về 0 error | `app/src/androidTest/**`, `ui-review/**` | `./gradlew :app:lintDebug :app:connectedDebugAndroidTest` xanh | [ ] |
| **S4-04** | **Cả 3 người** | Tạo tag release (`v1.2.0`) kích hoạt CD workflow (`android-cd.yml`), kiểm thử APK cài trên điện thoại Android thật, hoàn thiện slide & báo cáo bảo vệ đồ án | `README-UI.md`, `docs/*`, GitHub Release | Có APK cài chạy mượt trên máy thật, GitHub CI & CD đều xanh | [ ] |

---

## 5. Quy trình làm việc bắt buộc (Git + Skill `check-code` + CI/CD)

Mỗi thành viên (**Minh**, **Thiện**, **Duy**) khi thực hiện bất kỳ task nào đều tuân theo **6 bước sau**:

1. **Cập nhật `main` và tạo nhánh riêng** (không commit trực tiếp lên `main`):
   ```bash
   git checkout main
   git pull origin main
   git checkout -b feat/s2-01-planting-lifecycle   # hoặc fix/s1-01-build-errors
   ```
2. **Code đúng phạm vi task** được phân công trong bảng ở Mục 4.
3. **Chạy Skill `check-code` trước khi push**:
   - Trong Antigravity, nhắn: *"Chạy skill `check-code` kiểm tra code và CI/CD giúp mình"* (hoặc chạy trực tiếp script):
     - Windows PowerShell: `.\.agents\skills\check-code\scripts\check_all.ps1`
     - macOS / Linux / Git Bash: `bash .agents/skills/check-code/scripts/check_all.sh`
   - Nếu máy chưa cài Android SDK, chạy chế độ tĩnh trước: `.\.agents\skills\check-code\scripts\check_all.ps1 -StaticOnly`
4. **Cập nhật tiến độ** trong tệp này (`[ ]` → `[x]`) nếu hoàn thành hạng mục.
5. **Push nhánh & mở Pull Request vào `main`** (điền đầy đủ checklist trong `.github/PULL_REQUEST_TEMPLATE.md`).
6. **Kiểm tra GitHub Actions CI (`Android CI`)**:
   - Chỉ yêu cầu review & merge khi **toàn bộ job CI đều PASS** (`Static Code Checks`, `Build, Unit Tests & Lint`).
   - Sau khi hoàn thành từng mốc lớn, Duy tạo tag `v1.x.0` để kích hoạt **CD (`Android CD`)** tự động đóng gói APK & tạo GitHub Release.
