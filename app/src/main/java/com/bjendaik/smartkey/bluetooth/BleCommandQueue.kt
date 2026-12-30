package com.bjendaik.smartkey.bluetooth

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Serializes asynchronous Bluetooth GATT operations so overlapping requests do not drop silently.
 * Supports per-operation timeout and failure propagation.
 */
class BleCommandQueue(
    private val defaultTimeoutMs: Long = 5_000L
) {
    private val mutex = Mutex()

    sealed class QueueResult<out T> {
        data class Success<T>(val value: T) : QueueResult<T>()
        data class Timeout(val operationName: String) : QueueResult<Nothing>()
        data class Error(val operationName: String, val message: String) : QueueResult<Nothing>()
    }

    suspend fun <T> enqueue(
        operationName: String,
        timeoutMs: Long = defaultTimeoutMs,
        block: suspend () -> T
    ): QueueResult<T> = mutex.withLock {
        try {
            val result = withTimeoutOrNull(timeoutMs) {
                block()
            }
            if (result == null) {
                QueueResult.Timeout(operationName)
            } else {
                QueueResult.Success(result)
            }
        } catch (e: Exception) {
            QueueResult.Error(operationName, e.message ?: "Lỗi thao tác Bluetooth")
        }
    }
}
