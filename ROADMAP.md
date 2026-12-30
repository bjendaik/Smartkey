# Lộ trình phát triển (ROADMAP)

## Giai đoạn 1 — Nền tảng & Alpha (`v0.1.0-alpha.1`) ✅
- Kiến trúc 10 module MVVM, BLE Engine, Background Service (`connectedDevice` + CDM), Auto Unlock Engine, bảo mật Keystore & LogRedactor, chế độ Mô phỏng, UI Material 3 (Dark/Light), cập nhật GitHub Releases, CI/CD.

## Giai đoạn 2 — Kiểm thử thực địa S24 Ultra (`v0.1.x-beta`)
- Thu thập log đo độ ổn định chạy nền màn hình tắt (5p, 30p, 2h, Doze qua đêm) trên Samsung Galaxy S24 Ultra (One UI).
- Tinh chỉnh mặc định ngưỡng RSSI/dwell/window size theo môi trường bãi xe và túi quần.
- Cấu hình Release Keystore ổn định qua GitHub Actions Secrets.

## Giai đoạn 3 — Tích hợp phần cứng được nhà sản xuất cho phép (`v0.2.0`)
- Triển khai `SmartkeyHardwareAdapter` chính thức khi có tài liệu GATT UUID, giao thức xác thực và/hoặc SDK hợp lệ.
- Kiểm thử an toàn trên xe thật (giữ nguyên toàn bộ tính năng chống trộm & cảm biến nghiêng).
- Bổ sung kiểm tra trạng thái xe đang chạy để khóa tuyệt đối Auto Unlock khi vận hành.

## Giai đoạn 4 — Ổn định & Tiện ích nâng cao (`v1.0.0`)
- Quick Settings Tile & Widget màn hình chính.
- Hỗ trợ Wear OS (tùy chọn).
- Đa ngôn ngữ hoàn chỉnh (Việt/Anh) bằng Android string resources.
