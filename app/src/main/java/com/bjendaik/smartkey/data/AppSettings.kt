package com.bjendaik.smartkey.data

import com.bjendaik.smartkey.autounlock.AutoUnlockConfig
import com.bjendaik.smartkey.device.RegisteredDevice
import com.bjendaik.smartkey.update.UpdateChannel

enum class ThemePreference(val displayName: String) {
    SYSTEM("Theo hệ thống"),
    DARK("Tối (Dark Mode)"),
    LIGHT("Sáng (Light Mode)")
}

enum class AppLanguage(val tag: String, val displayName: String) {
    VI("vi", "Tiếng Việt"),
    EN("en", "English (sắp hỗ trợ đầy đủ)")
}

data class AppSettings(
    val simulationMode: Boolean = true,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val language: AppLanguage = AppLanguage.VI,
    val updateChannel: UpdateChannel = UpdateChannel.BETA,
    val autoUnlockConfig: AutoUnlockConfig = AutoUnlockConfig(),
    val registeredDevice: RegisteredDevice? = null,
    val simulateAuthFailure: Boolean = false,
    val simulateVehicleRunning: Boolean = false
)
