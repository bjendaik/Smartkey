# Chính sách & Quy tắc Bảo mật (SECURITY.md)

## Nguyên tắc bảo mật của My Smartkey
1. **Giữ nguyên xác thực và chống trộm:** Ứng dụng không bao giờ bỏ qua tài khoản/PIN, không vô hiệu hóa chống trộm, không sao chép/phát lại gói tin xác thực, và không sửa đổi firmware.
2. **Fail-closed mặc định:** Khi mất kết nối, trạng thái xe chưa xác định, xe đang vận hành, xác thực thất bại, hoặc chưa có SDK/giao thức chính thức của nhà sản xuất → từ chối mọi lệnh mở khóa.
3. **RSSI không phải xác thực:** Tín hiệu RSSI chỉ dùng để ước lượng khoảng cách kích hoạt quy trình xác thực hợp lệ.
4. **Bảo vệ dữ liệu cục bộ:**
   - Thông tin xác thực (khi được người dùng cung cấp trong tương lai) được mã hóa bằng **Android Keystore (`AES/GCM/NoPadding`)**.
   - Nhật ký hoạt động được làm sạch qua `LogRedactor` trước khi lưu hoặc xuất.
   - `android:allowBackup="false"`, `fullBackupContent="false"`, `dataExtractionRules` loại trừ toàn bộ dữ liệu ứng dụng khỏi cloud backup/transfer.
5. **Sử dụng quyền Internet tối thiểu:** Quyền `INTERNET` chỉ dùng cho kiểm tra và tải bản cập nhật từ `https://api.github.com/repos/bjendaik/Smartkey/releases`. Không gửi thông tin xe, BLE, vị trí hoặc xác thực ra ngoài.
6. **Xác minh bản cập nhật:** Mọi APK tải về đều được kiểm tra **checksum SHA-256** (khi có file `.sha256` phát hành kèm) và **chữ ký chứng thư** khớp với ứng dụng đang cài trước khi mở trình cài đặt có xác nhận của người dùng Android.
7. **Không lộ bí mật trên repository Public:** Tuyệt đối không commit keystore (`*.jks`, `*.keystore`), mật khẩu, token hoặc file cấu hình riêng.

## Báo cáo lỗ hổng bảo mật
Vui lòng mở issue riêng tư hoặc liên hệ trực tiếp chủ repository `bjendaik/Smartkey` — **không** đăng công khai khóa bí mật, địa chỉ MAC thật hoặc dữ liệu xác thực.
