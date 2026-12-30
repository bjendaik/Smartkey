package com.bjendaik.smartkey.integration

import com.bjendaik.smartkey.device.DeviceCapabilities
import com.bjendaik.smartkey.device.HardwareStatusSnapshot
import com.bjendaik.smartkey.device.VehicleProtectionState
import com.bjendaik.smartkey.security.AuthResult

/**
 * Fail-closed adapter for real anti-theft hardware when official manufacturer documentation
 * or SDK has NOT yet been provided.
 *
 * NEVER spoofs, replays, or bypasses anti-theft authentication.
 * NEVER reports a fake unlock success.
 */
class AuthorizedHardwareAdapterStub : SmartkeyHardwareAdapter {

    override val adapterId: String = "authorized-hardware-stub"
    override val displayName: String = "Chưa tích hợp SDK/Giao thức hãng (Fail-closed)"
    override val isAuthorizedForCommands: Boolean = false
    override val isSimulation: Boolean = false

    override suspend fun connect(deviceAddress: String): HardwareResult<Unit> {
        return HardwareResult.Unsupported("Chỉ cho phép kết nối BLE GATT đọc RSSI; chưa có giao thức xác thực hãng.")
    }

    override suspend fun disconnect() = Unit

    override suspend fun authenticate(deviceAddress: String, forceRefresh: Boolean): AuthResult {
        return AuthResult.ProtocolNotConfigured(HardwareIntegrationRequirements.missingItems)
    }

    override fun hasValidSession(deviceAddress: String, nowMs: Long): Boolean = false

    override suspend fun readStatus(deviceAddress: String): HardwareResult<HardwareStatusSnapshot> {
        return HardwareResult.Unsupported("Chưa có đặc tả GATT để đọc trạng thái bảo vệ/điện áp xe.")
    }

    override suspend fun requestUnlock(deviceAddress: String): HardwareResult<Unit> {
        return HardwareResult.Unsupported(
            "Từ chối mở khóa thật: thiếu SDK/giao thức chính thức của nhà sản xuất."
        )
    }

    override suspend fun requestLock(deviceAddress: String): HardwareResult<Unit> {
        return HardwareResult.Unsupported(
            "Từ chối khóa thật: vui lòng dùng Smartkey F pro gốc hoặc remote vật lý."
        )
    }

    override suspend fun getProtectionState(deviceAddress: String): VehicleProtectionState {
        return VehicleProtectionState.UNKNOWN
    }

    override fun getCapabilities(): DeviceCapabilities = DeviceCapabilities()

    override fun clearSession() = Unit
}
