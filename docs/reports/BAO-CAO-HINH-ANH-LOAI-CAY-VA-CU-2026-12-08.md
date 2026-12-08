# Báo cáo hoàn thiện Giai đoạn 1: Hình ảnh cho Loại cây / Củ (`Room v4`)

**Ngày lập:** 08/12/2026  
**Nhánh làm việc:** `fix/s1-03-s1-04-cleanup`  
**Tài liệu kế hoạch:** `plan_crop_image_and_next_steps.md` (Giai đoạn 1)

---

## 1. Chi tiết các hạng mục đã triển khai

### 1.1. Lưu trữ ảnh nội bộ an toàn & Hỗ trợ Camera / Thư viện
- **`app/src/main/res/xml/file_paths.xml` & `AndroidManifest.xml`:**
  - Khai báo `androidx.core.content.FileProvider` (`${applicationId}.fileprovider`) và cấu hình đường dẫn `crop_images/` (`files-path`) và `camera_captures/` (`cache-path`).
- **`platform/file/CropImageStore.kt`:**
  - `createTempCaptureUri(context)`: tạo URI an toàn cho `ActivityResultContracts.TakePicture()`.
  - `persistImageFromUri(context, sourceUri, cleanupCacheUri)`: giải mã, thu nhỏ tối đa 1024px và nén JPEG (85%) vào `context.filesDir/crop_images/crop_<uuid>.jpg` trên `Dispatchers.IO` (tránh mất ảnh khi xóa ảnh gốc trong thư viện).

### 1.2. Nâng cấp Database Room (`v3 → v4`) & Repository
- **`CropEntity.kt` & `Planting.kt` (`CropOption`):** Bổ sung `photoUri: String? = null`.
- **`CropDao.kt`:** Cập nhật `observeCrops(farmId)` trả về `photoUri`.
- **`FarmDatabase.kt` & `FarmDatabaseProvider.kt`:** Tăng `version = 4`, thêm `MIGRATION_3_4` (`ALTER TABLE crops ADD COLUMN photoUri TEXT`), đăng ký migration vào `Room.databaseBuilder` và xuất schema `app/schemas/.../FarmDatabase/4.json`.
- **`PlantingRepository.kt` & `LandPlotViewModel.kt`:**
  - Cập nhật `createCrop(..., photoUri, requirePhoto = true)` và `updateCrop(..., photoUri)`.
  - 5 cây gợi ý mặc định giữ `photoUri = null` (hiển thị icon mặc định), còn khi người dùng **thêm cây mới**, bắt buộc phải có `photoUri`.
- **`FarmFullDataLayer.kt`:**
  - Bổ sung `cropPhotoUri` vào `CropInventoryBalanceRow` (`observeInventoryByCrop`).
  - Cập nhật `exportFullBackupJson()` và `restoreFromBackupJson()` (version 4) bao gồm `"photoUri"` của bảng `crops`.

### 1.3. Giao diện & Hiển thị đồng bộ trên toàn ứng dụng
- **`FarmScreens.kt`:** Trích helper dùng chung `UriPhoto` cho cả `LandImage` và `CropThumbnail` (không trùng lặp logic decode ảnh); cập nhật `LandDetailScreen` hiển thị `CropThumbnail` trên từng thẻ vụ trồng.
- **`CropScreens.kt` (`CropsScreen`, `CropFormDialog`):**
  - Thêm khung xem trước ảnh cây/củ ngay trên đầu dialog, có 2 nút **Thư viện** và **Chụp ảnh**.
  - Bắt buộc chọn/chụp ảnh khi thêm loại cây/củ mới và hiển thị lỗi rõ ràng nếu bỏ trống.
- **`AddPlantingScreen.kt`, `ActivityScreens.kt`, `GreenFarmApp.kt`, `ScreenGallery.kt`:**
  - Hiển thị `CropThumbnail` khi chọn cây ở `AddPlantingScreen`, `RecordScreen`, `InventoryScreen` (cả danh mục nông sản và tab `Theo lô`), và đồng bộ `onQuickAddCrop` tạo cây kèm ảnh ngay trong luồng thêm vụ trồng.

---

## 2. Kết quả kiểm tra (`check-code` với JDK 21 JBR)

| Hạng mục | Kết quả | Chi tiết |
|---|---|---|
| Static Checks (`check_all.ps1`) | **PASS** | 1 WARN regex có sẵn trên `PlantingRepository.kt` |
| Compile (`main` + `unitTest` + `androidTest`) | **PASS** | Biên dịch sạch cả 3 target và xuất Room schema v4 (`4.json`) |
| JVM Unit Tests (`:app:testDebugUnitTest`) | **PASS (21/21)** | Thêm `validateCropInput_requiresPhotoWhenEnforced` trong `LandPlotAndPlantingValidationTest.kt` (9 test); 0 fail, 0 skip |
| Android Lint (`:app:lintDebug`) | **PASS** | Không lỗi |
| Debug APK (`:app:assembleDebug`) | **PASS** | Đóng gói Debug APK thành công |
| Android Instrumented Tests | **Đã biên dịch** | Đã cập nhật `AuthAndOperationsIntegrationTest.kt` kiểm tra từ chối tạo cây thiếu ảnh và bảo toàn `photoUri` qua kho/DAO/backup; chưa chạy `connectedDebugAndroidTest` trên thiết bị thật trong phiên này |
