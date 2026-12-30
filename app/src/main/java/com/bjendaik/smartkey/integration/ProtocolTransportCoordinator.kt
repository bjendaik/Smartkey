package com.bjendaik.smartkey.integration

import com.bjendaik.smartkey.bluetooth.BleCommandQueue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Coordinates serialized BLE command writes and asynchronous TX notification responses
 * with per-command timeouts and safe cancellation on disconnect.
 */
class ProtocolTransportCoordinator(
    private val commandQueue: BleCommandQueue = BleCommandQueue(defaultTimeoutMs = 4_000L),
    private val writeRxFrame: suspend (ByteArray) -> Boolean
) {
    private val lock = Any()
    private var pendingResponse: CompletableDeferred<ByteArray>? = null

    sealed class ExchangeResult {
        data class Response(val rawBytes: ByteArray) : ExchangeResult()
        data class WriteFailed(val reason: String) : ExchangeResult()
        data class Timeout(val operationName: String) : ExchangeResult()
        data class Cancelled(val reason: String) : ExchangeResult()
    }

    suspend fun sendAndAwaitResponse(
        operationName: String,
        encodedFrame: ByteArray,
        timeoutMs: Long = 3_500L
    ): ExchangeResult {
        val queueRes = commandQueue.enqueue(operationName, timeoutMs = timeoutMs + 500L) {
            val deferred = CompletableDeferred<ByteArray>()
            synchronized(lock) {
                pendingResponse?.cancel()
                pendingResponse = deferred
            }
            val wrote = try {
                writeRxFrame(encodedFrame)
            } catch (e: Exception) {
                clearPending(deferred)
                return@enqueue ExchangeResult.WriteFailed(e.message ?: "Lỗi ghi BLE RX")
            }
            if (!wrote) {
                clearPending(deferred)
                return@enqueue ExchangeResult.WriteFailed("Không thể truyền khung lệnh qua RX Characteristic")
            }

            try {
                val bytes = withTimeoutOrNull(timeoutMs) { deferred.await() }
                if (bytes == null) {
                    ExchangeResult.Timeout(operationName)
                } else {
                    ExchangeResult.Response(bytes)
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                ExchangeResult.Cancelled("Hủy yêu cầu '$operationName' (mất kết nối hoặc reset)")
            } finally {
                clearPending(deferred)
            }
        }

        return when (queueRes) {
            is BleCommandQueue.QueueResult.Success -> queueRes.value
            is BleCommandQueue.QueueResult.Timeout -> ExchangeResult.Timeout(operationName)
            is BleCommandQueue.QueueResult.Error -> ExchangeResult.WriteFailed(queueRes.message)
        }
    }

    /** Delivers incoming TX notification bytes to the currently waiting command, if any. */
    fun onTxBytesReceived(bytes: ByteArray) {
        val target = synchronized(lock) { pendingResponse }
        target?.complete(bytes)
    }

    /** Cancels any in-flight request cleanly (e.g., on BLE disconnect or mode change). */
    fun cancelPending(reason: String = "Mất kết nối BLE") {
        val target = synchronized(lock) {
            pendingResponse.also { pendingResponse = null }
        }
        target?.cancel(kotlinx.coroutines.CancellationException(reason))
    }

    private fun clearPending(expected: CompletableDeferred<ByteArray>) {
        synchronized(lock) {
            if (pendingResponse === expected) pendingResponse = null
        }
    }
}
