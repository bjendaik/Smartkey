package com.bjendaik.smartkey.testing

import com.bjendaik.smartkey.device.VehicleProtectionState
import com.bjendaik.smartkey.integration.AuthorizedHardwareAdapterStub
import com.bjendaik.smartkey.integration.HardwareResult
import com.bjendaik.smartkey.security.AuthResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatedSmartkeyAdapterTest {

    @Test
    fun `unlock rejected without auth session`() = runTest {
        val adapter = SimulatedSmartkeyAdapter(simulatedLatencyMs = 0L)
        val result = adapter.requestUnlock("02:00:00:00:00:01")
        assertTrue(result is HardwareResult.Failure)
    }

    @Test
    fun `authenticate then unlock and read status works in simulation`() = runTest {
        val adapter = SimulatedSmartkeyAdapter(simulatedLatencyMs = 0L)
        assertTrue(adapter.authenticate("02:00:00:00:00:01") is AuthResult.Authenticated)
        assertTrue(adapter.requestUnlock("02:00:00:00:00:01") is HardwareResult.Success)
        assertEquals(VehicleProtectionState.UNLOCKED_READY, adapter.getProtectionState("02:00:00:00:00:01"))
    }

    @Test
    fun `auth failure and disconnect fail closed`() = runTest {
        val adapter = SimulatedSmartkeyAdapter(simulatedLatencyMs = 0L)
        adapter.simulateAuthFailure = true
        assertTrue(adapter.authenticate("02:00:00:00:00:01") is AuthResult.Failed)
        assertFalse(adapter.hasValidSession("02:00:00:00:00:01"))

        adapter.simulateAuthFailure = false
        adapter.simulateDisconnected = true
        assertTrue(adapter.connect("02:00:00:00:00:01") is HardwareResult.Failure)
        assertTrue(adapter.requestUnlock("02:00:00:00:00:01") is HardwareResult.Failure)
    }

    @Test
    fun `vehicle running blocks unlock in simulation`() = runTest {
        val adapter = SimulatedSmartkeyAdapter(simulatedLatencyMs = 0L)
        adapter.authenticate("02:00:00:00:00:01")
        adapter.simulateVehicleRunning = true
        assertTrue(adapter.requestUnlock("02:00:00:00:00:01") is HardwareResult.Failure)
    }

    @Test
    fun `authorized hardware stub never fakes unlock success`() = runTest {
        val stub = AuthorizedHardwareAdapterStub()
        assertFalse(stub.isAuthorizedForCommands)
        assertTrue(stub.authenticate("02:00:00:00:00:01") is AuthResult.ProtocolNotConfigured)
        assertTrue(stub.requestUnlock("02:00:00:00:00:01") is HardwareResult.Unsupported)
        assertEquals(VehicleProtectionState.UNKNOWN, stub.getProtectionState("02:00:00:00:00:01"))
    }
}
