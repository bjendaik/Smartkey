package com.bjendaik.smartkey.security

enum class AuthSessionState(val displayName: String) {
    UNAUTHENTICATED("Chưa xác thực"),
    AUTHENTICATING("Đang xác thực"),
    AUTHENTICATED("Đã xác thực"),
    SESSION_EXPIRED("Phiên đã hết hạn"),
    FAILED("Xác thực thất bại"),
    LOCKED_OUT("Tạm khóa thử lại"),
    NOT_CONFIGURED("Thiếu đặc tả giao thức hãng")
}

sealed class AuthResult {
    data class Authenticated(val sessionRefMasked: String, val expiresAtMs: Long) : AuthResult()
    data class Failed(val reason: String) : AuthResult()
    data class ProtocolNotConfigured(val missingItems: List<String>) : AuthResult()
}

data class OwnerCredentials(
    val account: String,
    val pin: String
)

data class AuthUiSnapshot(
    val state: AuthSessionState = AuthSessionState.UNAUTHENTICATED,
    val hasStoredCredentials: Boolean = false,
    val maskedAccount: String? = null,
    val sessionRefMasked: String? = null,
    val sessionExpiresAtMs: Long = 0L,
    val failedAttempts: Int = 0,
    val maxAttemptsBeforeLockout: Int = AuthenticationManager.DEFAULT_MAX_ATTEMPTS,
    val lockoutUntilMs: Long = 0L,
    val lastMessage: String = "Chưa đăng nhập phiên xác thực"
) {
    fun lockoutRemainingSec(nowMs: Long = System.currentTimeMillis()): Int {
        if (lockoutUntilMs <= nowMs) return 0
        return ((lockoutUntilMs - nowMs + 999L) / 1000L).toInt()
    }
}
