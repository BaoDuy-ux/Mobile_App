# Cấu trúc mã nguồn

Các đường dẫn dưới đây tính từ `app/src/main/java/com/example/agriculture_management/`.

## Phần dữ liệu trên điện thoại

```text
app/
  AgricultureApplication.kt     # Lớp Application khởi tạo ứng dụng
core/
  EntityId.kt                   # Value object định danh thực thể
  Outcome.kt                    # Kết quả Ok / Rejected cho tầng nghiệp vụ
  PasswordHasher.kt             # Băm và kiểm tra mật khẩu SHA-256 + salt ngẫu nhiên
data/
  local/
    database/
      FarmDatabase.kt           # Khai báo database Room (version 8, 15 bảng, MIGRATION_2_3 → MIGRATION_7_8, export schema tới app/schemas)
      FarmDatabaseProvider.kt   # Tạo và dùng chung database SQLite
    entity/
      LandPlotEntity.kt         # Bảng thửa đất: plots (có photoUri)
      FarmEntity.kt             # Bảng nông trại: farms
      UserEntity.kt             # Bảng người dùng: app_users (có phone, passwordHash)
      CropEntity.kt             # Bảng cây trồng: crops (có variety, growthDays, note, photoUri)
      PlantingEntity.kt         # Bảng vụ trồng: plantings
      ActivityEntity.kt         # Bảng hoạt động: activities (có photoUri)
      HarvestEntity.kt          # Bảng thu hoạch: harvests (có photoUri)
      StockLotEntity.kt         # Bảng lô hàng: stock_lots
      StockMovementEntity.kt    # Bảng biến động kho: stock_movements
      SaleEntity.kt             # Bảng bán hàng: sales
      SaleItemEntity.kt         # Bảng chi tiết bán hàng: sale_items
      ExpenseEntity.kt          # Bảng chi phí: expenses
      ReminderEntity.kt         # Bảng nhắc việc: reminders
      FieldSurveyEntity.kt      # Bảng khảo sát thửa đất: field_surveys (zones 9 khu, moistureZones, estimatedKg)
      SupplyMove.kt             # Bảng sổ kho vật tư: supply_moves (name, unit, milli, occurredAt)
    dao/
      LandPlotDao.kt            # Các truy vấn thửa đất (hoạt động & đã lưu trữ)
      FarmDao.kt                # Các truy vấn nông trại bằng Room
      UserDao.kt                # Các truy vấn người dùng & xác thực
      CropDao.kt                # Quản lý danh mục cây theo nông trại (hoạt động & đã ẩn)
      PlantingDao.kt            # Lưu vụ, quan sát vụ hiện tại/lịch sử và tính diện tích đã dùng
      ActivityDao.kt            # Truy vấn, sửa/xóa nhật ký chăm sóc
      HarvestAndInventoryDao.kt # Thu hoạch, tồn kho theo cây, lô hàng & FIFO/FEFO (bỏ lô hết hạn), truy vết nguồn gốc lô, kho vật tư supply_moves
      FinanceDao.kt             # Phiếu bán hàng, chi tiết bán, chi phí & hủy phiếu (VOID)
      ReminderDao.kt            # Nhắc việc theo nông trại, truy vấn đến hạn cho WorkManager
      ReportDao.kt              # Tổng hợp báo cáo doanh thu, chi phí, sản lượng theo cây/tháng
      FieldSurveyDao.kt         # Lưu/đọc/xóa khảo sát 9 khu vực của thửa đất
  repository/
    AuthRepository.kt           # Đăng ký, đăng nhập, đổi/đặt lại mật khẩu, sửa nông trại và phiên người dùng
    LandPlotRepository.kt       # Kiểm tra, lưu/đọc, lưu trữ & khôi phục thửa đất
    PlantingRepository.kt       # Quản lý cây trồng và vòng đời vụ trồng (PLANNED/ACTIVE/COMPLETED/CANCELLED) trong transaction
    FarmRecordStatus.kt         # Chuẩn hóa hằng số trạng thái ERD (POSTED/VOID/PENDING/DONE/CANCELLED)
    FarmBackupManager.kt        # Xuất/nhập sao lưu JSON 15 bảng (v8, đọc được bản sao lưu cũ) kèm SHA-256 checksum & kiểm tra schemaVersion trong 1 transaction
    FarmOperationsRepository.kt # Điều phối chăm sóc (có ảnh & chọn ngày), thu hoạch (có ảnh & hạn dùng), FIFO/FEFO bán hàng, hủy phiếu, điều chỉnh kho, nhắc việc & báo cáo
    FieldSurveyRepository.kt    # Khảo sát 9 khu vực thửa đất (điểm sức khỏe, độ ẩm, sản lượng ước tính)
    FarmWeather.kt              # Tiện ích thời tiết/tưới gắn với khảo sát thửa đất
domain/
  model/
    LandPlot.kt                 # Đối tượng thửa đất dùng trong nghiệp vụ
    Planting.kt                 # CreatePlanting, CropOption và PlantingSummary
feature/
  auth/
    AuthViewModel.kt            # Trạng thái phiên đăng nhập và thao tác tài khoản
  landplot/
    LandPlotViewModel.kt        # Nhận yêu cầu thửa đất/cây trồng/vụ trồng, gọi repository, cập nhật trạng thái
  operations/
    FarmOperationsViewModel.kt  # Điều phối hoạt động, thu hoạch, kho, bán hàng, chi phí, nhắc việc, báo cáo
platform/
  clock/
    AppClock.kt                 # Nguồn thời gian UTC epoch millis (SystemAppClock)
  file/
    CropImageStore.kt           # Sao chép và nén ảnh cây trồng (crop_images/), thửa đất (plot_images/) và nhật ký/thu hoạch (activity_images/) vào filesDir
  reminder/
    ReminderNotificationWorker.kt # Worker kiểm tra nhắc việc định kỳ và gửi thông báo (kèm cảnh báo lô sắp/đã hết hạn trong 3 ngày)
ui/
  FarmAnalytics.kt              # Hàm tính tiến độ vụ trồng, tăng trưởng theo kỳ, biểu đồ và định dạng ngày/lời chào tiếng Việt
  CropScreens.kt                # Màn hình và hộp thoại quản lý loại cây trồng độc lập với thửa đất
  FarmScreens.kt                # Trang chủ redesign, danh sách & chi tiết thửa đất, tìm kiếm & LocalPhotoPicker
  ActivityScreens.kt            # Ghi nhận (chọn ngày + ảnh + hạn dùng), Nhật ký, Báo cáo đa kỳ, Kho theo lô FIFO, Nhắc việc
  WarehouseTools.kt             # Kho vật tư (nhập/xuất supply_moves), mã QR nguồn gốc lô (ZXing) & badge cảnh báo hạn dùng
  SettingsScreens.kt            # Cài đặt, Sao lưu JSON, Hồ sơ cá nhân/nông trại, Xuất CSV/PDF
  WelcomeScreens.kt             # Splash, Onboarding, Đăng nhập/Đăng ký/Quên mật khẩu
  AddPlantingScreen.kt          # Thêm vụ trồng (ACTIVE / PLANNED)
  GreenFarmApp.kt               # Điều phối 20 màn hình và thanh điều hướng đáy 5 vị trí (FarmBottomNavBar)
  ScreenGallery.kt              # Xem trước (Preview) toàn bộ 20 màn hình trong Android Studio
```

`local` là dữ liệu trên thiết bị. `entity` mô tả bảng. `dao` chứa thao tác với bảng. `repository` xử lý dữ liệu và kiểm tra đầu vào. Các tệp khung mẫu (`feature/*Template.kt`, `data/local/demo/*`, `recovery/*`, `CompositionRoot`, ...) đã được dọn dẹp để tránh nhầm lẫn với mã sản phẩm thật.

## Điểm nối với giao diện

`ui/GreenFarmApp.kt` tạo `LandPlotViewModel` với `LandPlotRepository` và `FarmDatabaseProvider`. Khi lưu thửa đất:

```text
GreenFarmApp → LandPlotViewModel → LandPlotRepository → LandPlotDao → SQLite
```

Khi đọc, DAO trả `Flow`; ViewModel cập nhật `LandPlotUiState` để Compose nhận dữ liệu mới.

## Vụ trồng đã nối Room

`ui/AddPlantingScreen.kt` nhận thửa đất, danh mục cây và vụ trồng từ Room. Khi lưu:

```text
AddPlantingScreen → LandPlotViewModel → PlantingRepository → PlantingDao → SQLite
```

- Tạo danh mục 5 cây mặc định theo nông trại, không tạo trùng khi mở lại app.
- Chọn đúng ID thửa đất mới; không còn sửa `FarmState.lands` khi tạo vụ trồng.
- Diện tích nhập hỗ trợ 2 số thập phân, lưu bằng 1/100 m². Ngày lưu ISO `yyyy-MM-dd`.
- Repository kiểm tra cây/thửa đất tồn tại và cùng nông trại; ngày thu hoạch không trước ngày trồng; tổng diện tích chưa kết thúc không vượt diện tích đất.
- Vụ mới hỗ trợ trạng thái `ACTIVE` hoặc đặt lịch dự kiến `PLANNED`, có đầy đủ thao tác kích hoạt (`PLANNED → ACTIVE`), hoàn thành (`COMPLETED`) và hủy vụ (`CANCELLED` khi chưa có thu hoạch) trên giao diện chi tiết thửa đất.
- Kiểm tra diện tích và insert chạy cùng transaction; sửa diện tích đất cũng kiểm tra phần đã dành cho vụ trồng.
- Flow cập nhật danh sách và chi tiết thửa đất; chi tiết hiển thị riêng ngày và diện tích của từng vụ.
- ViewModel được lấy bằng `viewModel()` và Factory, có chặn lưu lặp, trạng thái đang lưu và bắt lỗi.

Schema hiện tại ở **version 8** (`MIGRATION_2_3` bổ sung cột xác thực & cây trồng, `MIGRATION_3_4` bổ sung `photoUri` cho `crops`, `MIGRATION_4_5` bổ sung `photoUri` cho `activities` và `harvests`, `MIGRATION_5_6` tạo `field_surveys`, `MIGRATION_6_7` bổ sung `moistureZones` & `irrigationMinutes`, `MIGRATION_7_8` tạo `supply_moves`; xuất đầy đủ schema `2.json` → `8.json` tại `app/schemas/`). Toàn bộ nghiệp vụ (Xác thực tài khoản, Thửa đất, Cây trồng, Vụ trồng, Nhật ký kèm ảnh & ngày tùy chỉnh, Thu hoạch kèm ảnh & hạn dùng, Kho theo lô FIFO/FEFO loại lô hết hạn, Kho vật tư nhập/xuất, QR truy xuất nguồn gốc lô, Cảnh báo hạn dùng qua UI & WorkManager, Bán hàng/Chi phí + Hủy phiếu, Nhắc việc + WorkManager, Báo cáo & phân tích tăng trưởng `FarmAnalytics`, Xuất CSV/PDF và Sao lưu/Khôi phục JSON 15 bảng có SHA-256 checksum, đọc được bản sao lưu schema cũ) đều đã nối trực tiếp với SQLite Room. `FarmState` chỉ còn giữ vai trò lưu tùy chọn giao diện nhẹ (công tắc thông báo, ngày sao lưu gần nhất) và làm dữ liệu fixture cho `@Preview` (`ScreenGallery`) / `ComposeFlowTest`.

Kiểm thử tự động: bộ **JVM Unit Tests** (Robolectric + Room in-memory) trong `app/src/test/` gồm `AuthAndPasswordUnitTest`, `LandPlotAndPlantingValidationTest`, `LandPlotAndPlantingRepositoryTest`, `FarmOperationsRepositoryTest`, `FarmOperationsLogicUnitTest`, `FarmOperationsStatusAndLogKindTest`, `FarmOperationsViewModelTest`, `FarmAnalyticsUnitTest`, `FarmStateUnitTest`, `FieldTerrainGeometryTest`, `ExampleUnitTest` kèm báo cáo coverage JaCoCo, và bộ **Android Instrumented Tests** trong `app/src/androidTest/` (`PlantingRepositoryTest`, `PlantingFlowTest`, `FarmOperationsInstrumentedTest`, `AuthAndOperationsIntegrationTest`, `ComposeFlowTest`, `FarmDatabaseMigrationTest` kiểm chứng `2→8` & `7→8`).

## Tên cũ và tên mới

| Tên cũ | Tên mới |
|---|---|
| Plot.kt | LandPlot.kt |
| PlotEntity.kt | LandPlotEntity.kt |
| PlotDao.kt | LandPlotDao.kt |
| PlotRepository.kt | LandPlotRepository.kt |
| PlotViewModel.kt | LandPlotViewModel.kt |
| AppDatabase.kt | FarmDatabase.kt |
| DatabaseProvider.kt | FarmDatabaseProvider.kt |
| FarmEntityDao.kt | FarmDao.kt trong local/dao |
| FarmDao.kt (mã mẫu) | DemoFarmDao.kt (đã dọn ở S1-04) |
| FarmRecord.kt | DemoFarmRecord.kt (đã dọn ở S1-04) |
| AgricultureEntities.kt | Tách thành từng file Entity |
| data/room | data/local/database và data/local/entity |
| data/dao (các DAO Room) | data/local/dao |
| `data/local/FarmFullDataLayer.kt` | Đã tách thành 5 DAO trong `data/local/dao/*` + `FarmRecordStatus`, `FarmBackupManager`, `FarmOperationsRepository` trong `data/repository/*` |
| `feature/farm/PlotViewModel.kt` | `feature/landplot/LandPlotViewModel.kt` |

Tên bảng, cột và tên file SQLite `nong_san_xanh.db` tuân thủ đúng thiết kế trong `docs/design/`. Tài liệu thiết kế cũ có thể còn dùng thuật ngữ `Plot`; thuật ngữ đó tương ứng với `LandPlot` trong mã mới.
