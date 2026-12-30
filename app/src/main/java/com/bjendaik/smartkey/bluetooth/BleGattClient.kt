package com.bjendaik.smartkey.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import java.util.UUID

/**
 * Manages Bluetooth GATT lifecycle, Smartkey profile validation, guarded RSSI polling,
 * and read-only TX CCCD (0x2902) notification diagnostics.
 *
 * Fixes Alpha 2 RSSI/reconnect issues:
 * - In-flight guard prevents overlapping `readRemoteRssi()` requests from dropping.
 * - Reports `onReadRemoteRssi` failures explicitly.
 * - Exposes `isAutoConnectPending()` so background LE autoConnect handles are not torn down.
 *
 * SAFETY: Never writes unverified or unauthorized commands to RX (66400002).
 */
class BleGattClient(
    private val context: Context,
    private val onStateChanged: (BleConnectionState, String?) -> Unit,
    private val onRssiRead: (Int) -> Unit,
    private val onServicesDiscovered: (List<BleServiceSummary>, ProfileValidationResult) -> Unit,
    private val onNotificationReceived: (UUID, ByteArray) -> Unit,
    private val onTxSubscriptionChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit
) {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val commandQueue = BleCommandQueue()

    private var gatt: BluetoothGatt? = null
    private var activeAddress: String? = null

    @Volatile
    private var autoConnectPending: Boolean = false

    @Volatile
    private var rssiReadInFlight: Boolean = false

    @Volatile
    private var lastRssiRequestAtMs: Long = 0L

    private val callback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val address = gatt.device?.address
            rssiReadInFlight = false
            if (status != BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_DISCONNECTED) {
                autoConnectPending = false
                onTxSubscriptionChanged(false)
                onStateChanged(BleConnectionState.DISCONNECTED, address)
                onError("Mất kết nối GATT (status=$status)")
                close()
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    autoConnectPending = false
                    onStateChanged(BleConnectionState.DISCOVERING_SERVICES, address)
                    if (BlePermissionManager.hasConnectPermission(context)) {
                        runCatching { gatt.discoverServices() }
                    }
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    onStateChanged(BleConnectionState.CONNECTING, address)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    autoConnectPending = false
                    onTxSubscriptionChanged(false)
                    onStateChanged(BleConnectionState.DISCONNECTED, address)
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val address = gatt.device?.address
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val snapshots = gatt.services.map { service ->
                    GattServiceSnapshot(
                        uuid = service.uuid.toString(),
                        characteristics = service.characteristics.map { ch ->
                            GattCharacteristicSnapshot(
                                uuid = ch.uuid.toString(),
                                properties = ch.properties,
                                descriptorUuids = ch.descriptors.map { it.uuid.toString() }
                            )
                        }
                    )
                }
                val validation = SmartkeyBleProfile.validate(snapshots)
                val summaries = gatt.services.map { service ->
                    val hasNotify = service.characteristics.any { ch ->
                        (ch.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                            (ch.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                    }
                    BleServiceSummary(
                        uuid = service.uuid.toString(),
                        characteristicCount = service.characteristics.size,
                        hasNotifyCharacteristic = hasNotify,
                        isSmartkeyService = service.uuid.toString().equals(SmartkeyBleProfile.SERVICE_UUID_STRING, ignoreCase = true)
                    )
                }
                onServicesDiscovered(summaries, validation)
                onStateChanged(BleConnectionState.CONNECTED, address)
            } else {
                onError("Khám phá GATT service thất bại (status=$status)")
                onStateChanged(BleConnectionState.CONNECTED, address)
            }
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            rssiReadInFlight = false
            if (status == BluetoothGatt.GATT_SUCCESS) {
                onRssiRead(rssi)
            } else {
                onError("Đọc RSSI thất bại (status=$status)")
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (descriptor.uuid.toString().equals(SmartkeyBleProfile.CCCD_UUID_STRING, ignoreCase = true) &&
                descriptor.characteristic?.uuid?.toString()?.equals(SmartkeyBleProfile.TX_CHAR_UUID_STRING, ignoreCase = true) == true
            ) {
                val ok = status == BluetoothGatt.GATT_SUCCESS
                onTxSubscriptionChanged(ok)
                if (!ok) {
                    onError("Đăng ký TX Notify CCCD 0x2902 thất bại (status=$status)")
                }
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            // Bytes are passed strictly to the protocol parser; callers must NEVER log raw contents.
            onNotificationReceived(characteristic.uuid, value.copyOf())
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                onNotificationReceived(characteristic.uuid, characteristic.value?.copyOf() ?: ByteArray(0))
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String, autoConnect: Boolean = true): Boolean {
        if (!BlePermissionManager.hasConnectPermission(context)) {
            onError("Thiếu quyền BLUETOOTH_CONNECT")
            return false
        }
        val adapter = bluetoothManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            onError("Bluetooth đang tắt")
            return false
        }
        close()
        return try {
            val device: BluetoothDevice = adapter.getRemoteDevice(address)
            activeAddress = address
            autoConnectPending = autoConnect
            onStateChanged(if (autoConnect) BleConnectionState.RECONNECTING else BleConnectionState.CONNECTING, address)
            gatt = device.connectGatt(context, autoConnect, callback, BluetoothDevice.TRANSPORT_LE)
            if (gatt == null) autoConnectPending = false
            gatt != null
        } catch (e: Exception) {
            autoConnectPending = false
            onError("Không thể kết nối GATT: ${e.message}")
            onStateChanged(BleConnectionState.DISCONNECTED, address)
            false
        }
    }

    /**
     * Reads remote RSSI with an in-flight guard and 4s stuck-request timeout.
     */
    @SuppressLint("MissingPermission")
    fun readRemoteRssi(nowMs: Long = System.currentTimeMillis()): Boolean {
        val current = gatt ?: return false
        if (!BlePermissionManager.hasConnectPermission(context)) return false
        if (rssiReadInFlight && (nowMs - lastRssiRequestAtMs) < RSSI_TIMEOUT_MS) {
            return false
        }
        rssiReadInFlight = true
        lastRssiRequestAtMs = nowMs
        val initiated = runCatching { current.readRemoteRssi() }.getOrDefault(false)
        if (!initiated) {
            rssiReadInFlight = false
        }
        return initiated
    }

    /**
     * Subscribes passively to TX characteristic (66400003) via standard CCCD descriptor (0x2902).
     * Does NOT send any command to RX characteristic (66400002).
     */
    @SuppressLint("MissingPermission")
    fun subscribeSmartkeyTxNotifications(): Boolean {
        val current = gatt ?: return false
        if (!BlePermissionManager.hasConnectPermission(context)) return false
        val service = current.getService(SmartkeyBleProfile.SERVICE_UUID) ?: return false
        val tx = service.getCharacteristic(SmartkeyBleProfile.TX_CHAR_UUID) ?: return false
        val localOk = current.setCharacteristicNotification(tx, true)
        val cccd = tx.getDescriptor(SmartkeyBleProfile.CCCD_UUID) ?: return false
        val writeOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            current.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            current.writeDescriptor(cccd)
        }
        return localOk && writeOk
    }

    @SuppressLint("MissingPermission")
    fun close() {
        val current = gatt
        gatt = null
        activeAddress = null
        autoConnectPending = false
        rssiReadInFlight = false
        if (current != null && BlePermissionManager.hasConnectPermission(context)) {
            runCatching { current.disconnect() }
            runCatching { current.close() }
        }
    }

    fun isAutoConnectPending(): Boolean = autoConnectPending && gatt != null
    fun currentAddress(): String? = activeAddress

    private companion object {
        const val RSSI_TIMEOUT_MS = 4_000L
    }
}
