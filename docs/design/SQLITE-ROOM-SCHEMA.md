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
| `FieldSurveyEntity` | `field_surveys` | `id` | `plotId → plots.id` (CASCADE), thêm từ v6: 9 điểm `zones`, `moistureZones` (v7), `estimatedKg`, `observedAt` |
| `SupplyMove` | `supply_moves` | `id` | `farmId`; thêm từ v8: sổ nhập/xuất kho vật tư (`name`, `unit`, `milli`, `occurredAt`) |

## Quy ước lưu số

- Diện tích trong `PlantingEntity.areaM2x100`: số nguyên theo 1/100 m².
- Khối lượng trong `HarvestEntity`, `SaleItemEntity`, `StockMovementEntity`: gram.
- Số lượng vật tư trong `SupplyMove.milli`: số nguyên theo 1/1000 đơn vị (`unit`), nhập dương / xuất âm, tối đa 3 số lẻ.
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
8. Lô đã hết hạn (`expiresOn < ngày bán`) không được đưa vào FIFO bán hàng; lô hết hạn trước được ưu tiên bán trước (FEFO).
9. Tồn vật tư theo `(farmId, name, unit)` không được âm khi xuất kho.

Database được khai báo trong `data/local/database/FarmDatabase.kt` (**version 8**, bật `exportSchema = true` xuất `2.json` → `8.json` tại `app/schemas/`, kèm `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5`, `MIGRATION_5_6`, `MIGRATION_6_7`, `MIGRATION_7_8`); khởi tạo singleton qua `FarmDatabaseProvider.get(context)`. Toàn bộ 15 bảng đã được nối với 11 DAO (`UserDao`, `FarmDao`, `LandPlotDao`, `CropDao`, `PlantingDao`, `ActivityDao`, `HarvestAndInventoryDao`, `FinanceDao`, `ReminderDao`, `ReportDao`, `FieldSurveyDao`) và các Repository (`AuthRepository`, `LandPlotRepository`, `PlantingRepository`, `FarmOperationsRepository`, `FieldSurveyRepository`, `FarmBackupManager` sao lưu/khôi phục JSON 15 bảng có xác thực `schemaVersion` và `SHA-256 checksum`), kết nối lên Compose UI qua `AuthViewModel`, `LandPlotViewModel`, `FarmOperationsViewModel` trong `ui/GreenFarmApp.kt`. Chuỗi migration `2→8` và `7→8` được khóa bằng `FarmDatabaseMigrationTest` (instrumented test).
