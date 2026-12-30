# Lịch sử phiên bản (CHANGELOG)

## [0.1.0-alpha.3] — 2026-12-30 (Pre-release)

### Đã bổ sung & sửa lỗi
- **Xác thực & bảo mật:**
  - Xây dựng `AuthenticationManager` độc lập (quản lý trạng thái thành công, thất bại, hết phiên `SESSION_EXPIRED`, tạm khóa thử lại `LOCKED_OUT` với *exponential lockout* sau 3 lần sai liên tiếp).
  - Bổ sung giao diện nhập tài khoản & mã PIN chủ xe trên tab **Thiết bị** (mã hóa hoàn toàn bằng **Android Keystore `AES/GCM/NoPadding`**, không ghi log, hiển thị che ký tự).
- **Pipeline giao thức mô-đun:**
  - Tách riêng `ChecksumCalculator`, `ProtocolFrameEncoder`, `ProtocolResponseParser`, `ProtocolTransportCoordinator` (hàng đợi `BleCommandQueue` + phản hồi TX bất đồng bộ + timeout + hủy khi mất kết nối), `SmartkeyProtocolSpec`, và `ProtocolHardwareAdapter` (**fail-closed** khi chưa nạp đặc tả chính thức; **không giả định `setProtect` tương đương mở khóa Honda**).
  - Thêm `SimulatedProtocolSpec` & `SimulationXorChecksum` tách biệt hoàn toàn để kiểm thử end-to-end trong test.
- **Sửa lỗi CDM & RSSI từ Alpha 2:**
  - `CompanionDeviceBridge`: trả `CdmResult` rõ ràng thay vì nuốt lỗi; kiểm tra đã liên kết trước khi gọi `startObserving`; trích xuất đúng MAC từ `EXTRA_ASSOCIATION` (API 33+) / `EXTRA_DEVICE`; gọi `disassociate` sạch sẽ khi xóa thiết bị.
  - `SmartkeyCompanionService`: kiểm tra quyền Bluetooth và chế độ mô phỏng trước khi gọi `startForegroundService()`.
  - `BleGattClient` & `SmartkeyRuntimeCoordinator`: chặn gọi `readRemoteRssi()` chồng chéo, báo lỗi đọc RSSI, hết hạn RSSI cũ sau 12s, giữ nguyên handle `autoConnectPending` thay vì ngắt/tạo lại liên tục, cập nhật `smoothedRssi` trực tiếp ngay cả khi chỉ kết nối ở tab Thiết bị, và xóa sạch RSSI/phiên khi ngắt kết nối.
- **Kiểm thử mới:** `AuthenticationManagerTest`, `ProtocolFrameTest`, `ProtocolTransportCoordinatorTest`, `ProtocolHardwareAdapterTest`.

### Thông tin giao thức còn thiếu (Fail-closed)
- Khung byte chính thức (header/footer/endianness), giá trị opcode `logOn`/`readStatus`/`setProtect`, thuật toán CRC, định dạng payload/mã hóa xác thực, thời hạn phiên, và xác minh phần cứng xem `setProtect` có tương đương mở khóa Honda hay không.

## [0.1.0-alpha.2] — 2026-12-30 (Pre-release)

### Đã bổ sung & cải tiến
- Thêm `SmartkeyBleProfile` với bộ GATT UUID đã xác minh (không ghi cứng MAC hoặc serial thiết bị cụ thể trong mã nguồn public):
  - Service UUID: `66400001-B5A3-F393-E0A9-E50E24DCCA9E`
  - RX Characteristic (Write): `66400002-B5A3-F393-E0A9-E50E24DCCA9E`
  - TX Characteristic (Notify): `66400003-B5A3-F393-E0A9-E50E24DCCA9E`
  - CCCD Descriptor: `0x2902` (`00002902-0000-1000-8000-00805F9B34FB`)
- `BleScannerEngine`: đọc `serviceUuids` quảng bá, hỗ trợ lọc tùy chọn theo Service UUID, gắn nhãn & ưu tiên thiết bị khớp UUID hoặc tiền tố `SA-BLE-` để người dùng tự chọn thiết bị.
- `BleGattClient`: kiểm tra đầy đủ sự tồn tại và thuộc tính của Service / RX Write / TX Notify / CCCD `0x2902`; hỗ trợ đăng ký TX Notify thụ động để chẩn đoán (chỉ đếm gói/byte, không ghi log nội dung raw, **không gửi lệnh RX chưa xác minh**).
- `CompanionDeviceBridge`: hỗ trợ ghép nối CDM theo thiết bị người dùng chọn hoặc theo Service UUID.
- Cập nhật màn hình **Thiết bị** (checklist xác minh profile GATT, nút đăng ký TX Notify chẩn đoán, bộ lọc quét) và **Cài đặt** (hiển thị tách biệt phần UUID đã xác minh và phần giao thức xác thực còn thiếu).
- Bổ sung unit test `SmartkeyBleProfileTest`.

### Giữ nguyên an toàn & chưa tích hợp
- `AuthorizedHardwareAdapterStub` vẫn ở chế độ **fail-closed** — chưa gửi lệnh mở khóa/khóa vào RX `66400002` khi chưa có đặc tả xác thực & SDK chính thức từ nhà sản xuất.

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
