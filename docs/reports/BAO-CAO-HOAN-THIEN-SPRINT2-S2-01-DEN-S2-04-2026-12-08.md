# Báo cáo hoàn thiện Sprint 2 (`S2-01` → `S2-04`): Vòng đời vụ, Lưu trữ thửa đất, Hủy phiếu & Chi tiết Lô hàng

**Ngày lập:** 08/12/2026  
**Nhánh làm việc:** `fix/s1-03-s1-04-cleanup`  
**Hạng mục theo `docs/TIEN-DO-VA-PHAN-CONG.md`:** `S2-01`, `S2-02`, `S2-03`, `S2-04` (hoàn tất 6/6 task của Sprint 2)

---

## 1. Chi tiết các nghiệp vụ đã bổ sung

### 1.1. Vòng đời Vụ trồng & Lịch sử (`S2-01`)
- **`PlantingDao.kt` & `Planting.kt`:**
  - Bổ sung `endedOn` vào `PlantingSummary` và truy vấn `observeCurrent(farmId)` / `observeHistory(farmId)`.
  - Thêm `findById`, `countActiveForPlot`, `countHarvestsForPlanting`, `updateLifecycleStatus`.
- **`PlantingRepository.kt` & `LandPlotViewModel.kt`:**
  - `completePlanting(farmId, plantingId)`: chuyển trạng thái sang `COMPLETED`, ghi `endedOn` và giải phóng diện tích đất trồng.
  - `cancelPlanting(farmId, plantingId)`: chuyển sang `CANCELLED` nếu chưa có bản ghi thu hoạch (`countHarvestsForPlanting == 0`); từ chối nếu đã có thu hoạch.
- **`FarmScreens.kt` (`LandDetailScreen`):**
  - Thêm nút **Hoàn thành** và **Hủy vụ** (kèm hộp thoại xác nhận) trên từng thẻ vụ trồng hiện tại.
  - Thêm mục **Lịch sử vụ đã kết thúc** hiển thị các vụ `COMPLETED` / `CANCELLED` kèm ngày trồng và ngày kết thúc.

### 1.2. Lưu trữ Thửa đất an toàn (`S2-02`)
- **`LandPlotRepository.kt` & `LandPlotViewModel.kt`:**
  - Nâng cấp `archivePlot(plotId)` chạy trong `database.withTransaction`: kiểm tra `countActiveForPlot(plotId) == 0`; nếu còn vụ trồng `ACTIVE`/`PLANNED` thì chặn và trả thông báo lỗi rõ ràng.
- **`FarmScreens.kt` (`LandDetailScreen`) & `GreenFarmApp.kt`:**
  - Bổ sung nút **Lưu trữ / Ẩn thửa đất** kèm hộp thoại xác nhận; khi thành công tự quay về danh sách thửa đất.

### 1.3. Hủy phiếu bán hoàn kho & Hủy chi phí (`S2-03`)
- **`FarmFullDataLayer.kt` (`FinanceDao`, `FarmOperationsRepository`) & `FarmOperationsViewModel.kt`:**
  - `voidSaleAndRestoreStock(saleId)`: chạy trong `database.withTransaction`, kiểm tra phiếu chưa ở trạng thái `VOID` (chặn hoàn kho lặp), chuyển `status = 'VOID'`, duyệt từng `SaleItemEntity` để ghi bù `StockMovementEntity` loại `SALE_VOID_IN` vào đúng `lotId` cũ.
  - `voidExpense(expenseId)`: kiểm tra chưa `VOID`, chuyển `status = 'VOID'` để loại khỏi tổng chi phí báo cáo.
- **`ActivityScreens.kt` (`LogCard`, `LogsScreen`) & `FarmState.kt`:**
  - Gắn `sourceId` và `canVoid = true` cho các phiếu bán hàng và chi phí đang `POSTED`.
  - Bổ sung nút **Hủy** trên dòng Nhật ký (kèm hộp thoại xác nhận hoàn kho / trừ doanh thu / trừ chi phí).

### 1.4. Xem chi tiết theo từng Lô hàng (`S2-04`)
- **`FarmFullDataLayer.kt` (`HarvestAndInventoryDao`, `FarmOperationsRepository`) & `FarmOperationsViewModel.kt`:**
  - Thêm `StockLotDetailRow` và truy vấn `observeStockLots(farmId)` trả về mã lô (`lotCode`), tên cây trồng, ngày nhập (`receivedAt`), hạn dùng (`expiresOn`), tồn kho còn lại theo từng lô (`availableGrams` / `availableKg`).
- **`ActivityScreens.kt` (`InventoryScreen`):**
  - Bổ sung tab **Theo lô** hiển thị toàn bộ các lô `StockLot` (badge còn hàng / đã xuất hết).
  - Trong hộp thoại điều chỉnh tồn kho khi chạm vào nông sản, liệt kê sẵn các lô đang còn tồn của loại cây đó.

---

## 2. Kiểm thử & Xác minh (`check-code` với JDK 21 JBR)

- **Bổ sung test:**
  - `app/src/test/.../feature/operations/FarmOperationsLogicUnitTest.kt`: thêm 6 unit test cho `FarmReportSummary`, `StockLotDetailRow`, `buildRoomLogs` (lọc `VOID`, map `canVoid` / `sourceId`) và `activityTypeToFarmLogKind`.
  - `app/src/androidTest/.../AuthAndOperationsIntegrationTest.kt`: bổ sung kịch bản kiểm chứng thu hoạch → bán FIFO → xem lô → hủy bán `SALE_VOID_IN` (chỉ hoàn 1 lần) → chặn hủy vụ đã thu hoạch / chặn lưu trữ thửa còn vụ → hoàn thành vụ → xem lịch sử → lưu trữ thửa đất.
- **Kết quả chạy `.\.agents\skills\check-code\scripts\check_all.ps1` (JDK 21):**
  - Static checks: **PASS** (còn 1 WARN regex có sẵn trên `PlantingRepository.kt`)
  - Compile (`main` + `unitTest` + `androidTest`): **PASS**
  - JVM Unit Tests (`:app:testDebugUnitTest`): **PASS — 20/20 tests** (`FarmOperationsLogicUnitTest`: 6, `FarmOperationsStatusAndLogKindTest`: 3, `LandPlotAndPlantingValidationTest`: 8, `AuthAndPasswordUnitTest`: 2, `ExampleUnitTest`: 1; 0 fail, 0 skip)
  - Android Lint (`:app:lintDebug`): **PASS**
  - Debug APK (`:app:assembleDebug`): **PASS**
  - **Tổng kết:** `PASS=10 | WARN=1 | FAIL=0` — **ĐẠT**. *(Lưu ý: Android Instrumented Tests đã biên dịch sạch nhưng chưa chạy `connectedDebugAndroidTest` trên emulator/thiết bị thật trong phiên này.)*
