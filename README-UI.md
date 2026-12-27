# Nông Sản Xanh — Kotlin / Jetpack Compose

Ứng dụng Android quản lý nông trại offline-first bằng **Kotlin 2.0.21 · Jetpack Compose · SQLite Room (v8, 15 bảng) · WorkManager**, phát triển từ bộ giao diện tham chiếu cập nhật trong `ui-review/`. Mã giao diện nằm trong `app/src/main/java/com/example/agriculture_management/ui`.

## Cấu hình & Chạy trong Android Studio

1. Mở thư mục gốc của repo, đợi Gradle Sync hoàn tất (`minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, `JDK 21`).
2. Chọn máy ảo hoặc điện thoại Android **8.0 (API 26) trở lên**.
3. Chạy cấu hình **app** (phiên bản hiện tại: `v1.4.0`, `Room v8`).
4. Đăng ký tài khoản mới hoặc đăng nhập (dữ liệu lưu cục bộ bảo mật bằng SHA-256 + salt và cô lập theo từng nông trại trong Room).

Để xem nhanh toàn bộ 20 màn hình tham chiếu trong Android Studio, mở `ui/ScreenGallery.kt`, chọn **Split/Design** rồi **Build & Refresh** (`FarmScreenPreviewProvider` sử dụng fixture preview riêng kèm `FarmBottomNavBar` trên các tab chính; ảnh chụp đối chiếu nằm trong `ui-review/00-Splash.png` → `19-Record.png`).

## Danh sách màn hình & đường dẫn thao tác

| Màn hình | Chức năng chính | Cách mở |
|---|---|---|
| Splash & Onboarding | Giới thiệu ứng dụng | Khởi động lần đầu |
| Đăng nhập / Đăng ký / Quên mật khẩu | Xác thực cục bộ bằng Email hoặc SĐT (`AuthRepository`) | Bỏ qua / Hoàn thành giới thiệu |
| Trang chủ (`HomeScreen`) | KPI sản lượng/doanh thu/tăng trưởng thật từ Room (`FarmAnalytics`), tiến độ vụ, nhắc việc & lối tắt | Thanh điều hướng 5 nút (tab 1) |
| Thửa đất (`LandListScreen`) | Tìm kiếm thửa đất/cây trồng, lọc trạng thái, bản đồ tổng quan & tab **Đã ẩn** (khôi phục) | Thanh điều hướng 5 nút (tab 2) |
| Chi tiết thửa đất (`LandDetailScreen`) | Vụ trồng hiện tại (`PLANNED`/`ACTIVE`), lịch sử vụ, nhật ký & chi phí theo `plotId` | Chọn một thửa đất |
| Thêm / Sửa thửa đất (`AddLandScreen`) | Nhập thông tin, chọn ảnh thư viện hoặc chụp ảnh camera lưu nội bộ (`plot_images/`) | Thửa đất → Thêm / Chi tiết → Sửa |
| Quản lý cây trồng (`CropsScreen`) | Thêm/sửa/ẩn/khôi phục loại cây trồng kèm ảnh chụp/thư viện (`crop_images/`) | Trang chủ / Ghi nhanh / Thêm |
| Thêm vụ trồng (`AddPlantingScreen`) | Chọn thửa đất, cây trồng (có thêm cây nhanh), diện tích, ngày & đặt lịch dự kiến `PLANNED` | Banner / Chi tiết / Ghi nhanh |
| Ghi nhanh (`QuickActionScreen` & `RecordScreen`) | Thu hoạch (có thể nhập hạn dùng `dd/MM/yyyy`), Bán hàng FIFO/FEFO (bỏ qua lô hết hạn, tổng tiền + khách hàng), Chi phí, Chăm sóc kèm ngày tùy chỉnh & ảnh (`activity_images/`) | Nút tròn `+` giữa đáy / Ghi nhanh |
| Nhật ký (`LogsScreen`) | Nhật ký hợp nhất từ Room (hỗ trợ xem ảnh đính kèm), lọc theo loại & tháng, sửa/xóa chăm sóc, hủy phiếu bán/chi phí | Lối tắt / Chi tiết |
| Báo cáo (`ReportScreen`) | Lọc kỳ động, so sánh tăng trưởng kỳ trước (`FarmAnalytics`), lợi nhuận ròng, biểu đồ cột & tròn | Thanh điều hướng 5 nút (tab 4) |
| Kho nông sản (`InventoryScreen` & `WarehouseTools`) | Tồn kho theo nông sản, tab **Theo lô (`StockLot`)** kèm mã **QR nguồn gốc** (ZXing), cảnh báo lô sắp/đã hết hạn, nhập tồn đầu kỳ, điều chỉnh kho và hộp thoại **Kho vật tư** (nhập/xuất `supply_moves`) | Trang chủ / Ghi nhanh |
| Nhắc việc (`RemindersScreen`) | Tạo/sửa/xóa/hoàn thành nhắc việc theo ngày chọn, xin quyền `POST_NOTIFICATIONS`, chạy định kỳ bằng WorkManager (kèm thông báo lô sắp/đã hết hạn trong 3 ngày) | Chuông Trang chủ / Ghi nhanh |
| Cài đặt (`SettingsScreen`) | Bật/tắt & hủy lập lịch WorkManager, hiển thị phiên bản thực, khôi phục bản sao lưu | Biểu tượng cài đặt |
| Sao lưu (`BackupScreen`) | Sao lưu theo nông trại, xuất/nhập JSON có kiểm tra phiên bản và checksum. Tài khoản và mật khẩu không nằm trong tệp. | Cài đặt → Sao lưu dữ liệu |
| Hồ sơ (`ProfileScreen`) | Sửa hồ sơ cá nhân, sửa tên/địa chỉ nông trại, đổi mật khẩu (ẩn ký tự), đăng xuất & lối tắt quản trị | Thanh điều hướng 5 nút (tab 5) |
| Thêm (`MoreScreen`) | Quản lý cây trồng, xuất nhật ký CSV (UTF-8, chống CSV injection) & PDF từ Room, chia sẻ | Nút Thêm |

## Kiểm thử & CI/CD

```powershell
# Kiểm tra toàn diện (Static checks + Compile + Unit Tests + Lint + Debug APK)
.\.agents\skills\check-code\scripts\check_all.ps1

# Báo cáo độ phủ code JaCoCo
.\gradlew.bat :app:testDebugUnitTest :app:jacocoTestReport

# Chạy Android Instrumented Tests (yêu cầu Emulator / thiết bị kết nối adb)
.\gradlew.bat :app:connectedDebugAndroidTest
```

- **GitHub Actions CI (`.github/workflows/android-ci.yml`):** tự động chạy Static Checks, biên dịch 3 target (`main`, `test`, `androidTest`), JVM Unit Tests + JaCoCo Coverage, Android Lint, Debug APK và kiểm tra Release build trên mỗi PR/push.
- **Android Instrumented Tests (`.github/workflows/android-instrumented-tests.yml`):** chạy toàn bộ Room & Compose UI tests trên Emulator khi gắn nhãn `run-emulator-tests` vào PR, chạy thủ công hoặc lịch hàng tuần.
- **GitHub Actions CD (`.github/workflows/android-cd.yml`):** tự động đóng gói APK/AAB kèm `SHA256SUMS.txt` và phát hành GitHub Release khi tạo tag `v*.*.*`.

## Sao lưu và chuyển dữ liệu giữa thiết bị

- Sau khi cập nhật, tạo lại bản sao lưu cục bộ cho từng nông trại. Nút khôi phục cục bộ chỉ dùng tệp của nông trại đang mở.
- Để chuyển thiết bị, xuất JSON, tạo hoặc đăng nhập tài khoản trên máy mới, chọn nông trại đích và xác nhận nhập tệp. Ứng dụng cập nhật những bản ghi trùng mã và giữ những bản ghi khác. Khi chuyển máy, cây trồng trùng tên được nối với mã cây ở máy đích.
- Chỉ nhập tệp của một nông trại có checksum. Tệp cũ chứa nhiều nông trại không thể nhập trực tiếp. Hãy giữ tệp cũ và xuất riêng từ từng tài khoản trên máy gốc khi còn dữ liệu.
- JSON chưa mã hóa. Chỉ lưu ở nơi riêng tư và chỉ nhập tệp đáng tin cậy. Checksum giúp phát hiện tệp hỏng. Tệp chứa đường dẫn ảnh, không kèm nội dung ảnh.
