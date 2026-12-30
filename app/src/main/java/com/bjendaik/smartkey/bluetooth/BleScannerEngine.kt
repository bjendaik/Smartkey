package com.bjendaik.smartkey.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid

class BleScannerEngine(
    private val context: Context,
    private val onDeviceDiscovered: (BleScanDevice) -> Unit,
    private val onError: (String) -> Unit
) {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private val scanner: BluetoothLeScanner? get() = adapter?.bluetoothLeScanner

    @Volatile
    private var scanning = false

    private val callback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val name = runCatching {
                if (BlePermissionManager.hasConnectPermission(context)) {
                    device.name ?: result.scanRecord?.deviceName
                } else {
                    result.scanRecord?.deviceName
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "BLE (${address.takeLast(5)})"

            val advertisedUuids = result.scanRecord?.serviceUuids
                ?.map { it.uuid.toString() }
                .orEmpty()

            onDeviceDiscovered(
                BleScanDevice(
                    address = address,
                    name = name,
                    rssi = result.rssi,
                    advertisedServiceUuids = advertisedUuids,
                    matchesServiceUuid = SmartkeyBleProfile.matchesServiceUuid(advertisedUuids),
                    matchesNamePrefix = SmartkeyBleProfile.matchesNamePrefix(name),
                    lastSeenMs = System.currentTimeMillis()
                )
            )
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            onError("Quét BLE thất bại (mã lỗi $errorCode)")
        }
    }

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true
    fun isScanning(): Boolean = scanning

    @SuppressLint("MissingPermission")
    fun startScan(
        filterAddress: String? = null,
        filterBySmartkeyService: Boolean = false,
        lowPower: Boolean = false
    ): Boolean {
        if (!BlePermissionManager.hasScanPermission(context)) {
            onError("Thiếu quyền BLUETOOTH_SCAN")
            return false
        }
        val activeScanner = scanner
        if (adapter?.isEnabled != true || activeScanner == null) {
            onError("Bluetooth đang tắt hoặc thiết bị không hỗ trợ BLE")
            return false
        }
        stopScan()

        val filters = buildList {
            if (!filterAddress.isNullOrBlank()) {
                add(ScanFilter.Builder().setDeviceAddress(filterAddress).build())
            } else if (filterBySmartkeyService) {
                add(
                    ScanFilter.Builder()
                        .setServiceUuid(ParcelUuid(SmartkeyBleProfile.SERVICE_UUID))
                        .build()
                )
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(
                if (lowPower) ScanSettings.SCAN_MODE_LOW_POWER
                else ScanSettings.SCAN_MODE_BALANCED
            )
            .build()

        return try {
            activeScanner.startScan(filters, settings, callback)
            scanning = true
            true
        } catch (e: SecurityException) {
            onError("Không đủ quyền quét BLE: ${e.message}")
            false
        } catch (e: Exception) {
            onError("Không thể khởi động quét BLE: ${e.message}")
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!scanning) return
        runCatching {
            if (BlePermissionManager.hasScanPermission(context)) {
                scanner?.stopScan(callback)
            }
        }
        scanning = false
    }
}
