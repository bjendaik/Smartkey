package com.bjendaik.smartkey.testing

import com.bjendaik.smartkey.device.DeviceCapabilities
import com.bjendaik.smartkey.device.HardwareStatusSnapshot
import com.bjendaik.smartkey.device.VehicleProtectionState
import com.bjendaik.smartkey.integration.HardwareResult
import com.bjendaik.smartkey.integration.SmartkeyHardwareAdapter
import com.bjendaik.smartkey.security.AuthResult
import kotlinx.coroutines.delay
import java.security.SecureRandom

/**
 * Isolated simulation implementation of [SmartkeyHardwareAdapter].
 * Used strictly for local testing before official hardware integration is available.
 */
class SimulatedSmartkeyAdapter(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val simulatedLatencyMs: Long = 180L,
    private val sessionTtlMs: Long = 5 * 60_000L
) : SmartkeyHardwareAdapter {

    override val adapterId: String = "simulation-mock-v1"
    override val displayName: String = "Bộ mô phỏng Smartkey an toàn (Mock)"
    override val isAuthorizedForCommands: Boolean = true
    override val isSimulation: Boolean = true

    @Volatile
    var simulateAuthFailure: Boolean = false

    @Volatile
    var simulateDisconnected: Boolean = false

    @Volatile
    var simulateVehicleRunning: Boolean = false

    private var activeDeviceAddress: String? = null
    private var sessionExpiresAtMs: Long = 0L
    private var protectionState: VehicleProtectionState = VehicleProtectionState.ARMED_LOCKED
    private val random = SecureRandom()

    override suspend fun connect(deviceAddress: String): HardwareResult<Unit> {
        if (simulatedLatencyMs > 0L) delay(simulatedLatencyMs / 2)
        if (simulateDisconnected) {
            return HardwareResult.Failure("Mô phỏng: không thể kết nối tới thiết bị")
        }
        return HardwareResult.Success(Unit, "Đã kết nối thiết bị mô phỏng")
    }

    override suspend fun disconnect() {
        clearSession()
    }

    override suspend fun authenticate(deviceAddress: String, forceRefresh: Boolean): AuthResult {
        if (simulateDisconnected) {
            clearSession()
            return AuthResult.Failed("Mô phỏng: mất kết nối BLE khi xác thực")
        }
        if (!forceRefresh && hasValidSession(deviceAddress)) {
            return AuthResult.Authenticated("SIM-****-OK", sessionExpiresAtMs)
        }
        if (simulatedLatencyMs > 0L) delay(simulatedLatencyMs)
        if (simulateAuthFailure) {
            clearSession()
            return AuthResult.Failed("Mô phỏng: từ chối xác thực (sai phiên/challenge)")
        }
        val bytes = ByteArray(2)
        random.nextBytes(bytes)
        val suffix = bytes.joinToString("") { "%02X".format(it) }
        val expires = clock() + sessionTtlMs
        activeDeviceAddress = deviceAddress
        sessionExpiresAtMs = expires
        return AuthResult.Authenticated("SIM-$suffix", expires)
    }

    override fun hasValidSession(deviceAddress: String, nowMs: Long): Boolean {
        return !simulateDisconnected && activeDeviceAddress == deviceAddress && nowMs < sessionExpiresAtMs
    }

    override suspend fun readStatus(deviceAddress: String): HardwareResult<HardwareStatusSnapshot> {
        if (simulateDisconnected) {
            return HardwareResult.Failure("Mô phỏng: thiết bị ngoài vùng phủ sóng")
        }
        val effective = if (simulateVehicleRunning) VehicleProtectionState.RUNNING else protectionState
        return HardwareResult.Success(
            HardwareStatusSnapshot(
                connected = true,
                protectionState = effective,
                batteryVoltageText = "12,4V",
                remoteBatteryText = "3,2V",
                firmwareVersion = "SIM-1.0",
                lastUpdatedMs = clock()
            )
        )
    }

    override suspend fun requestUnlock(deviceAddress: String): HardwareResult<Unit> {
        if (simulateDisconnected) {
            return HardwareResult.Failure("Mô phỏng: mất kết nối khi gửi lệnh mở khóa")
        }
        if (simulateVehicleRunning) {
            return HardwareResult.Failure("An toàn: chặn mở khóa khi xe đang vận hành")
        }
        if (!hasValidSession(deviceAddress, clock())) {
            return HardwareResult.Failure("Từ chối: chưa có phiên xác thực hợp lệ")
        }
        if (simulatedLatencyMs > 0L) delay(simulatedLatencyMs / 2)
        protectionState = VehicleProtectionState.UNLOCKED_READY
        return HardwareResult.Success(Unit, "Mô phỏng mở khóa thành công (KHÔNG phải xe thật)")
    }

    override suspend fun requestLock(deviceAddress: String): HardwareResult<Unit> {
        if (simulateDisconnected) {
            return HardwareResult.Failure("Mô phỏng: mất kết nối khi gửi lệnh khóa")
        }
        if (!hasValidSession(deviceAddress, clock())) {
            return HardwareResult.Failure("Từ chối: chưa có phiên xác thực hợp lệ")
        }
        if (simulatedLatencyMs > 0L) delay(simulatedLatencyMs / 2)
        protectionState = VehicleProtectionState.ARMED_LOCKED
        return HardwareResult.Success(Unit, "Mô phỏng khóa bảo vệ thành công")
    }

    override suspend fun getProtectionState(deviceAddress: String): VehicleProtectionState {
        if (simulateDisconnected) return VehicleProtectionState.UNKNOWN
        return if (simulateVehicleRunning) VehicleProtectionState.RUNNING else protectionState
    }

    override fun getCapabilities(): DeviceCapabilities = DeviceCapabilities(
        supportsAutoUnlock = true,
        supportsProtectionStatus = true,
        supportsAntiRobbery = true,
        supportsVibrationAlert = true,
        supportsFindCar = true,
        supportsOpenTrunk = false,
        supportsRssiCalibration = true,
        supportsBatteryTelemetry = true
    )

    override fun clearSession() {
        activeDeviceAddress = null
        sessionExpiresAtMs = 0L
    }

    companion object {
        const val SIM_DEVICE_ADDRESS = "02:00:00:5A:4D:01"
        const val SIM_DEVICE_NAME = "Honda Smartkey (Mô phỏng)"
    }
}
