# AGENTS.md — Hướng dẫn bắt buộc cho AI Agents

> **Mọi AI agent làm việc trong repository này PHẢI đọc `AGENTS.md` trước khi sửa mã nguồn.**

## 1. Mục tiêu & thông tin dự án
- **Tên ứng dụng:** My Smartkey
- **Repository:** `https://github.com/bjendaik/Smartkey` (Public)
- **Package name:** `com.bjendaik.smartkey`
- **Phiên bản hiện tại:** `0.1.0-alpha.3` (`versionCode = 3`)
- **Mục tiêu:** Ứng dụng Android độc lập cho **Samsung Galaxy S24 Ultra** (cài song song được với `Smartkey F pro` `os.dev.smkfpro`), hỗ trợ theo dõi Bluetooth BLE khi màn hình tắt và Auto Unlock an toàn thông qua giao thức/SDK hợp lệ của nhà sản xuất.
- **Tệp gốc cần bảo toàn:** Không xóa, sửa đổi hoặc ký lại `Smartkey F pro [1.22].zip`.

## 2. Kiến trúc (MVVM + Modular Packages)
Thư mục gốc mã nguồn: `app/src/main/java/com/bjendaik/smartkey/`

| Package | Trách nhiệm |
| --- | --- |
| `bluetooth/` | `SmartkeyBleProfile` (GATT UUID đã xác minh, **không ghi cứng MAC**), quét BLE, GATT client (kiểm tra RX/TX/CCCD `0x2902`, RSSI in-flight guard, `autoConnectPending`), `BleCommandQueue`, quyền Android 8–16 |
| `device/` | Mô hình thiết bị đăng ký, khả năng thiết bị, `DeviceManager` |
| `security/` | `KeystoreCredentialStore` (`SecretStorage`, Android Keystore `AES/GCM/NoPadding`), `AuthenticationManager` (phiên, hết hạn, lockout thử lại), `LogRedactor` |
| `integration/` | `SmartkeyHardwareAdapter`, `ChecksumCalculator`, `ProtocolFrameEncoder`, `ProtocolResponseParser`, `ProtocolTransportCoordinator` (queue + async TX + timeout), `SmartkeyProtocolSpec` (tách riêng `setProtect` và mở khóa Honda), `ProtocolHardwareAdapter` fail-closed |
| `testing/` | `SimulatedSmartkeyAdapter`, `SimulatedProtocolSpec`, `SimulationScenarioRunner` cho kiểm thử mô phỏng tách biệt hoàn toàn với phần cứng thật |
| `autounlock/` | `RssiFilter` (moving average + kẹp nhiễu), `AutoUnlockConfig`, `AutoUnlockEngine` (hysteresis, dwell, cooldown, snooze, chặn khi xe chạy) |
| `service/` | `SmartkeyForegroundService` (`connectedDevice`), `SmartkeyCompanionService`, `CompanionDeviceBridge`, `BootCompletedReceiver` |
| `data/` | `AppSettings`, `SettingsRepository`, `ActivityLogStore` (JSON cục bộ đã lọc dữ liệu nhạy cảm) |
| `update/` | `SemanticVersion`, `GitHubUpdateChecker`, `ApkUpdateDownloader` (SHA-256 + kiểm tra chữ ký + xác nhận cài đặt qua Android) |
| `ui/` | Jetpack Compose + Material 3 (Dark/Light Mode), `SmartkeyViewModel` (`StateFlow`), 4 màn hình chính |

## 3. Quy tắc viết code & bảo mật bắt buộc
1. **Không viết toàn bộ logic vào một Activity hoặc một file.** Tuân thủ MVVM + `StateFlow` + Coroutines.
2. **Bảo mật nghiêm ngặt:**
   - Không ghi cứng mật khẩu, PIN, khóa bí mật hoặc token trong mã nguồn.
   - Không lưu/ghi log thông tin xác thực dạng văn bản rõ (luôn đi qua `LogRedactor`).
   - Sử dụng `Android Keystore` (`AES/GCM/NoPadding`) cho dữ liệu nhạy cảm cục bộ.
   - Không vô hiệu hóa chống trộm, không bỏ qua xác thực, không sao chép/phát lại gói tin xác thực, không sửa firmware.
   - Không bao giờ giả lập kết quả mở khóa phần cứng thật thành công trong `AuthorizedHardwareAdapterStub`.
   - Không upload keystore, mật khẩu, hoặc mã nguồn độc quyền lên GitHub.
3. **Quy tắc Bluetooth & Auto Unlock:**
   - RSSI **KHÔNG** phải bằng chứng xác thực danh tính — chỉ dùng làm điều kiện khoảng cách.
   - Mọi thao tác GATT bất đồng bộ phải qua `BleCommandQueue`.
   - Luôn có `foregroundServiceType="connectedDevice"` và kiểm tra quyền Android 12–16 trước khi gọi `startForeground()`.
   - Khi xe đang vận hành/trạng thái không rõ, mất kết nối hoặc xác thực thất bại → **fail-closed** (giữ trạng thái an toàn).
4. **Quyền Internet:** Chỉ dùng cho `update/` (GitHub Releases). Không gửi dữ liệu xe, BLE, RSSI hoặc thông tin xác thực ra bên ngoài.

## 4. Build, kiểm thử & Lint
```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```
- Unit tests nằm tại `app/src/test/java/com/bjendaik/smartkey/`.
- Không điều khiển xe thật trong kiểm thử tự động.
- Không đánh dấu kiểm thử phần cứng thành công nếu chưa chạy trên xe thật.

## 5. Quy trình Git, CI/CD & GitHub Releases
- Nhánh phát triển: `feature/auto-unlock` (không merge vào `main` nếu chưa kiểm thử).
- Commit theo từng giai đoạn với message rõ ràng; không commit `local.properties`, `*.jks`, `*.keystore`, `*.apk`.
- **CI (`.github/workflows/build-android.yml`):** Chạy khi push/PR/manual; chạy `testDebugUnitTest`, `lintDebug`, `assembleDebug` (và `assembleRelease` khi có GitHub Secrets).
- **Release (`.github/workflows/release-android.yml`):** Kích hoạt khi đẩy tag `v*`; build `MySmartkey-<tag>.apk`, tạo checksum `.sha256`, phát hành Pre-release/Release lên `https://github.com/bjendaik/Smartkey/releases`.
- **Khóa ký phát hành:** Lưu trong GitHub Actions Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`). Không tạo keystore mới cho từng bản chính thức.
- **Quản lý `versionCode`:** SemVer cho `APP_VERSION_NAME`; tăng `APP_VERSION_CODE` đơn điệu mỗi lần phát hành.

## 6. Trạng thái hiện tại & vấn đề đã biết
- **Đã hoàn thành (`v0.1.0-alpha.3`):**
  - `AuthenticationManager` độc lập + giao diện nhập tài khoản/PIN chủ xe (lưu mã hóa `Android Keystore AES-GCM`), quản lý hết hạn phiên và tạm khóa lũy tiến (*exponential lockout*) sau nhiều lần thất bại.
  - Tách riêng bộ đóng gói khung lệnh (`ProtocolFrameEncoder`), bộ phân tích phản hồi (`ProtocolResponseParser`), interface CRC (`ChecksumCalculator`), điều phối truyền nhận bất đồng bộ (`ProtocolTransportCoordinator` với `BleCommandQueue`, timeout, hủy khi mất kết nối) và `ProtocolHardwareAdapter` (tách riêng `setProtect` khỏi mở khóa Honda).
  - Sửa lỗi CDM & RSSI từ Alpha 2: không gọi `startObserving` trước khi liên kết CDM, trả `CdmResult` rõ ràng, hỗ trợ `disassociate` khi xóa thiết bị, chặn tear-down `autoConnectPending`, thêm in-flight guard & stale timeout cho RSSI, cập nhật RSSI lọc trực tiếp khi kết nối/quét.
  - Kiểm thử toàn bộ pipeline `encoder → transport → parser → adapter → auth` bằng `SimulatedProtocolSpec` hoàn toàn tách biệt với phần cứng thật.
- **Thông tin giao thức còn thiếu để tích hợp phần cứng thật:**
  - Cấu trúc khung byte chính thức (header, footer, độ dài, endianness).
  - Giá trị opcode chính xác cho `logOn`, `readStatus`, `setProtect`.
  - Thuật toán CRC chính thức (polynomial, init, xorOut, reflect) và định dạng mã hóa/băm xác thực.
  - Định dạng payload tài khoản/PIN, thời gian hết hạn phiên và mã lỗi phản hồi.
  - Xác minh thực tế trên phần cứng xem `setProtect` có tương đương mở khóa Smartkey Honda hay không.
  - Trạng thái xe đang vận hành để chặn tuyệt đối Auto Unlock khi xe đang chạy.
- **Vấn đề đã biết:** `v0.1.0-alpha.x` ký bằng debug key do chưa cấu hình Release Signing Secrets; cần thêm khóa ký ổn định trước khi phát hành bản chính thức.

> **Cập nhật tài liệu:** Khi thay đổi kiến trúc, quy trình CI/CD hoặc trạng thái tích hợp phần cứng, PHẢI cập nhật `AGENTS.md`.
