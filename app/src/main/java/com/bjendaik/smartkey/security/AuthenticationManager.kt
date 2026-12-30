package com.bjendaik.smartkey.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Independent owner authentication and session lifecycle manager.
 *
 * Security properties:
 * - Stores owner account and PIN exclusively through [SecretStorage] (Android Keystore AES-GCM).
 * - Never exposes plaintext credentials in state, logs, or exceptions.
 * - Tracks session expiration ([AuthSessionState.SESSION_EXPIRED]).
 * - Tracks consecutive failed attempts and applies exponential lockout to prevent continuous retries.
 */
class AuthenticationManager(
    private val secretStorage: SecretStorage,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val maxAttemptsBeforeLockout: Int = DEFAULT_MAX_ATTEMPTS,
    private val baseLockoutMs: Long = DEFAULT_BASE_LOCKOUT_MS,
    private val maxLockoutMs: Long = DEFAULT_MAX_LOCKOUT_MS
) {
    private val _snapshot = MutableStateFlow(loadInitialSnapshot())
    val snapshot: StateFlow<AuthUiSnapshot> = _snapshot.asStateFlow()

    private var activeDeviceAddress: String? = null
    private var sessionExpiresAtMs: Long = 0L

    fun saveCredentials(account: String, pin: String): Result<Unit> {
        val cleanAccount = account.trim()
        val cleanPin = pin.trim()
        if (cleanAccount.isEmpty()) {
            return Result.failure(IllegalArgumentException("Vui lòng nhập tài khoản."))
        }
        if (cleanPin.length < 4) {
            return Result.failure(IllegalArgumentException("Mã PIN cần ít nhất 4 ký tự."))
        }
        val okAcc = secretStorage.saveSecret(KEY_ACCOUNT, cleanAccount)
        val okPin = secretStorage.saveSecret(KEY_PIN, cleanPin)
        if (!okAcc || !okPin) {
            return Result.failure(IllegalStateException("Không thể mã hóa thông tin xác thực bằng Android Keystore."))
        }
        // Reset session whenever credentials change so new creds must be authenticated freshly.
        invalidateSession("Đã lưu thông tin xác thực (mã hóa Keystore). Vui lòng xác thực phiên mới.")
        _snapshot.update {
            it.copy(
                hasStoredCredentials = true,
                maskedAccount = maskAccount(cleanAccount)
            )
        }
        return Result.success(Unit)
    }

    fun readCredentialsForProtocol(): OwnerCredentials? {
        val account = secretStorage.readSecret(KEY_ACCOUNT)?.takeIf { it.isNotBlank() } ?: return null
        val pin = secretStorage.readSecret(KEY_PIN)?.takeIf { it.isNotBlank() } ?: return null
        return OwnerCredentials(account = account, pin = pin)
    }

    fun hasCredentials(): Boolean =
        secretStorage.hasSecret(KEY_ACCOUNT) && secretStorage.hasSecret(KEY_PIN)

    fun clearCredentials() {
        secretStorage.removeSecret(KEY_ACCOUNT)
        secretStorage.removeSecret(KEY_PIN)
        secretStorage.removeSecret(KEY_FAILED_ATTEMPTS)
        secretStorage.removeSecret(KEY_LOCKOUT_UNTIL)
        activeDeviceAddress = null
        sessionExpiresAtMs = 0L
        _snapshot.value = AuthUiSnapshot(
            state = AuthSessionState.UNAUTHENTICATED,
            hasStoredCredentials = false,
            maskedAccount = null,
            maxAttemptsBeforeLockout = maxAttemptsBeforeLockout,
            lastMessage = "Đã xóa thông tin xác thực khỏi Android Keystore."
        )
    }

    fun checkLockout(nowMs: Long = clock()): Boolean {
        val until = _snapshot.value.lockoutUntilMs
        if (until > nowMs) {
            _snapshot.update { it.copy(state = AuthSessionState.LOCKED_OUT) }
            return true
        }
        if (until != 0L && _snapshot.value.state == AuthSessionState.LOCKED_OUT) {
            _snapshot.update {
                it.copy(
                    state = AuthSessionState.UNAUTHENTICATED,
                    lockoutUntilMs = 0L,
                    lastMessage = "Đã hết thời gian tạm khóa. Bạn có thể thử xác thực lại."
                )
            }
            secretStorage.removeSecret(KEY_LOCKOUT_UNTIL)
        }
        return false
    }

    fun checkSessionState(deviceAddress: String?, nowMs: Long = clock()): AuthSessionState {
        if (checkLockout(nowMs)) return AuthSessionState.LOCKED_OUT
        val current = _snapshot.value.state
        if (current == AuthSessionState.AUTHENTICATED) {
            val sameDevice = deviceAddress != null && activeDeviceAddress.equals(deviceAddress, ignoreCase = true)
            if (!sameDevice || nowMs >= sessionExpiresAtMs) {
                activeDeviceAddress = null
                sessionExpiresAtMs = 0L
                _snapshot.update {
                    it.copy(
                        state = AuthSessionState.SESSION_EXPIRED,
                        sessionRefMasked = null,
                        sessionExpiresAtMs = 0L,
                        lastMessage = "Phiên xác thực đã hết hạn — cần xác thực lại."
                    )
                }
                return AuthSessionState.SESSION_EXPIRED
            }
        }
        return _snapshot.value.state
    }

    fun hasActiveSession(deviceAddress: String, nowMs: Long = clock()): Boolean {
        return checkSessionState(deviceAddress, nowMs) == AuthSessionState.AUTHENTICATED
    }

    fun canAttemptAuthentication(nowMs: Long = clock()): Boolean {
        return !checkLockout(nowMs)
    }

    /**
     * Executes an authentication call through the supplied [authenticateBlock],
     * enforcing lockout backoff, failure counting, and session state updates.
     */
    suspend fun authenticate(
        deviceAddress: String,
        requireStoredCredentials: Boolean,
        authenticateBlock: suspend (OwnerCredentials?) -> AuthResult
    ): AuthResult {
        val now = clock()
        if (checkLockout(now)) {
            val sec = _snapshot.value.lockoutRemainingSec(now)
            val msg = "Đang tạm khóa xác thực do thất bại nhiều lần. Vui lòng đợi ${sec}s."
            _snapshot.update { it.copy(lastMessage = msg) }
            return AuthResult.Failed(msg)
        }

        val creds = readCredentialsForProtocol()
        if (requireStoredCredentials && creds == null) {
            val msg = "Chưa nhập tài khoản và PIN của chủ xe."
            _snapshot.update {
                it.copy(
                    state = AuthSessionState.FAILED,
                    lastMessage = msg
                )
            }
            return AuthResult.Failed(msg)
        }

        _snapshot.update {
            it.copy(
                state = AuthSessionState.AUTHENTICATING,
                lastMessage = "Đang gửi yêu cầu xác thực..."
            )
        }

        return when (val result = authenticateBlock(creds)) {
            is AuthResult.Authenticated -> {
                activeDeviceAddress = deviceAddress
                sessionExpiresAtMs = result.expiresAtMs
                persistFailureState(attempts = 0, lockoutUntilMs = 0L)
                _snapshot.update {
                    it.copy(
                        state = AuthSessionState.AUTHENTICATED,
                        sessionRefMasked = result.sessionRefMasked,
                        sessionExpiresAtMs = result.expiresAtMs,
                        failedAttempts = 0,
                        lockoutUntilMs = 0L,
                        lastMessage = "Xác thực thành công (phiên ${result.sessionRefMasked})"
                    )
                }
                result
            }
            is AuthResult.Failed -> {
                val nextAttempts = _snapshot.value.failedAttempts + 1
                val lockoutUntil = if (nextAttempts >= maxAttemptsBeforeLockout) {
                    val exponent = (nextAttempts - maxAttemptsBeforeLockout).coerceIn(0, 4)
                    val duration = (baseLockoutMs shl exponent).coerceAtMost(maxLockoutMs)
                    clock() + duration
                } else {
                    0L
                }
                activeDeviceAddress = null
                sessionExpiresAtMs = 0L
                persistFailureState(nextAttempts, lockoutUntil)
                val nextState = if (lockoutUntil > 0L) AuthSessionState.LOCKED_OUT else AuthSessionState.FAILED
                val message = if (lockoutUntil > 0L) {
                    val sec = ((lockoutUntil - clock() + 999L) / 1000L).coerceAtLeast(1L)
                    "Xác thực thất bại $nextAttempts lần. Tạm khóa ${sec}s để tránh thử lại liên tục."
                } else {
                    "${LogRedactor.sanitize(result.reason)} (lần $nextAttempts/$maxAttemptsBeforeLockout)"
                }
                _snapshot.update {
                    it.copy(
                        state = nextState,
                        sessionRefMasked = null,
                        sessionExpiresAtMs = 0L,
                        failedAttempts = nextAttempts,
                        lockoutUntilMs = lockoutUntil,
                        lastMessage = message
                    )
                }
                AuthResult.Failed(message)
            }
            is AuthResult.ProtocolNotConfigured -> {
                // Missing protocol spec is NOT counted as a wrong PIN/credential attempt.
                activeDeviceAddress = null
                sessionExpiresAtMs = 0L
                _snapshot.update {
                    it.copy(
                        state = AuthSessionState.NOT_CONFIGURED,
                        sessionRefMasked = null,
                        sessionExpiresAtMs = 0L,
                        lastMessage = "Thiếu đặc tả giao thức xác thực chính thức từ nhà sản xuất."
                    )
                }
                result
            }
        }
    }

    fun invalidateSession(reason: String = "Đã kết thúc phiên xác thực.") {
        activeDeviceAddress = null
        sessionExpiresAtMs = 0L
        _snapshot.update {
            if (it.state == AuthSessionState.LOCKED_OUT) it
            else it.copy(
                state = AuthSessionState.UNAUTHENTICATED,
                sessionRefMasked = null,
                sessionExpiresAtMs = 0L,
                lastMessage = reason
            )
        }
    }

    fun markProtocolNotConfigured(message: String = "Chưa có đặc tả giao thức xác thực chính thức từ nhà sản xuất.") {
        activeDeviceAddress = null
        sessionExpiresAtMs = 0L
        _snapshot.update {
            it.copy(
                state = AuthSessionState.NOT_CONFIGURED,
                sessionRefMasked = null,
                sessionExpiresAtMs = 0L,
                lastMessage = message
            )
        }
    }

    fun markSessionExpired(reason: String = "Phiên xác thực đã hết hạn.") {
        activeDeviceAddress = null
        sessionExpiresAtMs = 0L
        _snapshot.update {
            it.copy(
                state = AuthSessionState.SESSION_EXPIRED,
                sessionRefMasked = null,
                sessionExpiresAtMs = 0L,
                lastMessage = reason
            )
        }
    }

    fun resetLockoutForSimulation() {
        persistFailureState(0, 0L)
        _snapshot.update {
            it.copy(
                state = AuthSessionState.UNAUTHENTICATED,
                failedAttempts = 0,
                lockoutUntilMs = 0L,
                lastMessage = "Đã đặt lại bộ đếm thử lại mô phỏng."
            )
        }
    }

    private fun loadInitialSnapshot(): AuthUiSnapshot {
        val account = secretStorage.readSecret(KEY_ACCOUNT)
        val hasCreds = !account.isNullOrBlank() && secretStorage.hasSecret(KEY_PIN)
        val attempts = secretStorage.readSecret(KEY_FAILED_ATTEMPTS)?.toIntOrNull() ?: 0
        val lockoutUntil = secretStorage.readSecret(KEY_LOCKOUT_UNTIL)?.toLongOrNull() ?: 0L
        val lockedOut = lockoutUntil > clock()
        return AuthUiSnapshot(
            state = if (lockedOut) AuthSessionState.LOCKED_OUT else AuthSessionState.UNAUTHENTICATED,
            hasStoredCredentials = hasCreds,
            maskedAccount = account?.takeIf { it.isNotBlank() }?.let(::maskAccount),
            failedAttempts = attempts,
            maxAttemptsBeforeLockout = maxAttemptsBeforeLockout,
            lockoutUntilMs = if (lockedOut) lockoutUntil else 0L,
            lastMessage = when {
                lockedOut -> "Đang tạm khóa xác thực do thất bại nhiều lần."
                hasCreds -> "Đã lưu thông tin xác thực trong Android Keystore."
                else -> "Chưa nhập tài khoản và PIN của chủ xe."
            }
        )
    }

    private fun persistFailureState(attempts: Int, lockoutUntilMs: Long) {
        if (attempts <= 0) secretStorage.removeSecret(KEY_FAILED_ATTEMPTS)
        else secretStorage.saveSecret(KEY_FAILED_ATTEMPTS, attempts.toString())

        if (lockoutUntilMs <= 0L) secretStorage.removeSecret(KEY_LOCKOUT_UNTIL)
        else secretStorage.saveSecret(KEY_LOCKOUT_UNTIL, lockoutUntilMs.toString())
    }

    private fun maskAccount(account: String): String {
        return when {
            account.length <= 2 -> "*".repeat(account.length)
            account.length <= 5 -> "${account.take(1)}***${account.takeLast(1)}"
            else -> "${account.take(2)}***${account.takeLast(2)}"
        }
    }

    companion object {
        const val DEFAULT_MAX_ATTEMPTS = 3
        const val DEFAULT_BASE_LOCKOUT_MS = 30_000L
        const val DEFAULT_MAX_LOCKOUT_MS = 5 * 60_000L

        private const val KEY_ACCOUNT = "owner_account"
        private const val KEY_PIN = "owner_pin"
        private const val KEY_FAILED_ATTEMPTS = "auth_failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "auth_lockout_until_ms"
    }
}
