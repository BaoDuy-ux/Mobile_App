---
name: check-code
description: >-
  Kiểm tra chất lượng code, quy ước kiến trúc Room/Compose và xác minh CI/CD
  cho đồ án Nông Sản Xanh (Mobile_App). Kích hoạt skill này mỗi khi thành viên
  (Duy, Thiện, Minh) làm xong một task, chuẩn bị commit/push/tạo PR, hoặc yêu cầu
  check code, review diff, chạy kiểm tra cục bộ giống CI và kiểm tra trạng thái
  GitHub Actions CI/CD.
---

# Check Code & Kiểm Tra CI/CD — Nông Sản Xanh

Skill này giúp 3 thành viên (**Duy**, **Thiện**, **Minh**) rà soát code và chạy đúng bộ kiểm tra của CI/CD trước khi push/merge Pull Request.

## Quy trình thực hiện (5 bước bắt buộc)

### Bước 1: Kiểm tra trạng thái Git & phạm vi thay đổi
1. Chạy `git status --short`, `git branch --show-current`, và `git diff --stat`.
2. Nếu đang ở nhánh `main` và có sửa đổi chưa commit, **cảnh báo** thành viên nên tách nhánh mới (`feat/...` hoặc `fix/...`) trước khi push thay vì đẩy thẳng lên `main`.
3. Xác định danh sách tệp `.kt`, `.kts`, `.xml`, `.yml` vừa thay đổi để tập trung review ở Bước 3.

### Bước 2: Chạy bộ kiểm tra tự động cục bộ (đồng bộ 100% với CI)
Chạy script kiểm tra phù hợp với hệ điều hành:

- **Windows (PowerShell):**
  ```powershell
  .\.agents\skills\check-code\scripts\check_all.ps1
  ```
  *(Nếu môi trường chưa cấu hình Android SDK hoặc chỉ cần rà soát tĩnh nhanh, dùng thêm `-StaticOnly` và nêu rõ bước Gradle chưa chạy được trên máy này).*
- **macOS / Linux / Git Bash:**
  ```bash
  bash .agents/skills/check-code/scripts/check_all.sh
  ```
  *(Chế độ chỉ kiểm tra tĩnh: `--static-only`).*

Bộ script sẽ tự động chạy:
1. **Static checks:** dấu merge conflict (`<<<<<<<`), lỗi API nội bộ (`clock.nowMillis()` thay vì `clock.nowEpochMs()`), lỗi cú pháp Compose/ViewModel hay gặp, kiểm tra bí mật/keystore lộ lọt, cảnh báo lệch chuẩn ERD & transaction.
2. **Gradle Compile:** `:app:compileDebugKotlin :app:compileDebugUnitTestKotlin :app:compileDebugAndroidTestKotlin`.
3. **Unit Tests:** `:app:testDebugUnitTest`.
4. **Android Lint:** `:app:lintDebug`.
5. **Debug APK Build:** `:app:assembleDebug`.

> Nếu bất kỳ lệnh Gradle nào fail, đọc thông báo lỗi compiler/test/lint và chỉ rõ chính xác `file:dòng` kèm cách sửa cho thành viên.

### Bước 3: Review code theo checklist nghiệp vụ Nông Sản Xanh
Đọc [review-checklist.md](./references/review-checklist.md) và đối chiếu với `git diff` (tập trung vào các tệp vừa sửa):
- Kiểm tra quy ước dữ liệu Room (`Long` cho tiền VND, gram, 1/100 m²; không dùng `Float`/`Double` để lưu trữ).
- Kiểm tra giao dịch `database.withTransaction` cho mọi thao tác nhiều bảng và không lồng transaction thừa.
- Kiểm tra Compose state (`collectAsState()` cho `StateFlow`, không gọi hàm cục bộ trước khi khai báo, không block UI thread).
- Kiểm tra ràng buộc nghiệp vụ (không bán quá tồn kho, diện tích vụ không vượt thửa đất, liên kết bằng ID thay vì tên).
- Kiểm tra có unit test / instrumented test đi kèm nếu sửa logic nghiệp vụ hoặc DAO/Repository.

### Bước 4: Kiểm tra cấu hình & trạng thái CI/CD trên GitHub
1. Đảm bảo 2 workflow CI/CD vẫn tồn tại và không bị sửa hỏng:
   - `.github/workflows/android-ci.yml`
   - `.github/workflows/android-cd.yml`
2. Nếu nhánh đã push lên GitHub và máy có `gh` CLI đã đăng nhập, chạy:
   ```bash
   gh run list --limit 5
   gh pr checks
   ```
   để kiểm tra trực tiếp kết quả chạy `Android CI` / `Android CD` trên GitHub. Nếu job bị đỏ, lấy log lỗi bằng `gh run view <run-id> --log-failed` và phân tích nguyên nhân.
3. Nếu chưa push hoặc chưa cài `gh`, hướng dẫn thành viên mở tab **Actions** trên repo `BaoDuy-ux/Mobile_App` ngay sau khi tạo PR để xác nhận cả 2 job `Static Code & Project Checks` và `Build, Unit Tests & Android Lint` đều xanh.

### Bước 5: Xuất báo cáo kết quả & nhắc cập nhật tiến độ
Trả về báo cáo ngắn gọn theo mẫu bảng sau:

| Hạng mục | Kết quả | Chi tiết / Vị trí | Hành động cần làm |
|---|---|---|---|
| Git & Branch | PASS / WARN | Tên nhánh, số file thay đổi | ... |
| Static Checks | PASS / FAIL / WARN | ... | ... |
| Compile (`main` + `test` + `androidTest`) | PASS / FAIL / SKIP | ... | ... |
| Unit Tests (`testDebugUnitTest`) | PASS / FAIL / SKIP | ... | ... |
| Android Lint (`lintDebug`) | PASS / FAIL / SKIP | ... | ... |
| Debug APK (`assembleDebug`) | PASS / FAIL / SKIP | ... | ... |
| Domain & Compose Code Review | PASS / WARN / FAIL | ... | ... |
| GitHub CI/CD Status | PASS / PENDING / FAIL | ... | ... |

Cuối báo cáo:
- Kết luận rõ ràng: **ĐẠT — Sẵn sàng push / mở PR** hoặc **CHƯA ĐẠT — Cần sửa các mục FAIL trước khi push**.
- Nhắc thành viên đánh dấu `[x]` vào hạng mục tương ứng trong `docs/TIEN-DO-VA-PHAN-CONG.md` và điền đầy đủ checklist của `.github/PULL_REQUEST_TEMPLATE.md`.
