package com.bjendaik.smartkey.security

enum class AuthSessionState(val displayName: String) {
    UNAUTHENTICATED("Chưa xác thực"),
    AUTHENTICATING("Đang xác thực"),
    AUTHENTICATED("Đã xác thực"),
    FAILED("Xác thực thất bại"),
    NOT_CONFIGURED("Thiếu giao thức/SDK hãng")
}

sealed class AuthResult {
    data class Authenticated(val sessionRefMasked: String, val expiresAtMs: Long) : AuthResult()
    data class Failed(val reason: String) : AuthResult()
    data class ProtocolNotConfigured(val missingItems: List<String>) : AuthResult()
}
