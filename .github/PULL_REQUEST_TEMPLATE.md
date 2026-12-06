## Thông tin công việc
- **Mã task (theo `docs/TIEN-DO-VA-PHAN-CONG.md`):** <!-- Ví dụ: S1-01 -->
- **Người thực hiện:** <!-- Duy / Thiện / Minh -->
- **Tóm tắt thay đổi:**
  - 

## Kiểm tra bắt buộc trước khi merge (Skill `check-code` & CI/CD)
- [ ] Đã chạy skill **`check-code`** (hoặc `.\.agents\skills\check-code\scripts\check_all.ps1` / `check_all.sh`) và không còn lỗi `FAIL`
- [ ] Đã biên dịch thành công: `:app:compileDebugKotlin`, `:app:compileDebugUnitTestKotlin`, `:app:compileDebugAndroidTestKotlin`
- [ ] Đã chạy Unit Test (`:app:testDebugUnitTest`) và Android Lint (`:app:lintDebug`) không lỗi
- [ ] GitHub Actions **`Android CI`** trên PR này đã báo xanh toàn bộ job
- [ ] Không sửa/lộ thông tin nhạy cảm, không để lại dấu merge conflict (`<<<<<<<`)
- [ ] Đã cập nhật trạng thái hoàn thành trong `docs/TIEN-DO-VA-PHAN-CONG.md`

## Ghi chú kiểm thử (Screenshot / Log nếu có)
- 
