package com.bjendaik.smartkey.device

enum class VehicleProtectionState(val displayName: String) {
    UNKNOWN("Không rõ"),
    ARMED_LOCKED("Đang khóa & bảo vệ"),
    UNLOCKED_READY("Đã mở khóa (sẵn sàng)"),
    RUNNING("Xe đang vận hành")
}

data class DeviceCapabilities(
    val supportsAutoUnlock: Boolean = false,
    val supportsProtectionStatus: Boolean = false,
    val supportsAntiRobbery: Boolean = false,
    val supportsVibrationAlert: Boolean = false,
    val supportsFindCar: Boolean = false,
    val supportsOpenTrunk: Boolean = false,
    val supportsRssiCalibration: Boolean = false,
    val supportsBatteryTelemetry: Boolean = false
)

data class RegisteredDevice(
    val address: String,
    val displayName: String,
    val vehicleName: String = "Honda Smartkey",
    val registeredAtMs: Long = System.currentTimeMillis(),
    val companionAssociated: Boolean = false
)

data class HardwareStatusSnapshot(
    val connected: Boolean = false,
    val protectionState: VehicleProtectionState = VehicleProtectionState.UNKNOWN,
    val batteryVoltageText: String? = null,
    val remoteBatteryText: String? = null,
    val firmwareVersion: String? = null,
    val lastUpdatedMs: Long = System.currentTimeMillis()
)
