package com.bjendaik.smartkey.device

import com.bjendaik.smartkey.data.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages the user's registered Smartkey BLE vehicle device.
 */
class DeviceManager(private val settingsRepository: SettingsRepository) {

    private val _registeredDevice = MutableStateFlow(settingsRepository.current().registeredDevice)
    val registeredDevice: StateFlow<RegisteredDevice?> = _registeredDevice.asStateFlow()

    fun register(device: RegisteredDevice) {
        _registeredDevice.value = device
        settingsRepository.update { it.copy(registeredDevice = device) }
    }

    fun updateVehicleName(name: String) {
        val current = _registeredDevice.value ?: return
        val updated = current.copy(vehicleName = name.trim().ifBlank { "Honda Smartkey" })
        _registeredDevice.value = updated
        settingsRepository.update { it.copy(registeredDevice = updated) }
    }

    fun markCompanionAssociated(associated: Boolean) {
        val current = _registeredDevice.value ?: return
        val updated = current.copy(companionAssociated = associated)
        _registeredDevice.value = updated
        settingsRepository.update { it.copy(registeredDevice = updated) }
    }

    fun remove() {
        _registeredDevice.value = null
        settingsRepository.update { it.copy(registeredDevice = null) }
    }
}
