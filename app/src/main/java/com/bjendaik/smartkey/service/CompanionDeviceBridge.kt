package com.bjendaik.smartkey.service

import android.annotation.SuppressLint
import android.bluetooth.le.ScanFilter
import android.companion.AssociationRequest
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import com.bjendaik.smartkey.bluetooth.SmartkeyBleProfile

object CompanionDeviceBridge {

    fun isSupported(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)

    fun isAssociated(context: Context, deviceAddress: String?): Boolean {
        if (deviceAddress.isNullOrBlank() || !isSupported(context)) return false
        val cdm = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            cdm.myAssociations.any { it.deviceMacAddress?.toString()?.equals(deviceAddress, ignoreCase = true) == true }
        } else {
            @Suppress("DEPRECATION")
            cdm.associations.any { it.equals(deviceAddress, ignoreCase = true) }
        }
    }

    @SuppressLint("MissingPermission")
    fun requestAssociation(
        context: Context,
        deviceAddress: String?,
        matchSmartkeyServiceUuid: Boolean = false,
        onIntentSender: (IntentSender) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isSupported(context)) {
            onError("Thiết bị không hỗ trợ CompanionDeviceManager")
            return
        }
        val cdm = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager
            ?: run {
                onError("Không truy cập được CompanionDeviceManager")
                return
            }
        val scanFilterBuilder = ScanFilter.Builder()
        if (!deviceAddress.isNullOrBlank()) {
            scanFilterBuilder.setDeviceAddress(deviceAddress)
        } else if (matchSmartkeyServiceUuid) {
            scanFilterBuilder.setServiceUuid(ParcelUuid(SmartkeyBleProfile.SERVICE_UUID))
        }
        val filter = BluetoothLeDeviceFilter.Builder()
            .setScanFilter(scanFilterBuilder.build())
            .build()
        val request = AssociationRequest.Builder()
            .addDeviceFilter(filter)
            .setSingleDevice(!deviceAddress.isNullOrBlank())
            .build()

        val callback = object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) = onIntentSender(intentSender)

            @Deprecated("Deprecated in Android 13")
            override fun onDeviceFound(chooserLauncher: IntentSender) = onIntentSender(chooserLauncher)

            override fun onFailure(error: CharSequence?) {
                onError("Ghép nối CompanionDevice thất bại: ${error ?: "lỗi không rõ"}")
            }
        }
        runCatching { cdm.associate(request, callback, null) }
            .onFailure { onError("Lỗi khởi tạo CompanionDeviceManager: ${it.message}") }
    }

    fun startObserving(context: Context, deviceAddress: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !isSupported(context)) return false
        val cdm = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager ?: return false
        return runCatching {
            cdm.startObservingDevicePresence(deviceAddress)
            true
        }.getOrDefault(false)
    }

    fun stopObserving(context: Context, deviceAddress: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !isSupported(context)) return
        val cdm = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager ?: return
        runCatching { cdm.stopObservingDevicePresence(deviceAddress) }
    }
}
