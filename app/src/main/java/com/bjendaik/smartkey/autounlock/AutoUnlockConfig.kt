package com.bjendaik.smartkey.autounlock

enum class ProximityZone(val displayName: String) {
    OUT_OF_RANGE("Ngoài vùng phủ sóng"),
    FAR("Xa xe"),
    BOUNDARY("Vùng biên (Hysteresis)"),
    NEAR_UNLOCK("Gần xe (Vùng mở khóa)")
}

data class AutoUnlockConfig(
    val enabled: Boolean = true,
    val autoLockEnabled: Boolean = true,
    val unlockRssiThreshold: Int = -65,
    val lockRssiThreshold: Int = -82,
    val rssiWindowSize: Int = 4,
    val unlockDwellMs: Long = 1500L,
    val lockDwellMs: Long = 3000L,
    val cooldownMs: Long = 15_000L,
    val requireScreenUnlocked: Boolean = false,
    val resumeOnBoot: Boolean = false,
    val snoozeUntilMs: Long = 0L
) {
    companion object {
        const val MIN_HYSTERESIS_GAP_DB = 8
        const val MIN_RSSI_DB = -95
        const val MAX_RSSI_DB = -40
    }

    fun normalized(): AutoUnlockConfig {
        val unlockClamped = unlockRssiThreshold.coerceIn(MIN_RSSI_DB + MIN_HYSTERESIS_GAP_DB, MAX_RSSI_DB)
        val lockClamped = lockRssiThreshold.coerceIn(MIN_RSSI_DB, unlockClamped - MIN_HYSTERESIS_GAP_DB)
        return copy(
            unlockRssiThreshold = unlockClamped,
            lockRssiThreshold = lockClamped,
            rssiWindowSize = rssiWindowSize.coerceIn(1, 10),
            unlockDwellMs = unlockDwellMs.coerceIn(500L, 10_000L),
            lockDwellMs = lockDwellMs.coerceIn(1000L, 15_000L),
            cooldownMs = cooldownMs.coerceIn(0L, 120_000L)
        )
    }

    fun isSnoozed(nowMs: Long = System.currentTimeMillis()): Boolean = snoozeUntilMs > nowMs
}
