package com.bjendaik.smartkey.autounlock

import com.bjendaik.smartkey.device.VehicleProtectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoUnlockEngineTest {

    @Test
    fun `unlock triggers only after dwell time is satisfied`() {
        var now = 1_000L
        val engine = AutoUnlockEngine { now }
        val cfg = AutoUnlockConfig(unlockRssiThreshold = -65, lockRssiThreshold = -82, unlockDwellMs = 1500L, rssiWindowSize = 1)

        assertTrue(engine.evaluate(-60, cfg, VehicleProtectionState.ARMED_LOCKED, false, true) is AutoUnlockDecision.Hold)
        now = 2_000L
        assertTrue(engine.evaluate(-58, cfg, VehicleProtectionState.ARMED_LOCKED, false, true) is AutoUnlockDecision.Hold)
        now = 2_500L
        assertTrue(engine.evaluate(-58, cfg, VehicleProtectionState.ARMED_LOCKED, false, true) is AutoUnlockDecision.TriggerUnlock)
    }

    @Test
    fun `boundary hysteresis resets dwell timer and avoids ping-pong`() {
        var now = 1_000L
        val engine = AutoUnlockEngine { now }
        val cfg = AutoUnlockConfig(unlockRssiThreshold = -65, lockRssiThreshold = -82, unlockDwellMs = 1500L, rssiWindowSize = 1)

        engine.evaluate(-60, cfg, VehicleProtectionState.ARMED_LOCKED, false, true)
        now = 1_800L
        val b = engine.evaluate(-74, cfg, VehicleProtectionState.ARMED_LOCKED, false, true)
        assertTrue(b is AutoUnlockDecision.Hold)
        assertEquals(ProximityZone.BOUNDARY, (b as AutoUnlockDecision.Hold).zone)

        now = 2_800L
        assertTrue(engine.evaluate(-60, cfg, VehicleProtectionState.ARMED_LOCKED, false, true) is AutoUnlockDecision.Hold)
    }

    @Test
    fun `blocks auto unlock when disabled or snoozed`() {
        val engine = AutoUnlockEngine { 10_000L }
        val disabled = AutoUnlockConfig(enabled = false, rssiWindowSize = 1)
        assertTrue(engine.evaluate(-55, disabled, VehicleProtectionState.ARMED_LOCKED, false, true) is AutoUnlockDecision.Blocked)

        val snoozed = AutoUnlockConfig(enabled = true, snoozeUntilMs = 60_000L, rssiWindowSize = 1)
        assertTrue(engine.evaluate(-55, snoozed, VehicleProtectionState.ARMED_LOCKED, false, true) is AutoUnlockDecision.Blocked)
    }

    @Test
    fun `blocks auto unlock when vehicle is running or unknown`() {
        val engine = AutoUnlockEngine { 10_000L }
        val cfg = AutoUnlockConfig(rssiWindowSize = 1)
        assertTrue(engine.evaluate(-55, cfg, VehicleProtectionState.RUNNING, false, true) is AutoUnlockDecision.Blocked)
        assertTrue(engine.evaluate(-55, cfg, VehicleProtectionState.UNKNOWN, false, true) is AutoUnlockDecision.Blocked)
    }

    @Test
    fun `blocks auto unlock when hardware adapter is unauthorized`() {
        val engine = AutoUnlockEngine { 10_000L }
        val cfg = AutoUnlockConfig(rssiWindowSize = 1)
        assertTrue(engine.evaluate(-55, cfg, VehicleProtectionState.ARMED_LOCKED, false, false) is AutoUnlockDecision.Blocked)
    }

    @Test
    fun `blocks auto unlock during cooldown and when screen lock guard enabled`() {
        var now = 1_000L
        val engine = AutoUnlockEngine { now }
        val cfg = AutoUnlockConfig(cooldownMs = 15_000L, rssiWindowSize = 1)
        engine.recordActionExecuted(now)
        now = 5_000L
        assertTrue(engine.evaluate(-55, cfg, VehicleProtectionState.ARMED_LOCKED, false, true) is AutoUnlockDecision.Blocked)

        now = 30_000L
        val lockGuardCfg = cfg.copy(requireScreenUnlocked = true)
        assertTrue(engine.evaluate(-55, lockGuardCfg, VehicleProtectionState.ARMED_LOCKED, true, true) is AutoUnlockDecision.Blocked)
    }

    @Test
    fun `auto lock triggers on signal loss after lock dwell time`() {
        var now = 1_000L
        val engine = AutoUnlockEngine { now }
        val cfg = AutoUnlockConfig(lockDwellMs = 3_000L)
        assertTrue(engine.evaluate(null, cfg, VehicleProtectionState.UNLOCKED_READY, false, true) is AutoUnlockDecision.Hold)
        now = 4_200L
        assertTrue(engine.evaluate(null, cfg, VehicleProtectionState.UNLOCKED_READY, false, true) is AutoUnlockDecision.TriggerLock)
    }

    @Test
    fun `normalization enforces minimum 8 dBm hysteresis gap`() {
        val cfg = AutoUnlockConfig(unlockRssiThreshold = -70, lockRssiThreshold = -65).normalized()
        assertTrue(cfg.unlockRssiThreshold - cfg.lockRssiThreshold >= AutoUnlockConfig.MIN_HYSTERESIS_GAP_DB)
    }
}
