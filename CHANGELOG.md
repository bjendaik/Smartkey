# Lịch sử phiên bản (CHANGELOG)

## [0.1.0-alpha.1] — 2026-12-30 (Pre-release)

### Đã hoàn thành
- Khởi tạo ứng dụng Android độc lập `com.bjendaik.smartkey` (Kotlin, Jetpack Compose, Material 3, MVVM, `StateFlow`, Coroutines).
- Kiến trúc tách 10 module: `bluetooth`, `device`, `security`, `integration`, `testing`, `autounlock`, `service`, `data`, `update`, `ui`.
- Bluetooth Engine: kiểm tra trạng thái/quyền Android 8–16, quét BLE, chọn/lưu/xóa thiết bị, kết nối GATT, khám phá service/characteristic, notification helper, đọc RSSI, hàng đợi `BleCommandQueue`, timeout, tự kết nối lại.
- Background Service: `SmartkeyForegroundService` (`connectedDevice`) với nút tạm dừng & khóa, `CompanionDeviceManager` + `CompanionDeviceService`, hướng dẫn tối ưu pin Samsung One UI.
- Auto Unlock Engine: moving average, lọc nhiễu RSSI, hysteresis (≥ 8 dBm), dwell time, cooldown, snooze, chặn khi xe đang chạy hoặc mất kết nối/xác thực lỗi.
- Bảo mật: `KeystoreCredentialStore` (Android Keystore AES-GCM), `LogRedactor` lọc dữ liệu nhạy cảm, `allowBackup="false"`, `data_extraction_rules.xml`.
- Giao diện tiếng Việt hỗ trợ Dark Mode / Light Mode / Theo hệ thống với 4 màn hình: Trang chủ, Thiết bị, Cài đặt, Nhật ký.
- Hệ thống kiểm tra cập nhật qua GitHub Releases (Stable/Beta), xác minh SHA-256 & chữ ký APK trước khi xác nhận cài đặt.
- Chế độ Mô phỏng đầy đủ với các kịch bản kiểm thử an toàn.
- Bộ unit tests, Android Lint, GitHub Actions CI/CD và phát hành Pre-release.

### Đang mô phỏng / Chưa tích hợp phần cứng thật
- `SimulatedSmartkeyAdapter` mô phỏng xác thực, trạng thái khóa/bảo vệ và trạng thái vận hành xe.
- `AuthorizedHardwareAdapterStub` đang ở chế độ **fail-closed** (từ chối mở khóa thật) do chưa có tài liệu SDK/giao thức chính thức từ nhà sản xuất bộ chống trộm.
- Bản `0.1.0-alpha.1` ký bằng **debug keystore** để thử nghiệm; chưa hỗ trợ cập nhật chéo khi chuyển sang Release keystore chính thức.
