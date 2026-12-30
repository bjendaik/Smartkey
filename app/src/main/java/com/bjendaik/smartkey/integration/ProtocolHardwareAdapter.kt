package com.bjendaik.smartkey.integration

import com.bjendaik.smartkey.device.DeviceCapabilities
import com.bjendaik.smartkey.device.HardwareStatusSnapshot
import com.bjendaik.smartkey.device.VehicleProtectionState
import com.bjendaik.smartkey.security.AuthResult
import com.bjendaik.smartkey.security.AuthenticationManager

/**
 * Hardware adapter connecting [AuthenticationManager], [ProtocolFrameEncoder],
 * [ProtocolResponseParser], and [ProtocolTransportCoordinator] to a verified [SmartkeyProtocolSpec].
 *
 * SAFETY GUARANTEES:
 * - Fails closed when [protocolSpec] is null or not verified for real hardware (unless [allowSimulationSpec] is true).
 * - Never sends unverified packets to BLE RX (66400002).
 * - Never assumes `setProtect` equals Honda Smartkey unlock unless explicitly verified on hardware.
 */
class ProtocolHardwareAdapter(
    private val protocolSpec: SmartkeyProtocolSpec?,
    private val authManager: AuthenticationManager,
    private val transport: ProtocolTransportCoordinator?,
    private val allowSimulationSpec: Boolean = false
) : SmartkeyHardwareAdapter {

    private val encoder = ProtocolFrameEncoder(protocolSpec?.frameSpec)
    private val parser = ProtocolResponseParser(protocolSpec?.frameSpec)

    override val adapterId: String = protocolSpec?.specId ?: "protocol-unconfigured"
    override val displayName: String = when {
        protocolSpec == null -> "Chưa nạp đặc tả giao thức (Fail-closed)"
        protocolSpec.isSimulationOnly && allowSimulationSpec -> "${protocolSpec.displayName} (Mô phỏng)"
        protocolSpec.isVerifiedForRealHardware -> protocolSpec.displayName
        else -> "Đặc tả chưa xác minh (Fail-closed)"
    }

    override val isSimulation: Boolean
        get() = protocolSpec?.isSimulationOnly == true

    override val isAuthorizedForCommands: Boolean
        get() {
            val spec = protocolSpec ?: return false
            return if (spec.isSimulationOnly) allowSimulationSpec else spec.isVerifiedForRealHardware
        }

    override suspend fun connect(deviceAddress: String): HardwareResult<Unit> {
        if (!isAuthorizedForCommands) {
            return HardwareResult.Unsupported("Chưa có đặc tả giao thức hợp lệ để khởi tạo phiên lệnh.")
        }
        return HardwareResult.Success(Unit, "Đã sẵn sàng giao tiếp theo đặc tả ${protocolSpec?.specId}.")
    }

    override suspend fun disconnect() {
        transport?.cancelPending("Ngắt kết nối thiết bị")
        authManager.invalidateSession("Đã ngắt kết nối BLE — kết thúc phiên xác thực.")
    }

    override suspend fun authenticate(deviceAddress: String, forceRefresh: Boolean): AuthResult {
        val spec = protocolSpec
        val tx = transport
        if (spec == null || tx == null || !isAuthorizedForCommands) {
            authManager.markProtocolNotConfigured()
            return AuthResult.ProtocolNotConfigured(HardwareIntegrationRequirements.missingItems)
        }
        if (!forceRefresh && authManager.hasActiveSession(deviceAddress)) {
            val snap = authManager.snapshot.value
            return AuthResult.Authenticated(snap.sessionRefMasked ?: "ACTIVE", snap.sessionExpiresAtMs)
        }

        return authManager.authenticate(
            deviceAddress = deviceAddress,
            requireStoredCredentials = true
        ) authBlock@{ creds ->
            if (creds == null) {
                return@authBlock AuthResult.Failed("Chưa có thông tin tài khoản và PIN của chủ xe.")
            }
            val payload = spec.encodeLogOnPayload(creds)
            val encoded = encoder.encode(spec.logOnCommandCode, payload)
            val frame = when (encoded) {
                is ProtocolFrameEncoder.EncodeResult.Encoded -> encoded.bytes
                is ProtocolFrameEncoder.EncodeResult.NotConfigured ->
                    return@authBlock AuthResult.ProtocolNotConfigured(HardwareIntegrationRequirements.missingItems)
                is ProtocolFrameEncoder.EncodeResult.InvalidInput ->
                    return@authBlock AuthResult.Failed(encoded.reason)
            }
            when (val exchange = tx.sendAndAwaitResponse("logOn", frame)) {
                is ProtocolTransportCoordinator.ExchangeResult.Response -> {
                    when (val parsed = parser.parse(exchange.rawBytes)) {
                        is ProtocolResponseParser.ParseResult.Valid ->
                            spec.parseLogOnResponse(parsed.commandCode, parsed.payload)
                        is ProtocolResponseParser.ParseResult.ChecksumMismatch ->
                            AuthResult.Failed("Sai checksum CRC phản hồi xác thực.")
                        is ProtocolResponseParser.ParseResult.InvalidFrame ->
                            AuthResult.Failed("Phản hồi xác thực không hợp lệ: ${parsed.reason}")
                        is ProtocolResponseParser.ParseResult.NotConfigured ->
                            AuthResult.ProtocolNotConfigured(HardwareIntegrationRequirements.missingItems)
                    }
                }
                is ProtocolTransportCoordinator.ExchangeResult.Timeout ->
                    AuthResult.Failed("Quá thời gian chờ phản hồi xác thực từ bộ mạch.")
                is ProtocolTransportCoordinator.ExchangeResult.WriteFailed ->
                    AuthResult.Failed(exchange.reason)
                is ProtocolTransportCoordinator.ExchangeResult.Cancelled ->
                    AuthResult.Failed(exchange.reason)
            }
        }
    }

    override fun hasValidSession(deviceAddress: String, nowMs: Long): Boolean {
        return isAuthorizedForCommands && authManager.hasActiveSession(deviceAddress, nowMs)
    }

    override suspend fun readStatus(deviceAddress: String): HardwareResult<HardwareStatusSnapshot> {
        val spec = protocolSpec
        val tx = transport
        if (spec == null || tx == null || !isAuthorizedForCommands) {
            return HardwareResult.Unsupported("Chưa có đặc tả readStatus được xác minh.")
        }
        if (!authManager.hasActiveSession(deviceAddress)) {
            return HardwareResult.Failure("Phiên xác thực chưa hợp lệ hoặc đã hết hạn.")
        }
        val encoded = encoder.encode(spec.readStatusCommandCode)
        val frame = when (encoded) {
            is ProtocolFrameEncoder.EncodeResult.Encoded -> encoded.bytes
            else -> return HardwareResult.Failure("Không thể đóng gói yêu cầu readStatus.")
        }
        return when (val ex = tx.sendAndAwaitResponse("readStatus", frame)) {
            is ProtocolTransportCoordinator.ExchangeResult.Response -> {
                when (val parsed = parser.parse(ex.rawBytes)) {
                    is ProtocolResponseParser.ParseResult.Valid -> {
                        val snap = spec.parseStatusResponse(parsed.commandCode, parsed.payload)
                        if (snap != null) HardwareResult.Success(snap)
                        else HardwareResult.Failure("Không phân tích được trạng thái từ phản hồi.")
                    }
                    is ProtocolResponseParser.ParseResult.ChecksumMismatch ->
                        HardwareResult.Failure("Sai CRC khi đọc trạng thái thiết bị.")
                    is ProtocolResponseParser.ParseResult.InvalidFrame ->
                        HardwareResult.Failure(parsed.reason)
                    is ProtocolResponseParser.ParseResult.NotConfigured ->
                        HardwareResult.Unsupported(parsed.reason)
                }
            }
            is ProtocolTransportCoordinator.ExchangeResult.Timeout -> HardwareResult.Failure("Timeout đọc trạng thái thiết bị.")
            is ProtocolTransportCoordinator.ExchangeResult.WriteFailed -> HardwareResult.Failure(ex.reason)
            is ProtocolTransportCoordinator.ExchangeResult.Cancelled -> HardwareResult.Failure(ex.reason)
        }
    }

    /**
     * Explicit `setProtect` command — kept separate from Honda unlock unless verified on hardware.
     */
    suspend fun sendSetProtect(deviceAddress: String, protectEnabled: Boolean): HardwareResult<SetProtectStatus> {
        val spec = protocolSpec
        val tx = transport
        if (spec == null || tx == null || !isAuthorizedForCommands) {
            return HardwareResult.Unsupported("Chưa có đặc tả setProtect được xác minh.")
        }
        if (!authManager.hasActiveSession(deviceAddress)) {
            return HardwareResult.Failure("Cần xác thực hợp lệ trước khi gửi setProtect.")
        }
        val payload = spec.encodeSetProtectPayload(protectEnabled)
        val encoded = encoder.encode(spec.setProtectCommandCode, payload)
        val frame = when (encoded) {
            is ProtocolFrameEncoder.EncodeResult.Encoded -> encoded.bytes
            else -> return HardwareResult.Failure("Không thể đóng gói lệnh setProtect.")
        }
        return when (val ex = tx.sendAndAwaitResponse("setProtect", frame)) {
            is ProtocolTransportCoordinator.ExchangeResult.Response -> {
                when (val parsed = parser.parse(ex.rawBytes)) {
                    is ProtocolResponseParser.ParseResult.Valid -> {
                        if (spec.parseProtectResponse(parsed.commandCode, parsed.payload)) {
                            HardwareResult.Success(
                                SetProtectStatus(
                                    protectionState = if (protectEnabled) VehicleProtectionState.ARMED_LOCKED else VehicleProtectionState.UNLOCKED_READY,
                                    verifiedAsHondaUnlock = spec.setProtectVerifiedAsHondaUnlock
                                ),
                                message = if (protectEnabled) "Đã bật chế độ bảo vệ." else "Đã tắt chế độ bảo vệ."
                            )
                        } else {
                            HardwareResult.Failure("Thiết bị từ chối yêu cầu setProtect.")
                        }
                    }
                    is ProtocolResponseParser.ParseResult.ChecksumMismatch ->
                        HardwareResult.Failure("Sai CRC phản hồi setProtect.")
                    is ProtocolResponseParser.ParseResult.InvalidFrame ->
                        HardwareResult.Failure(parsed.reason)
                    is ProtocolResponseParser.ParseResult.NotConfigured ->
                        HardwareResult.Unsupported(parsed.reason)
                }
            }
            is ProtocolTransportCoordinator.ExchangeResult.Timeout -> HardwareResult.Failure("Timeout chờ phản hồi setProtect.")
            is ProtocolTransportCoordinator.ExchangeResult.WriteFailed -> HardwareResult.Failure(ex.reason)
            is ProtocolTransportCoordinator.ExchangeResult.Cancelled -> HardwareResult.Failure(ex.reason)
        }
    }

    override suspend fun requestUnlock(deviceAddress: String): HardwareResult<Unit> {
        val spec = protocolSpec
        if (spec == null || !isAuthorizedForCommands) {
            return HardwareResult.Unsupported("Từ chối mở khóa thật: chưa có đặc tả giao thức hợp lệ.")
        }
        if (!spec.setProtectVerifiedAsHondaUnlock && spec.verifiedUnlockCommandCode == null) {
            return HardwareResult.Unsupported(
                "Chưa xác minh mối liên hệ giữa setProtect và mở khóa Honda trên phần cứng thật."
            )
        }
        if (!authManager.hasActiveSession(deviceAddress)) {
            return HardwareResult.Failure("Phiên xác thực chưa hợp lệ hoặc đã hết hạn.")
        }
        return when (val protectRes = sendSetProtect(deviceAddress, protectEnabled = false)) {
            is HardwareResult.Success -> HardwareResult.Success(Unit, "Đã gửi yêu cầu mở khóa hợp lệ.")
            is HardwareResult.Failure -> protectRes
            is HardwareResult.Unsupported -> protectRes
        }
    }

    override suspend fun requestLock(deviceAddress: String): HardwareResult<Unit> {
        if (protocolSpec == null || !isAuthorizedForCommands) {
            return HardwareResult.Unsupported("Từ chối khóa thật: chưa có đặc tả giao thức hợp lệ.")
        }
        if (!authManager.hasActiveSession(deviceAddress)) {
            return HardwareResult.Failure("Phiên xác thực chưa hợp lệ hoặc đã hết hạn.")
        }
        return when (val protectRes = sendSetProtect(deviceAddress, protectEnabled = true)) {
            is HardwareResult.Success -> HardwareResult.Success(Unit, "Đã gửi yêu cầu bật bảo vệ hợp lệ.")
            is HardwareResult.Failure -> protectRes
            is HardwareResult.Unsupported -> protectRes
        }
    }

    override suspend fun getProtectionState(deviceAddress: String): VehicleProtectionState {
        return when (val res = readStatus(deviceAddress)) {
            is HardwareResult.Success -> res.value.protectionState
            else -> VehicleProtectionState.UNKNOWN
        }
    }

    override fun getCapabilities(): DeviceCapabilities {
        val spec = protocolSpec ?: return DeviceCapabilities()
        if (!isAuthorizedForCommands) return DeviceCapabilities()
        return DeviceCapabilities(
            supportsAutoUnlock = spec.setProtectVerifiedAsHondaUnlock || spec.verifiedUnlockCommandCode != null,
            supportsProtectionStatus = true,
            supportsRssiCalibration = false
        )
    }

    override fun clearSession() {
        transport?.cancelPending("Xóa phiên")
        authManager.invalidateSession()
    }
}
