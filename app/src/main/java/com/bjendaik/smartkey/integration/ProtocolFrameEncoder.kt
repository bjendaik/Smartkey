package com.bjendaik.smartkey.integration

/**
 * Dedicated pure-Kotlin packet encoder mirroring the architectural role of frame generation.
 *
 * Frame layout: [header][commandCode (1 byte)][payloadLength (1 byte)][payload][checksum][footer]
 * Returns [EncodeResult.NotConfigured] when no verified [ProtocolFrameSpec] is provided.
 */
class ProtocolFrameEncoder(
    private val frameSpec: ProtocolFrameSpec?
) {
    sealed class EncodeResult {
        data class Encoded(val bytes: ByteArray, val commandCode: Int) : EncodeResult()
        data class NotConfigured(val reason: String) : EncodeResult()
        data class InvalidInput(val reason: String) : EncodeResult()
    }

    fun encode(commandCode: Int, payload: ByteArray = ByteArray(0)): EncodeResult {
        val spec = frameSpec
            ?: return EncodeResult.NotConfigured("Chưa có đặc tả khung lệnh (header/footer/CRC) được xác minh.")

        if (commandCode !in 0..0xFF) {
            return EncodeResult.InvalidInput("Mã lệnh ngoài phạm vi 1 byte (0x00..0xFF).")
        }
        if (payload.size > spec.maxPayloadLength || payload.size > 0xFF) {
            return EncodeResult.InvalidInput("Kích thước payload (${payload.size}) vượt giới hạn cho phép.")
        }

        val body = ByteArray(2 + payload.size)
        body[0] = commandCode.toByte()
        body[1] = payload.size.toByte()
        if (payload.isNotEmpty()) {
            payload.copyInto(body, destinationOffset = 2)
        }

        val checksum = spec.checksumCalculator.calculate(body)
        if (checksum.size != spec.checksumCalculator.byteLength) {
            return EncodeResult.InvalidInput("Độ dài checksum không khớp đặc tả.")
        }

        val totalSize = spec.header.size + body.size + checksum.size + spec.footer.size
        val frame = ByteArray(totalSize)
        var offset = 0
        spec.header.copyInto(frame, offset); offset += spec.header.size
        body.copyInto(frame, offset); offset += body.size
        checksum.copyInto(frame, offset); offset += checksum.size
        spec.footer.copyInto(frame, offset)

        return EncodeResult.Encoded(bytes = frame, commandCode = commandCode)
    }
}
