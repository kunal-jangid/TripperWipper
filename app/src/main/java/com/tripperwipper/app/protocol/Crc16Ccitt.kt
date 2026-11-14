package com.tripperwipper.app.protocol

object Crc16Ccitt {
    private const val POLYNOMIAL = 0x1021
    private const val INITIAL_VALUE = 0xFFFF

    fun compute(bytes: ByteArray, offset: Int = 0, length: Int = 18): Int {
        var crc = INITIAL_VALUE
        for (i in offset until (offset + length)) {
            crc = crc xor ((bytes[i].toInt() and 0xFF) shl 8)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor POLYNOMIAL) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc and 0xFFFF
    }

    fun appendCrc(payload18: ByteArray): ByteArray {
        require(payload18.size >= 18) { "Payload must have at least 18 bytes" }
        val out = ByteArray(20)
        System.arraycopy(payload18, 0, out, 0, 18)
        val crc = compute(out, 0, 18)
        out[18] = ((crc ushr 8) and 0xFF).toByte()
        out[19] = (crc and 0xFF).toByte()
        return out
    }

    fun verify(packet20: ByteArray): Boolean {
        if (packet20.size != 20) return false
        val expected = compute(packet20, 0, 18)
        val actual = ((packet20[18].toInt() and 0xFF) shl 8) or (packet20[19].toInt() and 0xFF)
        return expected == actual
    }

    fun formatHex(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
}
