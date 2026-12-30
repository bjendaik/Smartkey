package com.bjendaik.smartkey.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.le.ScanFilter
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import com.bjendaik.smartkey.bluetooth.SmartkeyBleProfile

/**
 * Fixes Alpha 2 CDM issues:
 * - Returns structured [CdmResult] instead of silently swallowing errors.
 * - Verifies existing association before calling `startObservingDevicePresence`.
 * - Extracts associated MAC cleanly from Android 12 vs 13+ callback Intents.
 * - Disassociates cleanly when the user removes a registered device.
 */
object CompanionDeviceBridge {

    sealed class CdmResult {
        data class Success(val message: String) : CdmResult()
        data class Failed(val reason: String) : CdmResult()
        data object Unsupported : CdmResult()
        data object NotAssociated : CdmResult()
    }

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

    fun extractAssociatedAddress(intent: Intent?): String? {
        if (intent == null) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val info = intent.getParcelableExtra(CompanionDeviceManager.EXTRA_ASSOCIATION, AssociationInfo::class.java)
            info?.deviceMacAddress?.toString()
        } else {
            @Suppress("DEPRECATION")
            val device = intent.getParcelableExtra<BluetoothDevice>(CompanionDeviceManager.EXTRA_DEVICE)
            device?.address
        }
    }

    @SuppressLint("MissingPermission")
    fun requestAssociation(
        context: Context,
        deviceAddress: String?,
        matchSmartkeyServiceUuid: Boolean = false,
        onIntentSender: (IntentSender) -> Unit,
        onAlreadyAssociated: (String) -> Unit = {},
        onError: (String) -> Unit
    ) {
        if (!isSupported(context)) {
            onError("Thiết bị không hỗ trợ CompanionDeviceManager.")
            return
        }
        if (!deviceAddress.isNullOrBlank() && isAssociated(context, deviceAddress)) {
            onAlreadyAssociated(deviceAddress)
            return
        }
        val cdm = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager
            ?: run {
                onError("Không truy cập được dịch vụ CompanionDeviceManager.")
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

    fun startObserving(context: Context, deviceAddress: String): CdmResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !isSupported(context)) {
            return CdmResult.Unsupported
        }
        if (!isAssociated(context, deviceAddress)) {
            return CdmResult.NotAssociated
        }
        val cdm = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager
            ?: return CdmResult.Failed("Không truy cập được CompanionDeviceManager.")
        return runCatching {
            cdm.startObservingDevicePresence(deviceAddress)
            CdmResult.Success("Đã bật theo dõi hiện diện CDM cho $deviceAddress.")
        }.getOrElse { e ->
            CdmResult.Failed("Không thể bật theo dõi CDM: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun stopObserving(context: Context, deviceAddress: String): CdmResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !isSupported(context)) {
            return CdmResult.Unsupported
        }
        val cdm = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager
            ?: return CdmResult.Failed("Không truy cập được CompanionDeviceManager.")
        return runCatching {
            cdm.stopObservingDevicePresence(deviceAddress)
            CdmResult.Success("Đã dừng theo dõi CDM.")
        }.getOrElse { e ->
            CdmResult.Failed("Lỗi dừng CDM: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun disassociate(context: Context, deviceAddress: String): CdmResult {
        if (!isSupported(context)) return CdmResult.Unsupported
        val cdm = context.getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager
            ?: return CdmResult.Failed("Không truy cập được CompanionDeviceManager.")
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val match = cdm.myAssociations.firstOrNull {
                    it.deviceMacAddress?.toString()?.equals(deviceAddress, ignoreCase = true) == true
                }
                if (match != null) {
                    cdm.disassociate(match.id)
                    CdmResult.Success("Đã hủy gắn CDM.")
                } else {
                    CdmResult.NotAssociated
                }
            } else {
                @Suppress("DEPRECATION")
                cdm.disassociate(deviceAddress)
                CdmResult.Success("Đã hủy gắn CDM.")
            }
        }.getOrElse { e ->
            CdmResult.Failed("Lỗi hủy gắn CDM: ${e.message ?: e.javaClass.simpleName}")
        }
    }
}
