package com.bjendaik.smartkey.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.bjendaik.smartkey.autounlock.AutoUnlockConfig
import com.bjendaik.smartkey.bluetooth.BleScanDevice
import com.bjendaik.smartkey.data.ActivityLogEntry
import com.bjendaik.smartkey.data.AppLanguage
import com.bjendaik.smartkey.data.AppSettings
import com.bjendaik.smartkey.data.ThemePreference
import com.bjendaik.smartkey.device.RegisteredDevice
import com.bjendaik.smartkey.security.AuthUiSnapshot
import com.bjendaik.smartkey.service.RuntimeSnapshot
import com.bjendaik.smartkey.service.SmartkeyRuntimeCoordinator
import com.bjendaik.smartkey.testing.SimulationScenario
import com.bjendaik.smartkey.update.DownloadState
import com.bjendaik.smartkey.update.ReleaseInfo
import com.bjendaik.smartkey.update.UpdateChannel
import com.bjendaik.smartkey.update.UpdateCheckResult
import kotlinx.coroutines.flow.StateFlow

class SmartkeyViewModel(
    private val coordinator: SmartkeyRuntimeCoordinator
) : ViewModel() {

    val settings: StateFlow<AppSettings> = coordinator.settingsRepo.settings
    val runtime: StateFlow<RuntimeSnapshot> = coordinator.runtime
    val authSnapshot: StateFlow<AuthUiSnapshot> = coordinator.authSnapshot
    val registeredDevice: StateFlow<RegisteredDevice?> = coordinator.deviceManager.registeredDevice
    val scanDevices: StateFlow<List<BleScanDevice>> = coordinator.scanDevices
    val logs: StateFlow<List<ActivityLogEntry>> = coordinator.logStore.entries
    val simulatedRssi: StateFlow<Int?> = coordinator.simulatedRssi
    val simulatedScreenOff: StateFlow<Boolean> = coordinator.simulatedScreenOff
    val updateResult: StateFlow<UpdateCheckResult> = coordinator.updateResult
    val downloadState: StateFlow<DownloadState> = coordinator.downloadState

    fun saveOwnerCredentials(account: String, pin: String): Result<Unit> =
        coordinator.saveOwnerCredentials(account, pin)
    fun clearOwnerCredentials() = coordinator.clearOwnerCredentials()
    fun authenticateNow() = coordinator.authenticateNow()
    fun resetAuthLockoutForSimulation() = coordinator.resetAuthLockoutForSimulation()

    fun setSimulationMode(enabled: Boolean) = coordinator.setSimulationMode(enabled)
    fun toggleAutoUnlock(enabled: Boolean) = coordinator.toggleAutoUnlock(enabled)
    fun snoozeAutoUnlock(minutes: Int) = coordinator.snoozeAutoUnlock(minutes)
    fun updateAutoUnlockConfig(transform: (AutoUnlockConfig) -> AutoUnlockConfig) =
        coordinator.updateAutoUnlockConfig(transform)
    fun setTheme(theme: ThemePreference) = coordinator.setTheme(theme)
    fun setLanguage(language: AppLanguage) = coordinator.setLanguage(language)
    fun setUpdateChannel(channel: UpdateChannel) = coordinator.setUpdateChannel(channel)
    fun setSimulatedRssi(rssi: Int?) = coordinator.setSimulatedRssi(rssi)
    fun setSimulatedScreenOff(off: Boolean) = coordinator.setSimulatedScreenOff(off)
    fun setSimulatedAuthFailure(fail: Boolean) = coordinator.setSimulatedAuthFailure(fail)
    fun setSimulatedVehicleRunning(running: Boolean) = coordinator.setSimulatedVehicleRunning(running)
    fun runScenario(scenario: SimulationScenario) = coordinator.runScenario(scenario)
    fun toggleForegroundService(enable: Boolean) {
        if (enable) coordinator.startForegroundService() else coordinator.stopForegroundService()
    }
    fun startBleScan() = coordinator.startBleScan()
    fun stopBleScan() = coordinator.stopBleScan()
    fun setFilterBySmartkeyService(filter: Boolean) = coordinator.setFilterBySmartkeyService(filter)
    fun subscribeTxNotifications() = coordinator.subscribeTxNotifications()
    fun registerDevice(device: BleScanDevice) = coordinator.registerDevice(device)
    fun removeRegisteredDevice() = coordinator.removeRegisteredDevice()
    fun reconnectRegisteredDevice() = coordinator.reconnectRegisteredDevice()
    fun manualUnlock() = coordinator.manualUnlock()
    fun manualLock() = coordinator.manualLock()
    fun checkForUpdates() = coordinator.checkForUpdates()
    fun downloadUpdate(release: ReleaseInfo) = coordinator.downloadUpdate(release)
    fun installReadyUpdate(): Boolean = coordinator.installReadyUpdate()
    fun clearLogs() = coordinator.logStore.clear()
    fun exportLogsText(): String = coordinator.logStore.exportAsText()

    class Factory(private val coordinator: SmartkeyRuntimeCoordinator) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SmartkeyViewModel(coordinator) as T
        }
    }
}
