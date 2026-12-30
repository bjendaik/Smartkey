package com.bjendaik.smartkey.service

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.os.Build
import androidx.annotation.RequiresApi
import com.bjendaik.smartkey.MySmartkeyApplication
import com.bjendaik.smartkey.bluetooth.BlePermissionManager
import com.bjendaik.smartkey.data.LogCategory
import com.bjendaik.smartkey.data.LogLevel

@RequiresApi(Build.VERSION_CODES.S)
class SmartkeyCompanionService : CompanionDeviceService() {

    private val coordinator by lazy { (application as MySmartkeyApplication).coordinator }

    @Deprecated("Deprecated in Android 13")
    override fun onDeviceAppeared(address: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            handleAppeared(address)
        }
    }

    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val address = associationInfo.deviceMacAddress?.toString() ?: return
            handleAppeared(address)
        }
    }

    @Deprecated("Deprecated in Android 13")
    override fun onDeviceDisappeared(address: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            coordinator.onCompanionPresence(address, appeared = false)
        }
    }

    override fun onDeviceDisappeared(associationInfo: AssociationInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val address = associationInfo.deviceMacAddress?.toString() ?: return
            coordinator.onCompanionPresence(address, appeared = false)
        }
    }

    private fun handleAppeared(address: String) {
        coordinator.onCompanionPresence(address, appeared = true)
        if (coordinator.settingsRepo.current().simulationMode) return
        val hasBt = BlePermissionManager.hasConnectPermission(this) || BlePermissionManager.hasScanPermission(this)
        if (!hasBt) {
            coordinator.logStore.record(
                LogLevel.WARNING,
                LogCategory.BLUETOOTH,
                "CDM đánh thức nhưng thiếu quyền",
                "Không thể khởi chạy ForegroundService connectedDevice khi chưa cấp quyền Bluetooth."
            )
            return
        }
        coordinator.startForegroundService()
    }
}
