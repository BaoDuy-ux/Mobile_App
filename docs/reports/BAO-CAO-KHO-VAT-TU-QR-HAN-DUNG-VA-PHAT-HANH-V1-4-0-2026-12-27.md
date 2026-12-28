# Báo cáo hoàn thiện Kho vật tư – QR nguồn gốc – Hạn dùng & Phát hành `v1.4.0` (Room v8)

**Ngày lập:** 27/12/2026  
**Nhánh làm việc:** `feat/release-v1.4.0-room-v8-docs`  
**Hạng mục theo `docs/TIEN-DO-VA-PHAN-CONG.md`:** `S4-05` (phát hành `v1.4.0`), tổng kết PR #17 (`feature/warehouse-qr-expiry`)

---

## 1. Phạm vi phát hành `v1.4.0`

### 1.1. Tính năng mới từ PR #17 (`feature/warehouse-qr-expiry`)

- **Room v8 – bảng `supply_moves`:** thêm `SupplyMove` (`id`, `farmId`, `name`, `unit`, `milli`, `occurredAt`) và `MIGRATION_7_8`; đăng ký migration trong `FarmDatabaseProvider`.
- **Kho vật tư (`ui/WarehouseTools.kt`):**
  - Nút **Kho vật tư • Nhập và xuất** trong màn hình Kho nông sản.
  - Hộp thoại nhập/xuất vật tư (`SupplyDialog`): kiểm tra tên/đơn vị/số lượng dương (tối đa 3 số lẻ), chặn xuất quá tồn trong `database.withTransaction`, hiển thị tồn theo `(name, unit)` và lịch sử giao dịch.
- **QR nguồn gốc lô (`OriginButton`, ZXing `core:3.5.3`):** tạo mã QR cho từng lô trong tab **Theo lô** gồm nông trại, cây trồng + mã lô, thửa đất, ngày gieo, số lần chăm sóc, ngày thu hoạch, ngày nhập kho, hạn dùng.
- **Hạn dùng & cảnh báo:**
  - `RecordScreen` bổ sung ô **Hạn dùng (dd/MM/yyyy, tùy chọn)** khi thu hoạch; repository từ chối hạn dùng sai định dạng hoặc trước ngày thu hoạch.
  - `ExpiryBadge` cảnh báo lô còn ≤ 3 ngày / hết hạn hôm nay / đã hết hạn.
  - `ReminderNotificationWorker` gửi thông báo nhắc kiểm tra kho (tối đa 1 lần/ngày/nông trại) khi có lô sắp hoặc đã hết hạn.
- **Bán hàng an toàn theo hạn dùng:** `findAvailableLotsFifo` loại lô đã hết hạn so với ngày bán và ưu tiên lô hết hạn sớm nhất (FIFO/FEFO).
- **Sao lưu v8:** `FarmBackupManager` xuất/nhập thêm bảng `supply_moves`, `SUPPORTED_SCHEMA_VERSION = 8`, vẫn đọc bản sao lưu cũ (checksum bỏ qua bảng mới nếu thiếu).
- **Kiểm thử đi kèm PR #17:** mở rộng `FarmOperationsRepositoryTest` cho hạn dùng, nguồn gốc lô, `nearExpiry`, tồn vật tư và round-trip sao lưu.

### 1.2. Chốt chất lượng & phát hành (S4-05)

- **Bump phiên bản:** `versionName = "1.4.0"`, `versionCode = 5` trong `app/build.gradle.kts` (trước đó vẫn giữ `1.3.0`/`4` dù đã lên Room v7/v8).
- **`FarmDatabaseMigrationTest` (androidTest, `MigrationTestHelper`):**
  - `migrate7To8_createsSupplyMovesAndKeepsExistingRows`: tạo DB v7 có dữ liệu → chạy `MIGRATION_7_8` → validate schema v8, dữ liệu cũ còn nguyên, ghi/đọc được `supply_moves`.
  - `migrate2To8_appliesEveryMigrationInOrderWithoutLosingData`: tạo DB v2 → chạy lần lượt `MIGRATION_2_3 → 7_8` → validate schema v8, dữ liệu người dùng/thửa đất còn nguyên.
  - Cấu hình: `androidTestImplementation(libs.androidx.room.testing)` và thêm `app/schemas` vào `androidTest` assets để `MigrationTestHelper` đọc schema.
- **Test tương thích ngược:** `restoreLegacyV7BackupWithoutSupplyTable_stillPassesChecksumAndRestores` xác nhận bản sao lưu v7 cũ (không có `supply_moves`, checksum tính theo bảng cũ) vẫn qua kiểm tra checksum và khôi phục đúng sang DB v8.
- **Đồng bộ tài liệu theo Room v8 / 15 bảng / `v1.4.0`:** `README-UI.md`, `docs/PROJECT-STRUCTURE.md`, `docs/design/SQLITE-ROOM-SCHEMA.md`, `docs/design/erd.mmd` (thêm `FIELD_SURVEY`, `SUPPLY_MOVE`), `docs/design/class-diagram.mmd`, ghi chú mở rộng trong `docs/design/DATABASE-API-DESIGN.md`, cập nhật `docs/TIEN-DO-VA-PHAN-CONG.md`.

---

## 2. Kiểm thử & xác minh

| Hạng mục | Kết quả | Chi tiết |
|---|---|---|
| Static checks + Compile + Unit Test + Lint + Debug APK (local, `check_all.sh`) | **PASS** | `PASS=11 \| WARN=0 \| FAIL=0`; **54/54** JVM unit tests pass |
| Android CI trên nhánh (`52109697286`) | **PASS** | Static Checks + Build/Unit Tests/JaCoCo/Lint/Debug APK xanh |
| Android Instrumented Tests (emulator API 30, run `52109703085`) | **PASS** | **19/19** tests pass, gồm 2 migration test `2→8` & `7→8` mới |
| Android CD (push tag `v1.4.0`) | **PASS** | GitHub Release `v1.4.0` kèm `nong-san-xanh-debug.apk`, release APK/AAB và `SHA256SUMS.txt` |

Ghi chú: lần chạy scheduled `Android Instrumented Tests` ngày 27/12/2026 (run `52079371383`) thất bại do Maven Central trả HTTP 429 (rate limit), không phải lỗi mã nguồn; đã chạy lại bằng `workflow_dispatch` trên bản `v1.4.0` và xanh 19/19.

---

## 3. Việc còn lại (ngoài phạm vi `S4-05`)

- `S4-04` (cả nhóm): cài APK release `v1.4.0` trên điện thoại Android thật để smoke test (đăng nhập, thu hoạch có hạn dùng, bán FEFO, QR nguồn gốc, thông báo hết hạn của WorkManager, sao lưu/khôi phục) và hoàn thiện slide bảo vệ.
- Tài liệu học tập PDF `docs/TAI-LIEU-HOC-TAP-VA-KIEN-TRUC-NONG-SAN-XANH.pdf` và bộ ảnh `ui-review/` đang theo bản `v1.3.0`/Room v5 — cần cập nhật thủ công (PDF không có nguồn sinh trong repo; ảnh cần chụp từ thiết bị/emulator) khi có thời gian.
