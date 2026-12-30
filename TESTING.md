# Kế hoạch & Kết quả Kiểm thử (TESTING.md)

## Nguyên tắc
- **Không** điều khiển xe thật trong kiểm thử tự động.
- **Không** đánh dấu kiểm thử phần cứng thành công nếu chưa chạy thực tế trên xe và điện thoại S24 Ultra.

## 1. Kiểm thử tự động (Unit Tests)
Chạy bằng lệnh:
```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

| Nhóm kiểm thử | Tệp test | Trạng thái |
| --- | --- | --- |
| Lọc RSSI, moving average, kẹp nhiễu đột biến | `RssiFilterTest` | Chạy tự động |
| Auto Unlock bật/tắt, dwell, hysteresis, cooldown, snooze, chặn khi xe chạy, fail-closed | `AutoUnlockEngineTest` | Chạy tự động |
| BLE command queue (tuần tự, lỗi, timeout) & trạng thái Bluetooth | `BleCommandQueueTest` | Chạy tự động |
| Chế độ mô phỏng, xác thực thành công/thất bại, mất kết nối | `SimulatedSmartkeyAdapterTest` | Chạy tự động |
| Làm sạch nhật ký không lộ dữ liệu nhạy cảm | `LogRedactorTest` | Chạy tự động |
| SemVer, kênh Stable/Beta, parser GitHub Releases, SHA-256 | `UpdateCheckerTest` | Chạy tự động |

## 2. Kiểm thử thủ công trên Samsung Galaxy S24 Ultra (Chờ thực hiện)
| Mã TC | Kịch bản | Tiêu chí đạt | Trạng thái |
| --- | --- | --- | --- |
| TC-HW-01 | Cấp quyền BLE & Notification trên One UI | Không lỗi thiếu quyền / FGS exception | Chưa thử trên máy thật |
| TC-HW-02 | Tắt màn hình 5p / 30p / 2h (pin Unrestricted) | Dịch vụ `connectedDevice` không bị kill | Chưa thử trên máy thật |
| TC-HW-03 | Kịch bản mô phỏng tiến gần / đi xa / vùng biên | Không ping-pong, log ghi chính xác | Chưa thử trên máy thật |
| TC-HW-04 | Kiểm tra cập nhật GitHub Releases + SHA-256 | Hiển thị changelog & xác nhận cài đặt Android | Chưa thử trên máy thật |
| TC-HW-05 | Mở khóa thật trên xe Honda | **Chưa tích hợp** — chờ SDK/giao thức chính thức | Chưa tích hợp |
