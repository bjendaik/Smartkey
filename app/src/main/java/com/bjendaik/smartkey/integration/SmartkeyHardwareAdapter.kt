package com.bjendaik.smartkey.integration

import com.bjendaik.smartkey.device.DeviceCapabilities
import com.bjendaik.smartkey.device.HardwareStatusSnapshot
import com.bjendaik.smartkey.device.VehicleProtectionState
import com.bjendaik.smartkey.security.AuthResult

/**
 * Hardware integration contract strictly decoupled from UI and Auto Unlock logic.
 *
 * Implementations MUST only control real anti-theft hardware using an official
 * manufacturer SDK, API, or authorized authenticated BLE protocol.
 */
interface SmartkeyHardwareAdapter {
    val adapterId: String
    val displayName: String

    /** True only for a real authorized manufacturer implementation or the isolated simulation mock. */
    val isAuthorizedForCommands: Boolean

    /** True when operating purely in simulation without sending real BLE commands. */
    val isSimulation: Boolean

    suspend fun connect(deviceAddress: String): HardwareResult<Unit>
    suspend fun disconnect()
    suspend fun authenticate(deviceAddress: String, forceRefresh: Boolean = false): AuthResult
    fun hasValidSession(deviceAddress: String, nowMs: Long = System.currentTimeMillis()): Boolean
    suspend fun readStatus(deviceAddress: String): HardwareResult<HardwareStatusSnapshot>
    suspend fun requestUnlock(deviceAddress: String): HardwareResult<Unit>
    suspend fun requestLock(deviceAddress: String): HardwareResult<Unit>
    suspend fun getProtectionState(deviceAddress: String): VehicleProtectionState
    fun getCapabilities(): DeviceCapabilities
    fun clearSession()
}

sealed class HardwareResult<out T> {
    data class Success<T>(val value: T, val message: String = "") : HardwareResult<T>()
    data class Failure(val reason: String) : HardwareResult<Nothing>()
    data class Unsupported(val reason: String) : HardwareResult<Nothing>()
}
