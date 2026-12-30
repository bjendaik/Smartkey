# My Smartkey

Ứng dụng Android độc lập (`com.bjendaik.smartkey`) hỗ trợ theo dõi Bluetooth BLE khi màn hình tắt và **Auto Unlock** an toàn cho **Samsung Galaxy S24 Ultra**.

> **Lưu ý quan trọng:** Ứng dụng cài đặt song song hoàn toàn độc lập với `Smartkey F pro` (`os.dev.smkfpro`), không sửa đổi file gốc, không bỏ qua xác thực và không giả lập mở khóa phần cứng thật khi chưa có SDK/giao thức chính thức từ nhà sản xuất.

## Tính năng nổi bật (`v0.1.0-alpha.1`)
- **Quét & kết nối Bluetooth BLE:** Hỗ trợ Android 8–16, `BleCommandQueue` tuần tự, khám phá service/characteristic, đọc thông báo và RSSI, tự kết nối lại với *exponential backoff*.
- **Chạy nền khi màn hình tắt:** `ForegroundService` (`connectedDevice`), `CompanionDeviceManager` + `CompanionDeviceService`, nút **Tạm dừng / Tiếp tục** trên thông báo, hướng dẫn tối ưu pin cho Samsung One UI.
- **Auto Unlock Engine an toàn:** Moving average RSSI, hysteresis tối thiểu 8 dBm, dwell time, cooldown, snooze, chặn mở khóa khi xe đang vận hành hoặc xác thực thất bại.
- **Bảo mật:** Mã hóa dữ liệu xác thực cục bộ qua **Android Keystore (AES-GCM)**, lọc dữ liệu nhạy cảm khỏi nhật ký (`LogRedactor`), tắt sao lưu đám mây (`allowBackup="false"`).
- **Chế độ Mô phỏng:** Kiểm thử trọn vẹn kịch bản *Tiến lại gần*, *Đi xa*, *Vùng biên*, *Xe đang chạy*, *Lỗi xác thực*, *Màn hình tắt* trước khi kết nối phần cứng thật.
- **Giao diện hiện đại:** Jetpack Compose + Material 3, tiếng Việt, hỗ trợ **Dark Mode / Light Mode / Theo hệ thống**, dễ thao tác bằng một tay.
- **Tự kiểm tra cập nhật:** Qua [GitHub Releases](https://github.com/bjendaik/Smartkey/releases) (kênh Stable / Beta), kiểm tra `versionCode`, checksum SHA-256 và chữ ký APK trước khi mở trình cài đặt xác nhận của Android.

## Cài đặt & Cấu hình Samsung Galaxy S24 Ultra
1. Tải file APK mới nhất tại [GitHub Releases](https://github.com/bjendaik/Smartkey/releases).
2. Cho phép cài đặt ứng dụng không rõ nguồn cho trình duyệt/trình quản lý file và xác nhận cài đặt.
3. Mở **My Smartkey** → tab **Thiết bị** → cấp quyền **Thiết bị lân cận** và **Thông báo**.
4. Vào **Cài đặt → Ứng dụng → My Smartkey → Pin → Không hạn chế (Unrestricted)**.
5. Vào **Chăm sóc thiết bị → Pin → Giới hạn sử dụng nền → Ứng dụng không bao giờ ngủ** → thêm **My Smartkey**.

## Trạng thái tích hợp phần cứng thật
Chế độ **BLE thật** sử dụng `AuthorizedHardwareAdapterStub` (fail-closed) do **chưa có tài liệu giao thức GATT UUID / SDK chính thức từ nhà sản xuất**. Để bật mở khóa thật cần:
1. Tài liệu GATT Service/Characteristic UUID chính thức.
2. Đặc tả quy trình xác thực hợp lệ (Challenge-Response / mã hóa phiên).
3. Cơ chế cấp phát/nhập khóa phiên hoặc PIN của chủ xe.
4. SDK hoặc API Android được nhà phát triển cấp phép.

## Thiết lập GitHub Secrets cho khóa ký Release
Để GitHub Actions ký APK Release ổn định giữa các phiên bản, cấu hình 4 Secrets tại *Settings → Secrets and variables → Actions*:
- `KEYSTORE_BASE64`: Nội dung file `.jks` mã hóa Base64 (`base64 -w0 release.jks`).
- `KEYSTORE_PASSWORD`: Mật khẩu keystore.
- `KEY_ALIAS`: Alias của khóa ký.
- `KEY_PASSWORD`: Mật khẩu khóa ký.

## Build từ mã nguồn
```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## Tài liệu liên quan
- [AGENTS.md](AGENTS.md) — Quy tắc bắt buộc cho AI agents
- [CHANGELOG.md](CHANGELOG.md) — Lịch sử phiên bản
- [ROADMAP.md](ROADMAP.md) — Lộ trình phát triển
- [SECURITY.md](SECURITY.md) — Quy tắc bảo mật
- [TESTING.md](TESTING.md) — Kế hoạch và kết quả kiểm thử
- [LICENSE](LICENSE) — Giấy phép mã nguồn (MIT)