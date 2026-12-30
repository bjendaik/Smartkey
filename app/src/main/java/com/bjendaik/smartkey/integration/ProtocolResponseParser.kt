package com.bjendaik.smartkey.integration

/**
 * Dedicated pure-Kotlin response parser for TX notifications received from BLE GATT.
 * Validates frame envelope, payload length, and CRC via [ProtocolFrameSpec].
 * Never logs raw payload bytes to protect authentication material.
 */
class ProtocolResponseParser(
    private val frameSpec: ProtocolFrameSpec?
) {
    sealed class ParseResult {
        data class Valid(val commandCode: Int, val payload: ByteArray) : ParseResult()
        data class InvalidFrame(val reason: String) : ParseResult()
        data class ChecksumMismatch(val commandCode: Int) : ParseResult()
        data class NotConfigured(val reason: String) : ParseResult()
    }

    fun parse(rawFrame: ByteArray): ParseResult {
        val spec = frameSpec
            ?: return ParseResult.NotConfigured("Chưa có đặc tả phân tích phản hồi TX được xác minh.")

        val minSize = spec.header.size + 2 + spec.checksumCalculator.byteLength + spec.footer.size
        if (rawFrame.size < minSize) {
            return ParseResult.InvalidFrame("Khung phản hồi quá ngắn (${rawFrame.size} < $minSize bytes).")
        }

        // Verify header
        for (i in spec.header.indices) {
            if (rawFrame[i] != spec.header[i]) {
                return ParseResult.InvalidFrame("Header phản hồi không khớp đặc tả.")
            }
        }

        // Verify footer
        val footerStart = rawFrame.size - spec.footer.size
        for (i in spec.footer.indices) {
            if (rawFrame[footerStart + i] != spec.footer[i]) {
                return ParseResult.InvalidFrame("Footer phản hồi không khớp đặc tả.")
            }
        }

        val bodyStart = spec.header.size
        val commandCode = rawFrame[bodyStart].toInt() and 0xFF
        val payloadLen = rawFrame[bodyStart + 1].toInt() and 0xFF
        if (payloadLen > spec.maxPayloadLength) {
            return ParseResult.InvalidFrame("Độ dài payload vượt giới hạn ($payloadLen bytes).")
        }

        val expectedTotal = spec.header.size + 2 + payloadLen + spec.checksumCalculator.byteLength + spec.footer.size
        if (rawFrame.size != expectedTotal) {
            return ParseResult.InvalidFrame("Độ dài khung không khớp ($expectedTotal vs ${rawFrame.size} bytes).")
        }

        val body = rawFrame.copyOfRange(bodyStart, bodyStart + 2 + payloadLen)
        val checksumStart = bodyStart + 2 + payloadLen
        val checksum = rawFrame.copyOfRange(checksumStart, checksumStart + spec.checksumCalculator.byteLength)

        if (!spec.checksumCalculator.verify(body, checksum)) {
            return ParseResult.ChecksumMismatch(commandCode)
        }

        val payload = if (payloadLen == 0) ByteArray(0) else body.copyOfRange(2, 2 + payloadLen)
        return ParseResult.Valid(commandCode = commandCode, payload = payload)
    }
}
