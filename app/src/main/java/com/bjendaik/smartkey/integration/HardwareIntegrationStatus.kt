package com.bjendaik.smartkey.integration

object HardwareIntegrationRequirements {
    val verifiedItems: List<String> = listOf(
        "Service UUID: 66400001-B5A3-F393-E0A9-E50E24DCCA9E",
        "RX Characteristic (Write): 66400002-B5A3-F393-E0A9-E50E24DCCA9E",
        "TX Characteristic (Notify): 66400003-B5A3-F393-E0A9-E50E24DCCA9E",
        "CCCD Descriptor: 0x2902 (đăng ký lắng nghe thụ động TX)",
        "Kiến trúc luồng đã xác minh: eventConnect → logon → Protocol.logOn → generateCmd → calculateCRC → writeRX → onCharacteristicChanged → eventReceived",
        "Nhóm lệnh đã nhận diện ở mức tên gọi: sendCommandReadStatus, sendSetProtect"
    )

    val missingItems: List<String> = listOf(
        "Cấu trúc khung byte chính thức (header, footer, độ dài, thứ tự byte endianness)",
        "Giá trị opcode chính xác cho logOn, readStatus, setProtect (chưa tự suy đoán hoặc thử gửi)",
        "Thuật toán CRC chính thức (polynomial, init, xorOut, reflect) và định dạng băm/mã hóa xác thực",
        "Định dạng payload tài khoản/PIN, thời gian hết hạn phiên và mã lỗi phản hồi",
        "Xác minh thực tế trên phần cứng xem setProtect có tương đương mở khóa Smartkey Honda hay không",
        "Trạng thái xe đang vận hành để chặn tuyệt đối Auto Unlock khi xe đang chạy"
    )
}
