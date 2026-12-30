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
 * Manages Bluetooth GATT lifecycle, service/characteristic discovery, RSSI polling,
 * notifications subscription, and safe disconnection.
 * Never writes undocumented/proprietary anti-theft characteristics.
 */
class BleGattClient(
    private val context: Context,
    private val onStateChanged: (BleConnectionState, String?) -> Unit,
    private val onRssiRead: (Int) -> Unit,
    private val onServicesDiscovered: (List<BleServiceSummary>) -> Unit,
    private val onNotificationReceived: (UUID, Int) -> Unit,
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
                    onStateChanged(BleConnectionState.DISCONNECTED, address)
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val address = gatt.device?.address
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val summaries = gatt.services.map { service ->
                    val hasNotify = service.characteristics.any { ch ->
                        (ch.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                            (ch.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                    }
                    BleServiceSummary(
                        uuid = service.uuid.toString(),
                        characteristicCount = service.characteristics.size,
                        hasNotifyCharacteristic = hasNotify
                    )
                }
                onServicesDiscovered(summaries)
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

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            // Only emits metadata (UUID + byte length), never logs raw potentially sensitive payloads
            onNotificationReceived(characteristic.uuid, value.size)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                val len = characteristic.value?.size ?: 0
                onNotificationReceived(characteristic.uuid, len)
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

    @SuppressLint("MissingPermission")
    fun enableNotification(serviceUuid: UUID, characteristicUuid: UUID): Boolean {
        val current = gatt ?: return false
        if (!BlePermissionManager.hasConnectPermission(context)) return false
        val ch = current.getService(serviceUuid)?.getCharacteristic(characteristicUuid) ?: return false
        val enabled = current.setCharacteristicNotification(ch, true)
        val cccd = ch.getDescriptor(CCCD_UUID) ?: return enabled
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            current.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            current.writeDescriptor(cccd)
        }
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

    private companion object {
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
