# Báo cáo hoàn thiện S1-03 & S1-04 — Nông Sản Xanh (`Mobile_App`)

**Ngày lập:** 08/12/2026  
**Nhánh làm việc:** `fix/s1-03-s1-04-cleanup` (tách từ `main` tại commit `13eeec6`)  
**Hạng mục theo `docs/TIEN-DO-VA-PHAN-CONG.md`:** `S1-03` và `S1-04`

---

## 1. Tóm tắt kết quả

Đã hoàn thiện đầy đủ **S1-03** và **S1-04** theo đúng quy trình Git (tạo nhánh riêng từ `main`), chạy kiểm tra theo skill `check-code`, cập nhật tài liệu kiến trúc/tiến độ và xác minh biên dịch, Unit Test, Android Lint và Debug APK thành công.

| Hạng mục | Trạng thái | Tóm tắt thực hiện |
|---|---|---|
| **S1-03** | Hoàn thành `[x]` | Bỏ khối `database.withTransaction` lồng thừa trong `LandPlotRepository.updatePlot`; cấu hình `ksp { arg("room.schemaLocation", "$projectDir/schemas") }` và xuất `2.json`; chuyển `androidx.work:work-runtime-ktx:2.10.0` vào `gradle/libs.versions.toml` |
| **S1-04** | Hoàn thành `[x]` | Xóa 39 tệp placeholder/mẫu không sử dụng trong `app/src/main` cùng 25 thư mục rỗng; thay `FarmRepositoryTemplateTest.kt` bằng `LandPlotAndPlantingValidationTest.kt`; cập nhật `docs/PROJECT-STRUCTURE.md` và `docs/TIEN-DO-VA-PHAN-CONG.md` |

---

## 2. Chi tiết thay đổi cho S1-03

### 2.1. Sửa nested `database.withTransaction` trong `LandPlotRepository.kt`
- **Tệp:** `app/src/main/java/com/example/agriculture_management/data/repository/LandPlotRepository.kt`
- **Vấn đề trước đó:** Hàm `updatePlot(plot: LandPlot)` lồng hai khối `database.withTransaction` giống hệt nhau, lặp lại truy vấn `dao.findById(plot.id)`, kiểm tra `farmId` và truy vấn `database.plantingDao().occupiedArea(plot.id)`.
- **Thay đổi:**
  - Gộp hai khối lồng nhau thành **một khối `database.withTransaction` duy nhất** với logic kiểm tra và gọi `dao.update(...)` giữ nguyên hành vi như cũ.
  - Trích `LandPlotRepository.validatePlotInput(name, areaM2)` dùng chung cho cả `createPlot` và `updatePlot` để bỏ trùng lặp kiểm tra đầu vào.
  - Cảnh báo kỹ thuật cũ trên `LandPlotRepository.kt` trong script `check_all.ps1` đã được loại bỏ hoàn toàn.

### 2.2. Quản lý `work-runtime-ktx` qua Version Catalog & cấu hình Room Schema Location
- **Tệp:** `gradle/libs.versions.toml`
  - Thêm phiên bản `work = "2.10.0"` trong `[versions]`.
  - Thêm thư viện `androidx-work-runtime-ktx = { group = "androidx.work", name = "work-runtime-ktx", version.ref = "work" }` trong `[libraries]`.
- **Tệp:** `app/build.gradle.kts`
  - Đổi `implementation("androidx.work:work-runtime-ktx:2.10.0")` thành `implementation(libs.androidx.work.runtime.ktx)`.
  - Bổ sung khối cấu hình KSP cho Room (khớp `exportSchema = true` trong `FarmDatabase.kt`):
    ```kotlin
    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
    ```
- **Kết quả sinh schema:** KSP đã xuất thành công schema Room tại `app/schemas/com.example.agriculture_management.data.local.database.FarmDatabase/2.json`.

---

## 3. Chi tiết thay đổi cho S1-04

### 3.1. Giữ lại các thành phần đang được ứng dụng thật sử dụng
Kiểm tra toàn bộ tham chiếu `import` trước khi xóa xác nhận những tệp sau **đang được mã nguồn thật sử dụng** nên được giữ nguyên:
- `core/EntityId.kt`, `core/Outcome.kt` (đang dùng trong `FarmFullDataLayer.kt`, `FarmOperationsViewModel.kt`).
- `platform/clock/AppClock.kt` (`AppClock`, `SystemAppClock` — đang dùng trong `LandPlotRepository`, `PlantingRepository`, `FarmFullDataLayer`, `GreenFarmApp`, các file test Android).
- `platform/reminder/ReminderNotificationWorker.kt` (WorkManager thông báo thật).
- `domain/model/LandPlot.kt`, `domain/model/Planting.kt`.
- `ui/FarmState.kt` (vẫn đang phục vụ các màn hình chưa chuyển hết sang Room ở Sprint 2–3).

### 3.2. Dọn bỏ nhóm tệp placeholder/rỗng không có tham chiếu (20 tệp)
- **8 tệp `feature/*Template.kt`:**
  - `feature/activity/ActivityFeatureTemplate.kt`
  - `feature/backup/BackupFeatureTemplate.kt`
  - `feature/cash/CashFeatureTemplate.kt`
  - `feature/cycle/CycleFeatureTemplate.kt`
  - `feature/report/ReportFeatureTemplate.kt`
  - `feature/settings/SettingsFeatureTemplate.kt`
  - `feature/stock/StockFeatureTemplate.kt`
  - `feature/task/TaskFeatureTemplate.kt`
- **7 tệp đánh dấu vùng package (`*/Region.kt`):**
  - `app/Region.kt`, `core/Region.kt`, `data/Region.kt`, `domain/Region.kt`, `feature/Region.kt`, `platform/Region.kt`, `recovery/Region.kt`.
- **5 tệp placeholder khác không có caller:**
  - `app/AppNavigation.kt`
  - `data/migration/SchemaMigration.kt`
  - `data/snapshot/DbSnapshot.kt`
  - `platform/reminder/ReminderScheduler.kt`
  - `platform/share/ShareGateway.kt`

### 3.3. Dọn bỏ chuỗi mã mẫu In-Memory / Demo / Recovery (19 tệp + 1 test mẫu)
Trước khi dọn, `AgricultureApplication.kt` khởi tạo `CompositionRoot.create(this)` với các lớp giả lập trong RAM (`InMemoryFarmDao`, `InMemoryAppFileStore`, `RecoveryJournal`, `DummyChecksum`), nhưng không có màn hình hay tính năng thật nào đọc `AgricultureApplication.graph`.
- **Chỉnh sửa `app/AgricultureApplication.kt`:** Giữ lớp `Application` sạch sẽ cho ứng dụng thật (`class AgricultureApplication : Application()`), bỏ thuộc tính `graph: CompositionRoot`.
- **Xóa các tệp mẫu không dùng:**
  - `app/CompositionRoot.kt`
  - `core/Validation.kt` (chỉ được `FarmPolicy.kt` sử dụng)
  - `data/local/demo/DemoFarmDao.kt`, `data/local/demo/DemoFarmRecord.kt`
  - `data/repository/FarmRepository.kt`
  - `domain/command/CreateFarm.kt`, `domain/model/Farm.kt`, `domain/policy/FarmPolicy.kt`, `domain/port/FarmPort.kt`, `domain/query/FarmQueries.kt`
  - `feature/farm/FarmUiState.kt`, `feature/farm/FarmViewModel.kt`
  - `platform/crypto/Checksum.kt`, `platform/file/AppFileStore.kt`
  - `recovery/backup/BackupJob.kt`, `recovery/generation/BackupGeneration.kt`, `recovery/journal/RecoveryJournal.kt`, `recovery/restore/RestoreJob.kt`, `recovery/session/RecoverySession.kt`
- Dọn sạch **25 thư mục rỗng** phát sinh sau khi xóa các tệp trên.

### 3.4. Thay thế `FarmRepositoryTemplateTest.kt` bằng Unit Test nghiệp vụ thật
- Xóa `app/src/test/java/com/example/agriculture_management/data/repository/FarmRepositoryTemplateTest.kt`.
- Tách hàm kiểm tra đầu vào `PlantingRepository.validateCreateInput(input)` (giữ nguyên 100% logic và thông báo lỗi của `PlantingRepository.create()`).
- Tạo `app/src/test/java/com/example/agriculture_management/data/repository/LandPlotAndPlantingValidationTest.kt` với **6 test cases JVM** kiểm tra:
  - Tên thửa đất rỗng / toàn khoảng trắng (`validatePlotInput`).
  - Diện tích thửa đất `<= 0`.
  - Đầu vào thửa đất hợp lệ.
  - Diện tích vụ trồng `<= 0` (`validateCreateInput`).
  - Ngày trồng/thu hoạch sai định dạng (`2026-02-30`) và ngày thu hoạch trước ngày trồng.
  - Phân tích ngày trồng và ngày thu hoạch hợp lệ sang `LocalDate`.

### 3.5. Cập nhật tài liệu
- `docs/PROJECT-STRUCTURE.md`: Cập nhật sơ đồ mã nguồn phản ánh cấu trúc thực tế sau khi dọn mã khung mẫu và bổ sung các tệp Room/Operations hiện hữu.
- `docs/TIEN-DO-VA-PHAN-CONG.md`: Đánh dấu hoàn thành `[x]` cho `S1-03`, `S1-04` và cập nhật tiến độ phân hệ `Quản lý Thửa đất (LandPlot)` lên `85%`.

---

## 4. Kết quả kiểm tra (`check-code` & Gradle CI Mirror)

Chạy đầy đủ bộ kiểm tra `.\.agents\skills\check-code\scripts\check_all.ps1` (với `JAVA_HOME = C:\Program Files\Android\Android Studio\jbr` — JDK 21, do JDK 24 mặc định trên máy gặp lỗi `Type T not present` của Gradle 8.13 khi tạo task `:app:testDebugUnitTest`):

| Hạng mục | Kết quả | Chi tiết |
|---|---|---|
| Git & Branch | **PASS** | Nhánh `fix/s1-03-s1-04-cleanup` |
| Static Checks (`check_all.ps1`) | **PASS** (1 nhóm WARN kỹ thuật có sẵn) | Không có conflict markers, không lộ secret/keystore, không lỗi compile pitfall. 2 WARN tồn tại từ trước ở `PlantingRepository.kt` (regex phát hiện 2 hàm `withTransaction` độc lập nằm gần nhau) và `ActivityScreens.kt` (`totalAmountVnd = 0L`, thuộc `S2-03`) |
| Compile (`main` + `unitTest` + `androidTest`) | **PASS** | `:app:compileDebugKotlin`, `:app:compileDebugUnitTestKotlin`, `:app:compileDebugAndroidTestKotlin` |
| Unit Tests (`:app:testDebugUnitTest`) | **PASS** (10/10 tests) | `LandPlotAndPlantingValidationTest` (6/6), `FarmOperationsStatusAndLogKindTest` (3/3), `ExampleUnitTest` (1/1) — 0 failures, 0 errors, 0 skipped |
| Android Lint (`:app:lintDebug`) | **PASS** | Không có lỗi chặn build |
| Debug APK (`:app:assembleDebug`) | **PASS** | Đóng gói Debug APK thành công |
| Domain & Compose Code Review | **PASS** | Logic `updatePlot` giữ nguyên giao dịch đơn; các thành phần core/platform/model đang dùng thật được bảo toàn |
| GitHub CI/CD Status | **PENDING** | Chưa push nhánh `fix/s1-03-s1-04-cleanup` và tạo PR lên GitHub |

**Tổng kết script `check_all.ps1`:** `PASS=10 | WARN=1 | FAIL=0` — **ĐẠT — Sẵn sàng commit, push nhánh và mở Pull Request vào `main`.**
