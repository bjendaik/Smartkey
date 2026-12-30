package com.bjendaik.smartkey.data

import android.content.Context
import com.bjendaik.smartkey.autounlock.AutoUnlockConfig
import com.bjendaik.smartkey.device.RegisteredDevice
import com.bjendaik.smartkey.update.UpdateChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stores non-sensitive user preferences only.
 * Secrets/credentials MUST use [com.bjendaik.smartkey.security.KeystoreCredentialStore].
 */
class SettingsRepository(context: Context, defaultSimulation: Boolean = true) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load(defaultSimulation))
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun current(): AppSettings = _settings.value

    fun update(transform: (AppSettings) -> AppSettings): AppSettings {
        val next = transform(_settings.value).let { s ->
            s.copy(autoUnlockConfig = s.autoUnlockConfig.normalized())
        }
        _settings.value = next
        save(next)
        return next
    }

    private fun load(defaultSimulation: Boolean): AppSettings {
        val address = prefs.getString(KEY_DEV_ADDR, null)
        val device = if (!address.isNullOrBlank()) {
            RegisteredDevice(
                address = address,
                displayName = prefs.getString(KEY_DEV_NAME, null) ?: "Smartkey BLE",
                vehicleName = prefs.getString(KEY_VEHICLE_NAME, null) ?: "Honda Smartkey",
                registeredAtMs = prefs.getLong(KEY_DEV_AT, System.currentTimeMillis()),
                companionAssociated = prefs.getBoolean(KEY_DEV_CDM, false)
            )
        } else null

        val theme = prefs.getString(KEY_THEME, null)
            ?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() }
            ?: ThemePreference.SYSTEM
        val lang = prefs.getString(KEY_LANG, null)
            ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
            ?: AppLanguage.VI
        val channel = prefs.getString(KEY_UPDATE_CHANNEL, null)
            ?.let { runCatching { UpdateChannel.valueOf(it) }.getOrNull() }
            ?: UpdateChannel.BETA

        return AppSettings(
            simulationMode = prefs.getBoolean(KEY_SIM_MODE, defaultSimulation),
            themePreference = theme,
            language = lang,
            updateChannel = channel,
            registeredDevice = device,
            simulateAuthFailure = prefs.getBoolean(KEY_SIM_AUTH_FAIL, false),
            simulateVehicleRunning = prefs.getBoolean(KEY_SIM_VEHICLE_RUNNING, false),
            autoUnlockConfig = AutoUnlockConfig(
                enabled = prefs.getBoolean(KEY_AU_ENABLED, true),
                autoLockEnabled = prefs.getBoolean(KEY_AU_LOCK_ENABLED, true),
                unlockRssiThreshold = prefs.getInt(KEY_AU_UNLOCK_RSSI, -65),
                lockRssiThreshold = prefs.getInt(KEY_AU_LOCK_RSSI, -82),
                rssiWindowSize = prefs.getInt(KEY_AU_WINDOW, 4),
                unlockDwellMs = prefs.getLong(KEY_AU_UNLOCK_DWELL, 1500L),
                lockDwellMs = prefs.getLong(KEY_AU_LOCK_DWELL, 3000L),
                cooldownMs = prefs.getLong(KEY_AU_COOLDOWN, 15_000L),
                requireScreenUnlocked = prefs.getBoolean(KEY_AU_SCREEN_UNLOCK, false),
                resumeOnBoot = prefs.getBoolean(KEY_AU_BOOT, false),
                snoozeUntilMs = prefs.getLong(KEY_AU_SNOOZE, 0L)
            ).normalized()
        )
    }

    private fun save(s: AppSettings) {
        val c = s.autoUnlockConfig.normalized()
        prefs.edit()
            .putBoolean(KEY_SIM_MODE, s.simulationMode)
            .putString(KEY_THEME, s.themePreference.name)
            .putString(KEY_LANG, s.language.name)
            .putString(KEY_UPDATE_CHANNEL, s.updateChannel.name)
            .putBoolean(KEY_SIM_AUTH_FAIL, s.simulateAuthFailure)
            .putBoolean(KEY_SIM_VEHICLE_RUNNING, s.simulateVehicleRunning)
            .putBoolean(KEY_AU_ENABLED, c.enabled)
            .putBoolean(KEY_AU_LOCK_ENABLED, c.autoLockEnabled)
            .putInt(KEY_AU_UNLOCK_RSSI, c.unlockRssiThreshold)
            .putInt(KEY_AU_LOCK_RSSI, c.lockRssiThreshold)
            .putInt(KEY_AU_WINDOW, c.rssiWindowSize)
            .putLong(KEY_AU_UNLOCK_DWELL, c.unlockDwellMs)
            .putLong(KEY_AU_LOCK_DWELL, c.lockDwellMs)
            .putLong(KEY_AU_COOLDOWN, c.cooldownMs)
            .putBoolean(KEY_AU_SCREEN_UNLOCK, c.requireScreenUnlocked)
            .putBoolean(KEY_AU_BOOT, c.resumeOnBoot)
            .putLong(KEY_AU_SNOOZE, c.snoozeUntilMs)
            .apply {
                if (s.registeredDevice != null) {
                    putString(KEY_DEV_ADDR, s.registeredDevice.address)
                    putString(KEY_DEV_NAME, s.registeredDevice.displayName)
                    putString(KEY_VEHICLE_NAME, s.registeredDevice.vehicleName)
                    putLong(KEY_DEV_AT, s.registeredDevice.registeredAtMs)
                    putBoolean(KEY_DEV_CDM, s.registeredDevice.companionAssociated)
                } else {
                    remove(KEY_DEV_ADDR)
                    remove(KEY_DEV_NAME)
                    remove(KEY_VEHICLE_NAME)
                    remove(KEY_DEV_AT)
                    remove(KEY_DEV_CDM)
                }
            }
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "my_smartkey_settings"
        const val KEY_SIM_MODE = "sim_mode"
        const val KEY_THEME = "theme"
        const val KEY_LANG = "lang"
        const val KEY_UPDATE_CHANNEL = "update_channel"
        const val KEY_SIM_AUTH_FAIL = "sim_auth_fail"
        const val KEY_SIM_VEHICLE_RUNNING = "sim_vehicle_running"
        const val KEY_AU_ENABLED = "au_enabled"
        const val KEY_AU_LOCK_ENABLED = "au_lock_enabled"
        const val KEY_AU_UNLOCK_RSSI = "au_unlock_rssi"
        const val KEY_AU_LOCK_RSSI = "au_lock_rssi"
        const val KEY_AU_WINDOW = "au_window"
        const val KEY_AU_UNLOCK_DWELL = "au_unlock_dwell"
        const val KEY_AU_LOCK_DWELL = "au_lock_dwell"
        const val KEY_AU_COOLDOWN = "au_cooldown"
        const val KEY_AU_SCREEN_UNLOCK = "au_screen_unlock"
        const val KEY_AU_BOOT = "au_boot"
        const val KEY_AU_SNOOZE = "au_snooze"
        const val KEY_DEV_ADDR = "dev_addr"
        const val KEY_DEV_NAME = "dev_name"
        const val KEY_VEHICLE_NAME = "dev_vehicle_name"
        const val KEY_DEV_AT = "dev_at"
        const val KEY_DEV_CDM = "dev_cdm"
    }
}
