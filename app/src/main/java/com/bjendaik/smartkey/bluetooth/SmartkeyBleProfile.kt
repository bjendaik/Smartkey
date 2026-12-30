package com.bjendaik.smartkey.bluetooth

import java.util.UUID

/**
 * Verified BLE GATT profile for the aftermarket Smartkey hardware.
 *
 * SECURITY NOTES:
 * - No specific MAC address or individual unit serial is hardcoded here.
 * - Users always scan and explicitly choose their own device.
 * - Knowing GATT UUIDs only enables passive discovery, profile validation,
 *   RSSI monitoring, and read-only TX notification diagnostics.
 * - NO unverified or unauthorized commands are ever written to RX (66400002).
 */
object SmartkeyBleProfile {
    const val SERVICE_UUID_STRING = "66400001-B5A3-F393-E0A9-E50E24DCCA9E"
    const val RX_CHAR_UUID_STRING = "66400002-B5A3-F393-E0A9-E50E24DCCA9E"
    const val TX_CHAR_UUID_STRING = "66400003-B5A3-F393-E0A9-E50E24DCCA9E"
    const val CCCD_UUID_STRING = "00002902-0000-1000-8000-00805F9B34FB"

    /** Common advertisement prefix used as a non-authoritative discovery hint only. */
    const val DEVICE_NAME_PREFIX = "SA-BLE-"

    // Standard Android BluetoothGattCharacteristic property bitmasks (duplicated as constants for pure JVM tests)
    const val PROP_WRITE_NO_RESPONSE = 0x04
    const val PROP_WRITE = 0x08
    const val PROP_NOTIFY = 0x10
    const val PROP_INDICATE = 0x20

    val SERVICE_UUID: UUID = UUID.fromString(SERVICE_UUID_STRING)
    val RX_CHAR_UUID: UUID = UUID.fromString(RX_CHAR_UUID_STRING)
    val TX_CHAR_UUID: UUID = UUID.fromString(TX_CHAR_UUID_STRING)
    val CCCD_UUID: UUID = UUID.fromString(CCCD_UUID_STRING)

    fun matchesNamePrefix(deviceName: String?): Boolean {
        return !deviceName.isNullOrBlank() && deviceName.startsWith(DEVICE_NAME_PREFIX, ignoreCase = true)
    }

    fun matchesServiceUuid(advertisedUuids: List<String>): Boolean {
        return advertisedUuids.any { it.equals(SERVICE_UUID_STRING, ignoreCase = true) }
    }

    fun matchesDiscoveryHint(deviceName: String?, advertisedUuids: List<String>): Boolean {
        return matchesServiceUuid(advertisedUuids) || matchesNamePrefix(deviceName)
    }

    fun validate(services: List<GattServiceSnapshot>): ProfileValidationResult {
        val targetService = services.firstOrNull { it.uuid.equals(SERVICE_UUID_STRING, ignoreCase = true) }
            ?: return ProfileValidationResult(
                hasService = false,
                hasRxCharacteristic = false,
                rxWritable = false,
                hasTxCharacteristic = false,
                txNotifiable = false,
                hasTxCccd = false,
                summary = "Không tìm thấy Service UUID $SERVICE_UUID_STRING"
            )

        val rx = targetService.characteristics.firstOrNull { it.uuid.equals(RX_CHAR_UUID_STRING, ignoreCase = true) }
        val rxWritable = rx != null && ((rx.properties and (PROP_WRITE or PROP_WRITE_NO_RESPONSE)) != 0)

        val tx = targetService.characteristics.firstOrNull { it.uuid.equals(TX_CHAR_UUID_STRING, ignoreCase = true) }
        val txNotifiable = tx != null && ((tx.properties and (PROP_NOTIFY or PROP_INDICATE)) != 0)
        val hasTxCccd = tx?.descriptorUuids?.any { it.equals(CCCD_UUID_STRING, ignoreCase = true) } == true

        val complete = rxWritable && txNotifiable && hasTxCccd
        val summary = when {
            complete -> "Khớp đầy đủ GATT profile Smartkey (Service + RX Write + TX Notify + CCCD 0x2902). Chưa ghi lệnh RX vì chưa có đặc tả xác thực hãng."
            rx == null -> "Thiếu RX Characteristic ($RX_CHAR_UUID_STRING)"
            !rxWritable -> "RX Characteristic không có thuộc tính Write/WriteNoResponse"
            tx == null -> "Thiếu TX Characteristic ($TX_CHAR_UUID_STRING)"
            !txNotifiable -> "TX Characteristic không có thuộc tính Notify/Indicate"
            !hasTxCccd -> "TX Characteristic thiếu CCCD Descriptor (0x2902)"
            else -> "GATT profile chưa đầy đủ"
        }

        return ProfileValidationResult(
            hasService = true,
            hasRxCharacteristic = rx != null,
            rxWritable = rxWritable,
            hasTxCharacteristic = tx != null,
            txNotifiable = txNotifiable,
            hasTxCccd = hasTxCccd,
            summary = summary
        )
    }
}

data class GattCharacteristicSnapshot(
    val uuid: String,
    val properties: Int,
    val descriptorUuids: List<String> = emptyList()
)

data class GattServiceSnapshot(
    val uuid: String,
    val characteristics: List<GattCharacteristicSnapshot> = emptyList()
)

data class ProfileValidationResult(
    val hasService: Boolean,
    val hasRxCharacteristic: Boolean,
    val rxWritable: Boolean,
    val hasTxCharacteristic: Boolean,
    val txNotifiable: Boolean,
    val hasTxCccd: Boolean,
    val summary: String
) {
    val isCompleteMatch: Boolean
        get() = hasService && hasRxCharacteristic && rxWritable && hasTxCharacteristic && txNotifiable && hasTxCccd
}
