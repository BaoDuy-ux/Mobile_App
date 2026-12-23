# SQLite/Room schema

Schema này ánh xạ từ `erd.mmd` vào SQLite trên Android. Room tạo các bảng từ từng file `@Entity` trong `data/local/entity/`. Xem [cấu trúc mã nguồn](../PROJECT-STRUCTURE.md) để đối chiếu tên cũ và tên mới.

## Bảng

| Room entity | SQLite table | Khóa chính | Quan hệ chính |
|---|---|---|---|
| `UserEntity` | `app_users` | `id` | Người dùng (`email`, `phone`, `passwordHash`) sở hữu Farm |
| `FarmEntity` | `farms` | `id` | `ownerId → app_users.id` |
| `LandPlotEntity` | `plots` | `id` | `farmId → farms.id`, hỗ trợ `photoUri` & `archived` |
| `CropEntity` | `crops` | `id` | `farmId → farms.id`, có `variety`, `growthDays`, `note`, `photoUri`, `archived` |
| `PlantingEntity` | `plantings` | `id` | `plotId`, `cropId` (`PLANNED`/`ACTIVE`/`COMPLETED`/`CANCELLED`) |
| `ActivityEntity` | `activities` | `id` | `plantingId`, hỗ trợ đính kèm `photoUri` |
| `HarvestEntity` | `harvests` | `id` | `plantingId`, hỗ trợ đính kèm `photoUri` |
| `StockLotEntity` | `stock_lots` | `id` | `farmId`, `cropId`, `harvestId` |
| `StockMovementEntity` | `stock_movements` | `id` | `lotId`, tùy chọn `saleItemId` |
| `SaleEntity` | `sales` | `id` | `farmId` |
| `SaleItemEntity` | `sale_items` | `id` | `saleId`, `lotId` |
| `ExpenseEntity` | `expenses` | `id` | `farmId`, tùy chọn `plantingId` |
| `ReminderEntity` | `reminders` | `id` | `farmId`, tùy chọn `plantingId` |

## Quy ước lưu số

- Diện tích trong `PlantingEntity.areaM2x100`: số nguyên theo 1/100 m².
- Khối lượng trong `HarvestEntity`, `SaleItemEntity`, `StockMovementEntity`: gram.
- Tiền trong `SaleEntity`, `SaleItemEntity`, `ExpenseEntity`: đồng VND nguyên.
- Ngày lịch: chuỗi ISO `yyyy-MM-dd`.
- Thời điểm: epoch milliseconds UTC.
- Trạng thái và loại hoạt động: chuỗi để dễ đọc và tương thích API.

## Quan hệ nghiệp vụ cần kiểm tra trong Repository/UseCase

SQLite/Room giữ khóa ngoại, nhưng không tự biết mọi quy tắc nghiệp vụ:

1. Tổng diện tích Planting đang ACTIVE không vượt diện tích Plot.
2. Plot và Crop trong Planting phải thuộc cùng Farm.
3. Harvest chỉ được ghi cho Planting hợp lệ.
4. Mỗi Harvest tạo một StockLot.
5. Tổng StockMovement của một lot không được âm.
6. SaleItem chỉ dùng lot thuộc cùng Farm với Sale.
7. `lineTotalVnd` và `totalVnd` phải được tính lại trong transaction.

Database được khai báo trong `data/local/database/FarmDatabase.kt` (**version 5**, bật `exportSchema = true` xuất `2.json` → `5.json` tại `app/schemas/`, kèm `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5`); khởi tạo singleton qua `FarmDatabaseProvider.get(context)`. Toàn bộ 13 bảng đã được nối với 10 DAO (`UserDao`, `FarmDao`, `LandPlotDao`, `CropDao`, `PlantingDao`, `ActivityDao`, `HarvestAndInventoryDao`, `FinanceDao`, `ReminderDao`, `ReportDao`) và các Repository (`AuthRepository`, `LandPlotRepository`, `PlantingRepository`, `FarmOperationsRepository`, `FarmBackupManager` sao lưu/khôi phục JSON 13 bảng có xác thực `schemaVersion` và `SHA-256 checksum`), kết nối lên Compose UI qua `AuthViewModel`, `LandPlotViewModel`, `FarmOperationsViewModel` trong `ui/GreenFarmApp.kt`.
