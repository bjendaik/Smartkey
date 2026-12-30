package com.bjendaik.smartkey.bluetooth

enum class BleConnectionState(val displayName: String) {
    DISCONNECTED("Chưa kết nối"),
    SCANNING("Đang quét BLE"),
    CONNECTING("Đang kết nối"),
    DISCOVERING_SERVICES("Đang khám phá dịch vụ"),
    CONNECTED("Đã kết nối GATT"),
    RECONNECTING("Đang tự kết nối lại")
}

data class BleScanDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val isRegistered: Boolean = false,
    val advertisedServiceUuids: List<String> = emptyList(),
    val matchesServiceUuid: Boolean = false,
    val matchesNamePrefix: Boolean = false,
    val lastSeenMs: Long = System.currentTimeMillis()
) {
    val isSmartkeyCandidate: Boolean get() = matchesServiceUuid || matchesNamePrefix
}

data class BleServiceSummary(
    val uuid: String,
    val characteristicCount: Int,
    val hasNotifyCharacteristic: Boolean,
    val isSmartkeyService: Boolean = false
)
