package com.bjendaik.smartkey.integration

import com.bjendaik.smartkey.testing.SimulatedProtocolSpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolFrameTest {

    @Test
    fun `encoder and parser return NotConfigured when spec is null`() {
        val encoder = ProtocolFrameEncoder(null)
        val parser = ProtocolResponseParser(null)
        assertTrue(encoder.encode(0x10) is ProtocolFrameEncoder.EncodeResult.NotConfigured)
        assertTrue(parser.parse(byteArrayOf(1, 2, 3)) is ProtocolResponseParser.ParseResult.NotConfigured)
    }

    @Test
    fun `encodes and parses valid simulation frame`() {
        val spec = SimulatedProtocolSpec()
        val encoder = ProtocolFrameEncoder(spec.frameSpec)
        val parser = ProtocolResponseParser(spec.frameSpec)

        val payload = byteArrayOf(0x01, 0x02, 0x03)
        val encoded = encoder.encode(spec.readStatusCommandCode, payload)
        assertTrue(encoded is ProtocolFrameEncoder.EncodeResult.Encoded)

        val bytes = (encoded as ProtocolFrameEncoder.EncodeResult.Encoded).bytes
        val parsed = parser.parse(bytes)
        assertTrue(parsed is ProtocolResponseParser.ParseResult.Valid)
        val valid = parsed as ProtocolResponseParser.ParseResult.Valid
        assertEquals(spec.readStatusCommandCode, valid.commandCode)
        assertArrayEquals(payload, valid.payload)
    }

    @Test
    fun `parser detects corrupted CRC, invalid header, and truncated frames`() {
        val spec = SimulatedProtocolSpec()
        val encoder = ProtocolFrameEncoder(spec.frameSpec)
        val parser = ProtocolResponseParser(spec.frameSpec)

        val frame = (encoder.encode(spec.logOnCommandCode, byteArrayOf(1)) as ProtocolFrameEncoder.EncodeResult.Encoded).bytes

        // Corrupt payload byte to trigger CRC mismatch
        val badCrc = frame.copyOf().also { it[4] = (it[4].toInt() xor 0xFF).toByte() }
        assertTrue(parser.parse(badCrc) is ProtocolResponseParser.ParseResult.ChecksumMismatch)

        // Corrupt header
        val badHeader = frame.copyOf().also { it[0] = 0x00 }
        assertTrue(parser.parse(badHeader) is ProtocolResponseParser.ParseResult.InvalidFrame)

        // Truncated frame
        assertTrue(parser.parse(frame.copyOfRange(0, 3)) is ProtocolResponseParser.ParseResult.InvalidFrame)
    }
}
