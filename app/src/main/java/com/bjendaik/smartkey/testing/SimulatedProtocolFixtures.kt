package com.bjendaik.smartkey.testing

import com.bjendaik.smartkey.device.HardwareStatusSnapshot
import com.bjendaik.smartkey.device.VehicleProtectionState
import com.bjendaik.smartkey.integration.ChecksumCalculator
import com.bjendaik.smartkey.integration.ProtocolFrameSpec
import com.bjendaik.smartkey.integration.SmartkeyProtocolSpec
import com.bjendaik.smartkey.security.AuthResult
import com.bjendaik.smartkey.security.OwnerCredentials

/**
 * ISOLATED SIMULATION-ONLY checksum (simple XOR).
 * NEVER use for real Smartkey hardware!
 */
object SimulationXorChecksum : ChecksumCalculator {
    override val algorithmName: String = "SIM-XOR-8"
    override val byteLength: Int = 1

    override fun calculate(data: ByteArray): ByteArray {
        var acc = 0
        for (b in data) acc = acc xor (b.toInt() and 0xFF)
        return byteArrayOf(acc.toByte())
    }
}

/**
 * ISOLATED SIMULATION-ONLY protocol specification used to unit-test
 * [com.bjendaik.smartkey.integration.ProtocolFrameEncoder],
 * [com.bjendaik.smartkey.integration.ProtocolResponseParser],
 * [com.bjendaik.smartkey.integration.ProtocolTransportCoordinator], and
 * [com.bjendaik.smartkey.integration.ProtocolHardwareAdapter] end-to-end.
 */
class SimulatedProtocolSpec(
    override val setProtectVerifiedAsHondaUnlock: Boolean = false,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : SmartkeyProtocolSpec {

    override val specId: String = "sim-protocol-v1"
    override val displayName: String = "Đặc tả giao thức mô phỏng"
    override val isVerifiedForRealHardware: Boolean = false
    override val isSimulationOnly: Boolean = true

    override val frameSpec: ProtocolFrameSpec = ProtocolFrameSpec(
        specId = "sim-frame-v1",
        header = byteArrayOf(0xAA.toByte(), 0x55.toByte()),
        footer = byteArrayOf(0x0D.toByte(), 0x0A.toByte()),
        checksumCalculator = SimulationXorChecksum,
        maxPayloadLength = 64,
        isSimulationOnly = true
    )

    override val logOnCommandCode: Int = 0x10
    override val readStatusCommandCode: Int = 0x20
    override val setProtectCommandCode: Int = 0x30
    override val verifiedUnlockCommandCode: Int? = null

    override fun encodeLogOnPayload(credentials: OwnerCredentials): ByteArray {
        return "${credentials.account.take(16)}:${credentials.pin.take(8)}".toByteArray(Charsets.UTF_8)
    }

    override fun encodeSetProtectPayload(enableProtect: Boolean): ByteArray {
        return byteArrayOf(if (enableProtect) 1 else 0)
    }

    override fun parseLogOnResponse(commandCode: Int, payload: ByteArray): AuthResult {
        if (commandCode != logOnCommandCode || payload.isEmpty()) {
            return AuthResult.Failed("Phản hồi xác thực mô phỏng không đúng mã lệnh.")
        }
        return if (payload[0].toInt() == 1) {
            AuthResult.Authenticated("SIM-PROTO", clock() + 5 * 60_000L)
        } else {
            AuthResult.Failed("Sai tài khoản hoặc mã PIN mô phỏng.")
        }
    }

    override fun parseStatusResponse(commandCode: Int, payload: ByteArray): HardwareStatusSnapshot? {
        if (commandCode != readStatusCommandCode || payload.isEmpty()) return null
        val state = when (payload[0].toInt()) {
            1 -> VehicleProtectionState.ARMED_LOCKED
            2 -> VehicleProtectionState.UNLOCKED_READY
            3 -> VehicleProtectionState.RUNNING
            else -> VehicleProtectionState.UNKNOWN
        }
        return HardwareStatusSnapshot(
            connected = true,
            protectionState = state,
            batteryVoltageText = "12,4V",
            remoteBatteryText = "3,2V",
            firmwareVersion = "SIM-PROTO-1",
            lastUpdatedMs = clock()
        )
    }

    override fun parseProtectResponse(commandCode: Int, payload: ByteArray): Boolean {
        return commandCode == setProtectCommandCode && payload.isNotEmpty() && payload[0].toInt() == 1
    }
}
