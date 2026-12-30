package com.bjendaik.smartkey.integration

/**
 * Pluggable checksum/CRC strategy for protocol frames.
 *
 * IMPORTANT: No proprietary CRC polynomial, initial value, reflection, or byte order
 * is guessed or hardcoded here. Provide the verified implementation only after obtaining
 * official documentation from the manufacturer.
 */
interface ChecksumCalculator {
    val algorithmName: String
    val byteLength: Int

    fun calculate(data: ByteArray): ByteArray

    fun verify(data: ByteArray, expectedChecksum: ByteArray): Boolean {
        val computed = calculate(data)
        return computed.contentEquals(expectedChecksum)
    }
}

/**
 * Describes the framing envelope of a verified protocol packet.
 */
data class ProtocolFrameSpec(
    val specId: String,
    val header: ByteArray,
    val footer: ByteArray,
    val checksumCalculator: ChecksumCalculator,
    val maxPayloadLength: Int = 128,
    /** When true, only valid for local simulation tests — NEVER for real hardware. */
    val isSimulationOnly: Boolean = true
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ProtocolFrameSpec) return false
        return specId == other.specId &&
            header.contentEquals(other.header) &&
            footer.contentEquals(other.footer) &&
            checksumCalculator.algorithmName == other.checksumCalculator.algorithmName &&
            maxPayloadLength == other.maxPayloadLength &&
            isSimulationOnly == other.isSimulationOnly
    }

    override fun hashCode(): Int {
        var result = specId.hashCode()
        result = 31 * result + header.contentHashCode()
        result = 31 * result + footer.contentHashCode()
        result = 31 * result + checksumCalculator.algorithmName.hashCode()
        result = 31 * result + maxPayloadLength
        result = 31 * result + isSimulationOnly.hashCode()
        return result
    }
}
