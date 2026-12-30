package com.bjendaik.smartkey.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bjendaik.smartkey.MySmartkeyApplication
import com.bjendaik.smartkey.data.LogCategory
import com.bjendaik.smartkey.data.LogLevel

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext as? MySmartkeyApplication ?: return
        val settings = app.coordinator.settingsRepo.current()
        if (settings.autoUnlockConfig.resumeOnBoot && settings.autoUnlockConfig.enabled && settings.registeredDevice != null) {
            app.coordinator.logStore.record(
                LogLevel.INFO,
                LogCategory.SYSTEM,
                "Khôi phục sau khởi động",
                "Tự bật lại dịch vụ theo dõi BLE."
            )
            app.coordinator.startForegroundService()
        }
    }
}
