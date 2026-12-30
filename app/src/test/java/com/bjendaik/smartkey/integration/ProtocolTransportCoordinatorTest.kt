package com.bjendaik.smartkey.integration

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTransportCoordinatorTest {

    @Test
    fun `correlates async TX response with queued RX write`() = runTest {
        lateinit var coordinator: ProtocolTransportCoordinator
        val expected = byteArrayOf(0xAA.toByte(), 0x55.toByte(), 0x01)
        coordinator = ProtocolTransportCoordinator(
            writeRxFrame = {
                async {
                    delay(20L)
                    coordinator.onTxBytesReceived(expected)
                }
                true
            }
        )
        val res = coordinator.sendAndAwaitResponse("test", byteArrayOf(1, 2), timeoutMs = 1_000L)
        assertTrue(res is ProtocolTransportCoordinator.ExchangeResult.Response)
        assertArrayEquals(expected, (res as ProtocolTransportCoordinator.ExchangeResult.Response).rawBytes)
    }

    @Test
    fun `returns Timeout when TX response never arrives`() = runTest {
        val coordinator = ProtocolTransportCoordinator(writeRxFrame = { true })
        val res = coordinator.sendAndAwaitResponse("noReply", byteArrayOf(1), timeoutMs = 40L)
        assertTrue(res is ProtocolTransportCoordinator.ExchangeResult.Timeout)
    }

    @Test
    fun `cancels pending request cleanly on disconnect`() = runTest {
        val coordinator = ProtocolTransportCoordinator(writeRxFrame = { true })
        val pending = async {
            coordinator.sendAndAwaitResponse("wait", byteArrayOf(1), timeoutMs = 5_000L)
        }
        delay(20L)
        coordinator.cancelPending("disconnect")
        assertTrue(pending.await() is ProtocolTransportCoordinator.ExchangeResult.Cancelled)
    }
}
