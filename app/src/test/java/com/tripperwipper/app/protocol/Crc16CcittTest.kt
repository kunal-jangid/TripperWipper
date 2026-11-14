package com.tripperwipper.app.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Crc16CcittTest {

    @Test
    fun `fixed packet HANDSHAKE_SHOW_PIN matches protocol spec 50 A7`() {
        val packet = TripperPacketAssembler.handshakeShowPin()
        val expected = hexToBytes("21 01 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 50 A7")
        assertArrayEquals(expected, packet)
        assertTrue(Crc16Ccitt.verify(packet))
    }

    @Test
    fun `fixed packet HANDSHAKE_RESUME matches protocol spec 40 45`() {
        val packet = TripperPacketAssembler.handshakeResume()
        val expected = hexToBytes("21 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 40 45")
        assertArrayEquals(expected, packet)
        assertTrue(Crc16Ccitt.verify(packet))
    }

    @Test
    fun `fixed packet PING_FW matches protocol spec 45 D9`() {
        val packet = TripperPacketAssembler.pingFw()
        val expected = hexToBytes("03 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 45 D9")
        assertArrayEquals(expected, packet)
        assertTrue(Crc16Ccitt.verify(packet))
    }

    @Test
    fun `PIN packet encodes 6 ASCII digits at bytes 1 to 6`() {
        val packet = TripperPacketAssembler.pinPacket("123456")
        assertEquals(20, packet.size)
        assertEquals(0x20.toByte(), packet[0])
        assertEquals('1'.code.toByte(), packet[1])
        assertEquals('6'.code.toByte(), packet[6])
        assertTrue(Crc16Ccitt.verify(packet))
    }

    private fun hexToBytes(hex: String): ByteArray =
        hex.trim().split("\\s+".toRegex()).map { it.toInt(16).toByte() }.toByteArray()
}
