package com.bjendaik.smartkey.integration

object HardwareIntegrationRequirements {
    val verifiedItems: List<String> = listOf(
        "Service UUID: 66400001-B5A3-F393-E0A9-E50E24DCCA9E",
        "RX Characteristic (Write): 66400002-B5A3-F393-E0A9-E50E24DCCA9E",
        "TX Characteristic (Notify): 66400003-B5A3-F393-E0A9-E50E24DCCA9E",
        "CCCD Descriptor: 0x2902 (đăng ký lắng nghe thụ động TX)"
    )

    val missingItems: List<String> = listOf(
        "Đặc tả giao thức xác thực hợp lệ (Challenge-Response / HMAC / Encryption)",
        "Đặc tả cấu trúc khung lệnh được nhà sản xuất cho phép (KHÔNG gửi lệnh thử nghiệm chưa xác minh vào RX)",
        "Cơ chế cấp phát hoặc nhập khóa phiên/mã PIN hợp lệ của chủ xe",
        "Quyền tích hợp / SDK / API Android được nhà phát triển Smartkey F pro hỗ trợ",
        "Đặc tả trạng thái vận hành xe để chặn tuyệt đối Auto Unlock khi xe đang chạy"
    )
}
