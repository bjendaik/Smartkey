package com.bjendaik.smartkey.integration

import com.bjendaik.smartkey.device.VehicleProtectionState
import com.bjendaik.smartkey.security.AuthResult
import com.bjendaik.smartkey.security.AuthenticationManager
import com.bjendaik.smartkey.security.SecretStorage
import com.bjendaik.smartkey.testing.SimulatedProtocolSpec
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class TestVault : SecretStorage {
    private val data = mutableMapOf<String, String>()
    override fun saveSecret(alias: String, plaintext: String) = run { data[alias] = plaintext; true }
    override fun readSecret(alias: String) = data[alias]
    override fun hasSecret(alias: String) = data.containsKey(alias)
    override fun removeSecret(alias: String) { data.remove(alias) }
    override fun clearAll() { data.clear() }
}

class ProtocolHardwareAdapterTest {

    @Test
    fun `unconfigured real hardware adapter always fails closed`() = runTest {
        val auth = AuthenticationManager(TestVault())
        val adapter = ProtocolHardwareAdapter(
            protocolSpec = null,
            authManager = auth,
            transport = null,
            allowSimulationSpec = false
        )
        assertFalse(adapter.isAuthorizedForCommands)
        assertTrue(adapter.authenticate("02:00:00:00:00:01") is AuthResult.ProtocolNotConfigured)
        assertTrue(adapter.requestUnlock("02:00:00:00:00:01") is HardwareResult.Unsupported)
        assertTrue(adapter.sendSetProtect("02:00:00:00:00:01", false) is HardwareResult.Unsupported)
    }

    @Test
    fun `does not assume setProtect equals Honda unlock when unverified`() = runTest {
        val spec = SimulatedProtocolSpec(setProtectVerifiedAsHondaUnlock = false)
        val auth = AuthenticationManager(TestVault()).apply { saveCredentials("owner", "1234") }
        val encoder = ProtocolFrameEncoder(spec.frameSpec)
        lateinit var transport: ProtocolTransportCoordinator
        transport = ProtocolTransportCoordinator(writeRxFrame = { frame ->
            val parsed = ProtocolResponseParser(spec.frameSpec).parse(frame) as ProtocolResponseParser.ParseResult.Valid
            val replyPayload = byteArrayOf(1)
            val reply = (encoder.encode(parsed.commandCode, replyPayload) as ProtocolFrameEncoder.EncodeResult.Encoded).bytes
            launch { transport.onTxBytesReceived(reply) }
            true
        })

        val adapter = ProtocolHardwareAdapter(spec, auth, transport, allowSimulationSpec = true)
        assertTrue(adapter.authenticate("02:00:00:00:00:01") is AuthResult.Authenticated)
        assertTrue(adapter.requestUnlock("02:00:00:00:00:01") is HardwareResult.Unsupported)
        assertTrue(adapter.sendSetProtect("02:00:00:00:00:01", protectEnabled = true) is HardwareResult.Success)
    }

    @Test
    fun `reads status through full encoder-transport-parser pipeline in simulation`() = runTest {
        val spec = SimulatedProtocolSpec(setProtectVerifiedAsHondaUnlock = true)
        val auth = AuthenticationManager(TestVault()).apply { saveCredentials("owner", "1234") }
        val encoder = ProtocolFrameEncoder(spec.frameSpec)
        lateinit var transport: ProtocolTransportCoordinator
        transport = ProtocolTransportCoordinator(writeRxFrame = { frame ->
            val parsed = ProtocolResponseParser(spec.frameSpec).parse(frame) as ProtocolResponseParser.ParseResult.Valid
            val replyPayload = when (parsed.commandCode) {
                spec.logOnCommandCode -> byteArrayOf(1)
                spec.readStatusCommandCode -> byteArrayOf(2)
                else -> byteArrayOf(1)
            }
            val reply = (encoder.encode(parsed.commandCode, replyPayload) as ProtocolFrameEncoder.EncodeResult.Encoded).bytes
            launch { transport.onTxBytesReceived(reply) }
            true
        })

        val adapter = ProtocolHardwareAdapter(spec, auth, transport, allowSimulationSpec = true)
        assertTrue(adapter.authenticate("02:00:00:00:00:01") is AuthResult.Authenticated)
        val status = adapter.readStatus("02:00:00:00:00:01")
        assertTrue(status is HardwareResult.Success)
        assertEquals(VehicleProtectionState.UNLOCKED_READY, (status as HardwareResult.Success).value.protectionState)
        assertTrue(adapter.requestUnlock("02:00:00:00:00:01") is HardwareResult.Success)
    }
}
