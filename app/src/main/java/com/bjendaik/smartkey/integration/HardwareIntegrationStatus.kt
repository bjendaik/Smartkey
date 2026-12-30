package com.bjendaik.smartkey.integration

object HardwareIntegrationRequirements {
    val missingItems: List<String> = listOf(
        "Tài liệu GATT Service / Characteristic UUID chính thức từ nhà sản xuất",
        "Đặc tả giao thức xác thực hợp lệ (Challenge-Response / HMAC / Encryption)",
        "Cơ chế cấp phát hoặc nhập khóa phiên/mã PIN hợp lệ của chủ xe",
        "Quyền tích hợp / SDK / API Android được nhà phát triển Smartkey F pro cho phép",
        "Đặc tả trạng thái vận hành xe để chặn tuyệt đối Auto Unlock khi xe đang chạy"
    )
}
