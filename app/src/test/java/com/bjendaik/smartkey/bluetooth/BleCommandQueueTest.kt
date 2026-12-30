package com.bjendaik.smartkey.bluetooth

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BleCommandQueueTest {

    @Test
    fun `operations execute sequentially`() = runTest {
        val queue = BleCommandQueue(defaultTimeoutMs = 2_000L)
        val order = mutableListOf<String>()

        val first = async {
            queue.enqueue("op1") {
                order.add("op1-start")
                delay(50)
                order.add("op1-end")
                1
            }
        }
        val second = async {
            delay(10)
            queue.enqueue("op2") {
                order.add("op2-start")
                order.add("op2-end")
                2
            }
        }

        assertTrue(first.await() is BleCommandQueue.QueueResult.Success)
        assertTrue(second.await() is BleCommandQueue.QueueResult.Success)
        assertEquals(listOf("op1-start", "op1-end", "op2-start", "op2-end"), order)
    }

    @Test
    fun `exceptions are surfaced as Error`() = runTest {
        val queue = BleCommandQueue()
        val result = queue.enqueue<Int>("failing") { error("BLE disconnected") }
        assertTrue(result is BleCommandQueue.QueueResult.Error)
    }

    @Test
    fun `long operation triggers Timeout`() = runTest {
        val queue = BleCommandQueue(defaultTimeoutMs = 30L)
        val result = queue.enqueue("slow", timeoutMs = 30L) {
            delay(500L)
            "done"
        }
        assertTrue(result is BleCommandQueue.QueueResult.Timeout)
    }
}
