package com.bjendaik.smartkey.autounlock

import com.bjendaik.smartkey.device.VehicleProtectionState

sealed class AutoUnlockDecision {
    data class Hold(val zone: ProximityZone, val dwellProgress: Float, val reason: String) : AutoUnlockDecision()
    data class TriggerUnlock(val smoothedRssi: Int, val reason: String) : AutoUnlockDecision()
    data class TriggerLock(val smoothedRssi: Int, val reason: String) : AutoUnlockDecision()
    data class Blocked(val zone: ProximityZone, val reason: String) : AutoUnlockDecision()
}

/**
 * Independent Auto Unlock state machine.
 *
 * Security invariants:
 * - RSSI is ONLY a proximity trigger, NEVER identity authentication.
 * - Blocks unlock when vehicle is running or protection state is unknown in real mode.
 * - Blocks unlock when hardware adapter is not authorized.
 * - Enforces moving average, hysteresis dead-band, dwell time, cooldown, and snooze.
 */
class AutoUnlockEngine(
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val filter = RssiFilter()
    private var unlockEnteredAtMs: Long? = null
    private var lockEnteredAtMs: Long? = null
    private var lastActionAtMs: Long = 0L

    fun evaluate(
        rawRssi: Int?,
        configInput: AutoUnlockConfig,
        protectionState: VehicleProtectionState,
        isDeviceLocked: Boolean,
        adapterAuthorized: Boolean
    ): AutoUnlockDecision {
        val config = configInput.normalized()
        val now = clock()
        filter.setWindowSize(config.rssiWindowSize)

        if (rawRssi == null) {
            unlockEnteredAtMs = null
            if (config.autoLockEnabled && protectionState == VehicleProtectionState.UNLOCKED_READY) {
                val entered = lockEnteredAtMs ?: now.also { lockEnteredAtMs = it }
                val elapsed = now - entered
                if (elapsed >= config.lockDwellMs) {
                    if (!adapterAuthorized) {
                        return AutoUnlockDecision.Blocked(
                            ProximityZone.OUT_OF_RANGE,
                            "Chưa có SDK/giao thức chính thức để tự khóa"
                        )
                    }
                    lockEnteredAtMs = null
                    return AutoUnlockDecision.TriggerLock(-100, "Mất tín hiệu BLE quá ${config.lockDwellMs / 1000.0}s")
                }
                val progress = (elapsed.toFloat() / config.lockDwellMs).coerceIn(0f, 1f)
                return AutoUnlockDecision.Hold(ProximityZone.OUT_OF_RANGE, progress, "Mất sóng, đang chờ xác nhận khóa")
            }
            return AutoUnlockDecision.Hold(ProximityZone.OUT_OF_RANGE, 0f, "Ngoài vùng phủ sóng")
        }

        val smoothed = filter.push(rawRssi)
        val zone = when {
            smoothed >= config.unlockRssiThreshold -> ProximityZone.NEAR_UNLOCK
            smoothed <= config.lockRssiThreshold -> ProximityZone.FAR
            else -> ProximityZone.BOUNDARY
        }
        val cooldownSec = remainingCooldownSec(config, now)

        return when (zone) {
            ProximityZone.NEAR_UNLOCK -> {
                lockEnteredAtMs = null
                when {
                    !config.enabled -> resetUnlockAndBlock(zone, "Auto Unlock đang tắt")
                    config.isSnoozed(now) -> resetUnlockAndBlock(zone, "Auto Unlock đang tạm dừng (Snooze)")
                    !adapterAuthorized -> resetUnlockAndBlock(zone, "Chưa có SDK/giao thức xác thực chính thức")
                    protectionState == VehicleProtectionState.RUNNING -> resetUnlockAndBlock(zone, "An toàn: xe đang vận hành")
                    protectionState == VehicleProtectionState.UNKNOWN -> resetUnlockAndBlock(zone, "An toàn: trạng thái xe chưa xác định")
                    protectionState == VehicleProtectionState.UNLOCKED_READY -> {
                        unlockEnteredAtMs = null
                        AutoUnlockDecision.Hold(zone, 1f, "Xe đã ở trạng thái mở khóa")
                    }
                    config.requireScreenUnlocked && isDeviceLocked -> resetUnlockAndBlock(zone, "Đang yêu cầu mở khóa màn hình để an toàn")
                    cooldownSec > 0 -> resetUnlockAndBlock(zone, "Đang trong thời gian chờ an toàn (${cooldownSec}s)")
                    else -> {
                        val entered = unlockEnteredAtMs ?: now.also { unlockEnteredAtMs = it }
                        val elapsed = now - entered
                        if (elapsed >= config.unlockDwellMs) {
                            unlockEnteredAtMs = null
                            AutoUnlockDecision.TriggerUnlock(
                                smoothedRssi = smoothed,
                                reason = "RSSI $smoothed dBm ≥ ${config.unlockRssiThreshold} dBm trong ${config.unlockDwellMs} ms"
                            )
                        } else {
                            AutoUnlockDecision.Hold(
                                zone = zone,
                                dwellProgress = (elapsed.toFloat() / config.unlockDwellMs).coerceIn(0f, 1f),
                                reason = "Đang xác nhận khoảng cách (${elapsed}/${config.unlockDwellMs} ms)"
                            )
                        }
                    }
                }
            }
            ProximityZone.FAR -> {
                unlockEnteredAtMs = null
                if (!config.autoLockEnabled || protectionState != VehicleProtectionState.UNLOCKED_READY) {
                    lockEnteredAtMs = null
                    return AutoUnlockDecision.Hold(zone, 0f, "Đang ở xa xe")
                }
                if (!adapterAuthorized) {
                    lockEnteredAtMs = null
                    return AutoUnlockDecision.Blocked(zone, "Thiếu SDK/giao thức chính thức để tự khóa")
                }
                if (cooldownSec > 0) {
                    lockEnteredAtMs = null
                    return AutoUnlockDecision.Blocked(zone, "Đang chờ an toàn (${cooldownSec}s)")
                }
                val entered = lockEnteredAtMs ?: now.also { lockEnteredAtMs = it }
                val elapsed = now - entered
                if (elapsed >= config.lockDwellMs) {
                    lockEnteredAtMs = null
                    AutoUnlockDecision.TriggerLock(smoothed, "RSSI $smoothed dBm ≤ ${config.lockRssiThreshold} dBm")
                } else {
                    AutoUnlockDecision.Hold(
                        zone = zone,
                        dwellProgress = (elapsed.toFloat() / config.lockDwellMs).coerceIn(0f, 1f),
                        reason = "Rời xe, chờ xác nhận khóa (${elapsed}/${config.lockDwellMs} ms)"
                    )
                }
            }
            ProximityZone.BOUNDARY -> {
                unlockEnteredAtMs = null
                lockEnteredAtMs = null
                AutoUnlockDecision.Hold(zone, 0f, "Vùng biên chống nhấp nháy ($smoothed dBm)")
            }
            ProximityZone.OUT_OF_RANGE -> {
                unlockEnteredAtMs = null
                lockEnteredAtMs = null
                AutoUnlockDecision.Hold(zone, 0f, "Ngoài vùng phủ sóng")
            }
        }
    }

    private fun resetUnlockAndBlock(zone: ProximityZone, reason: String): AutoUnlockDecision.Blocked {
        unlockEnteredAtMs = null
        return AutoUnlockDecision.Blocked(zone, reason)
    }

    fun recordActionExecuted(nowMs: Long = clock()) {
        lastActionAtMs = nowMs
        unlockEnteredAtMs = null
        lockEnteredAtMs = null
    }

    fun remainingCooldownSec(config: AutoUnlockConfig, nowMs: Long = clock()): Int {
        if (lastActionAtMs == 0L || config.cooldownMs <= 0L) return 0
        val elapsed = nowMs - lastActionAtMs
        if (elapsed >= config.cooldownMs) return 0
        return ((config.cooldownMs - elapsed + 999L) / 1000L).toInt()
    }

    fun smoothedRssi(): Int? = filter.average()

    fun reset() {
        filter.reset()
        unlockEnteredAtMs = null
        lockEnteredAtMs = null
    }
}
