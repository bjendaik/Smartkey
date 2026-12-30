package com.bjendaik.smartkey.service

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.os.Build
import androidx.annotation.RequiresApi
import com.bjendaik.smartkey.MySmartkeyApplication

@RequiresApi(Build.VERSION_CODES.S)
class SmartkeyCompanionService : CompanionDeviceService() {

    private val coordinator by lazy { (application as MySmartkeyApplication).coordinator }

    @Deprecated("Deprecated in Android 13")
    override fun onDeviceAppeared(address: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            coordinator.onCompanionPresence(address, appeared = true)
            coordinator.startForegroundService()
        }
    }

    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val address = associationInfo.deviceMacAddress?.toString() ?: return
            coordinator.onCompanionPresence(address, appeared = true)
            coordinator.startForegroundService()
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
}
