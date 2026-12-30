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
 * Manages Bluetooth GATT lifecycle, Smartkey profile validation, RSSI polling,
 * and read-only TX CCCD (0x2902) notification diagnostics.
 *
 * SAFETY: Never writes unverified or unauthorized commands to RX (66400002).
 */
class BleGattClient(
    private val context: Context,
    private val onStateChanged: (BleConnectionState, String?) -> Unit,
    private val onRssiRead: (Int) -> Unit,
    private val onServicesDiscovered: (List<BleServiceSummary>, ProfileValidationResult) -> Unit,
    private val onNotificationReceived: (UUID, Int) -> Unit,
    private val onTxSubscriptionChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit
) {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val commandQueue = BleCommandQueue()

    private var gatt: BluetoothGatt? = null
    private var activeAddress: String? = null

    private val callback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val address = gatt.device?.address
            if (status != BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_DISCONNECTED) {
                onTxSubscriptionChanged(false)
                onStateChanged(BleConnectionState.DISCONNECTED, address)
                onError("Mất kết nối GATT (status=$status)")
                close()
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    onStateChanged(BleConnectionState.DISCOVERING_SERVICES, address)
                    if (BlePermissionManager.hasConnectPermission(context)) {
                        runCatching { gatt.discoverServices() }
                    }
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    onStateChanged(BleConnectionState.CONNECTING, address)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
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
            if (status == BluetoothGatt.GATT_SUCCESS) {
                onRssiRead(rssi)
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
            // Diagnostic metadata only — never log raw potentially sensitive auth payloads
            onNotificationReceived(characteristic.uuid, value.size)
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                onNotificationReceived(characteristic.uuid, characteristic.value?.size ?: 0)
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
            onStateChanged(BleConnectionState.CONNECTING, address)
            gatt = device.connectGatt(context, autoConnect, callback, BluetoothDevice.TRANSPORT_LE)
            gatt != null
        } catch (e: Exception) {
            onError("Không thể kết nối GATT: ${e.message}")
            onStateChanged(BleConnectionState.DISCONNECTED, address)
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun readRemoteRssi(): Boolean {
        val current = gatt ?: return false
        if (!BlePermissionManager.hasConnectPermission(context)) return false
        return runCatching { current.readRemoteRssi() }.getOrDefault(false)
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
        if (current != null && BlePermissionManager.hasConnectPermission(context)) {
            runCatching { current.disconnect() }
            runCatching { current.close() }
        }
    }

    fun currentAddress(): String? = activeAddress
}
