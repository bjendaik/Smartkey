package com.bjendaik.smartkey.data

enum class LogLevel { INFO, SUCCESS, WARNING, ERROR }

enum class LogCategory(val displayName: String) {
    BLUETOOTH("Bluetooth"),
    AUTO_UNLOCK("Auto Unlock"),
    AUTH("Xác thực"),
    SAFETY("An toàn"),
    UPDATE("Cập nhật"),
    SIMULATION("Mô phỏng"),
    SYSTEM("Hệ thống")
}

data class ActivityLogEntry(
    val id: String,
    val timestampMs: Long,
    val level: LogLevel,
    val category: LogCategory,
    val title: String,
    val details: String
)
