package com.bjendaik.smartkey.integration

import com.bjendaik.smartkey.device.HardwareStatusSnapshot
import com.bjendaik.smartkey.device.VehicleProtectionState
import com.bjendaik.smartkey.security.AuthResult
import com.bjendaik.smartkey.security.OwnerCredentials

/**
 * Complete specification for an authorized Smartkey BLE protocol.
 *
 * Notice that [setProtectCommandCode] and [verifiedUnlockCommandCode] are explicitly SEPARATE:
 * we NEVER assume `setProtect` maps directly to Honda Smartkey unlock until verified on real hardware.
 */
interface SmartkeyProtocolSpec {
    val specId: String
    val displayName: String

    /** True ONLY when backed by a verified, manufacturer-authorized specification. */
    val isVerifiedForRealHardware: Boolean

    /** True when strictly for local simulation testing. */
    val isSimulationOnly: Boolean

    val frameSpec: ProtocolFrameSpec

    val logOnCommandCode: Int
    val readStatusCommandCode: Int
    val setProtectCommandCode: Int

    /**
     * Separate command code for Honda unlock (null until verified).
     * Never inferred from [setProtectCommandCode] unless [setProtectVerifiedAsHondaUnlock] is true.
     */
    val verifiedUnlockCommandCode: Int?
    val setProtectVerifiedAsHondaUnlock: Boolean

    fun encodeLogOnPayload(credentials: OwnerCredentials): ByteArray
    fun encodeSetProtectPayload(enableProtect: Boolean): ByteArray
    fun parseLogOnResponse(commandCode: Int, payload: ByteArray): AuthResult
    fun parseStatusResponse(commandCode: Int, payload: ByteArray): HardwareStatusSnapshot?
    fun parseProtectResponse(commandCode: Int, payload: ByteArray): Boolean
}

data class SetProtectStatus(
    val protectionState: VehicleProtectionState,
    val verifiedAsHondaUnlock: Boolean
)
