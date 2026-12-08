# Báo cáo bổ sung 5 nhóm tính năng & tiện ích người dùng

**Ngày lập:** 08/12/2026  
**Nhánh làm việc:** `fix/s1-03-s1-04-cleanup`

---

## 1. Chi tiết các tính năng đã hoàn thiện

### 1.1. Sửa / Xóa Nhắc việc & Nhật ký chăm sóc trên UI
- **DAO & Repository (`FarmFullDataLayer.kt`):**
  - `ActivityDao`: bổ sung `findById(activityId)` và `updateActivity(...)` bên cạnh `deleteById(activityId)`.
  - `ReminderDao`: bổ sung `findById(reminderId)` và `updateReminder(...)` bên cạnh `deleteById(reminderId)`.
  - `FarmOperationsRepository`: bổ sung `updateCareActivity`, `deleteCareActivity` (chặn sửa/xóa trực tiếp nhật ký thu hoạch tự động `HARVEST`), `updateReminder`, `deleteReminder`.
- **ViewModel & UI (`FarmOperationsViewModel.kt`, `FarmState.kt`, `ActivityScreens.kt`):**
  - Mở rộng `FarmLog` (`sourceId`, `activityType`, `activityNote`, `activityPerformedAt`, `canEditCare`) trong `buildRoomLogs` và `BindFarmStateToRoom`.
  - `LogCard` & `LogsScreen`: thêm nút **Sửa** và **Xóa** (kèm dialog chỉnh sửa loại công việc, nội dung, ngày thực hiện, ghi chú và dialog xác nhận xóa) cho các nhật ký chăm sóc.
  - `RemindersScreen`: thêm nút **Sửa** (tái sử dụng dialog nhắc việc với tiêu đề, phạm vi thửa đất, ngày hẹn sẵn có) và **Xóa** (có dialog xác nhận) trên từng thẻ nhắc việc.

### 1.2. Xem & Khôi phục Thửa đất / Cây trồng đã lưu trữ
- **DAO & Repository:**
  - `LandPlotDao.kt` & `LandPlotRepository.kt`: thêm `observeArchivedPlots(farmId)`, `findAnyById(plotId)`, `unarchive(plotId, updatedAt)`, và `restorePlot(plotId)`.
  - `CropDao.kt` & `PlantingRepository.kt`: thêm `observeArchivedCrops(farmId)`, `findAnyById(id)`, `findActiveByName(farmId, name)`, `unarchive(cropId, updatedAt)`, và `restoreCrop(farmId, cropId)` (kiểm tra trùng tên đang hoạt động trong transaction).
- **ViewModel & UI (`LandPlotViewModel.kt`, `FarmScreens.kt`, `CropScreens.kt`, `GreenFarmApp.kt`):**
  - `LandPlotUiState` đồng bộ `archivedPlots` và `archivedCrops`, kèm `restorePlot` và `restoreCrop`.
  - `LandListScreen`: thêm tab **Đã ẩn** hiển thị danh sách thửa đất đã lưu trữ và nút **Khôi phục**.
  - `CropsScreen`: thêm tab **Đang dùng / Đã ẩn** hiển thị danh sách cây trồng bị ẩn và nút **Khôi phục**.

### 1.3. Vụ trồng dự kiến (`PLANNED → ACTIVE`)
- **Model, DAO & Repository (`Planting.kt`, `PlantingDao.kt`, `PlantingRepository.kt`):**
  - Thêm `status: String = "ACTIVE"` vào `CreatePlanting`, chuẩn hóa kiểm tra `ACTIVE` / `PLANNED` trong `normalizeCreateStatus` và `validateCreateInput`.
  - Thêm `PlantingDao.activate(plantingId, status, updatedAt)` và `PlantingRepository.activatePlanting(farmId, plantingId)` trong transaction.
- **ViewModel & UI (`LandPlotViewModel.kt`, `AddPlantingScreen.kt`, `FarmScreens.kt`, `GreenFarmApp.kt`):**
  - `AddPlantingScreen`: bổ sung công tắc **Đặt lịch dự kiến** (tự gợi ý bật nếu chọn ngày trồng sau ngày hôm nay), giữ chỗ diện tích đất trước khi trồng.
  - `LandDetailScreen`: hiển thị nhãn `Dự kiến` (màu tím `Violet`) và nút **Kích hoạt vụ** (kèm dialog xác nhận) cho các vụ ở trạng thái `PLANNED`.

### 1.4. Chỉnh sửa thông tin Nông trại (`FarmEntity`)
- **DAO, Repository & ViewModel (`FarmDao.kt`, `AuthRepository.kt`, `AuthViewModel.kt`):**
  - Thêm `@Update suspend fun update(farm: FarmEntity)` vào `FarmDao`.
  - Thêm `AuthRepository.updateFarm(farmId, name, address)` (validate tên không rỗng) và `AuthViewModel.updateFarm(name, address, onSuccess)`.
- **UI (`SettingsScreens.kt`, `GreenFarmApp.kt`):**
  - `ProfileScreen`: thêm mục **Thông tin nông trại** hiển thị tên và địa chỉ nông trại kèm dialog chỉnh sửa nối trực tiếp tới `AuthViewModel`.

### 1.5. Chụp ảnh trực tiếp & Lưu trữ cục bộ cho Thửa đất (`AddLandScreen`)
- **Storage (`file_paths.xml`, `CropImageStore.kt`):**
  - Thêm `plot_images/` vào `file_paths.xml` và mở rộng `CropImageStore.persistImageFromUri` hỗ trợ tham số `targetDirName` (`plot_images`) và `filePrefix` (`plot`).
- **UI tái sử dụng chung (`FarmScreens.kt`, `CropScreens.kt`):**
  - Trích thành phần dùng chung `LocalPhotoPicker` hỗ trợ cả chọn từ **Thư viện**, **Chụp ảnh** camera qua `FileProvider`, thu nhỏ/nén JPEG lưu vào `filesDir`, và tái sử dụng cho cả `AddLandScreen` (`plot_images`) lẫn `CropFormDialog` (`crop_images`).

---

## 2. Kết quả kiểm tra (`check-code` với JDK 21 JBR)

| Hạng mục | Kết quả | Chi tiết |
|---|---|---|
| Static Checks (`check_all.ps1`) | **PASS** | `PASS=6 \| WARN=1 \| FAIL=0` (1 WARN regex có sẵn trên `PlantingRepository.kt`) |
| Compile (`main` + `unitTest` + `androidTest`) | **PASS** | Biên dịch sạch cả 3 target (`:app:compileDebugKotlin`, `:app:compileDebugUnitTestKotlin`, `:app:compileDebugAndroidTestKotlin`) |
| JVM Unit Tests (`:app:testDebugUnitTest`) | **PASS (22/22)** | 5 suite (`AuthAndPasswordUnitTest` 2, `LandPlotAndPlantingValidationTest` 10, `ExampleUnitTest` 1, `FarmOperationsLogicUnitTest` 6, `FarmOperationsStatusAndLogKindTest` 3), 0 fail, 0 skip |
| Android Lint (`:app:lintDebug`) | **PASS** | Không lỗi |
| Debug APK (`:app:assembleDebug`) | **PASS** | Đóng gói Debug APK thành công |
| Android Instrumented Tests (`AuthAndOperationsIntegrationTest`) | **Đã biên dịch** | Đã bổ sung test `editDeleteCareAndReminder_restoreArchived_plannedActivation_andUpdateFarm`; chưa chạy `connectedDebugAndroidTest` trên emulator/thiết bị thật trong phiên này |
