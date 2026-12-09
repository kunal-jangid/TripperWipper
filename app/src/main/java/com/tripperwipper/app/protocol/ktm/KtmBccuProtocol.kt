package com.tripperwipper.app.protocol.ktm

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/**
 * GATT UUIDs and wire-format constants for KTM Gen-3 BCCU BLE protocol.
 */
object KtmBccuProtocol {

    private fun uuid(suffix: String) = UUID.fromString("71ced1ac-$suffix-44f5-9454-806ff70b3e02")

    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    val MAIN_SERVICE: UUID = uuid("0700")
    val AUTH_REQUEST: UUID = uuid("0701")
    val AUTH_REPLY: UUID = uuid("0702")
    val NAVIGATION_STATE: UUID = uuid("0703")
    val TURN_ICON: UUID = uuid("0704")
    val TURN_DISTANCE: UUID = uuid("0705")
    val TURN_INFO: UUID = uuid("0706")
    val TURN_ROAD: UUID = uuid("0707")
    val ETA: UUID = uuid("0708")
    val REMAINING_DISTANCE: UUID = uuid("0709")
    val NOTIFICATION: UUID = uuid("070a")

    const val CMD_HELLO = 0
    const val CMD_GENERATE_KEYS = 1
    const val CMD_KEY_ACK_BASE = 16

    // Navigation state values
    const val NAV_STATE_IDLE: Byte = 0
    const val NAV_STATE_ACTIVE: Byte = 1

    fun encodeTurnIcon(iconIndex: Int): ByteArray =
        byteArrayOf(iconIndex.toByte())

    fun encodeDistanceMeters(meters: Int): ByteArray {
        val buf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(meters.coerceAtLeast(0))
        return buf.array()
    }

    fun encodeText(text: String, maxBytes: Int = 64): ByteArray {
        val bytes = text.toByteArray(Charsets.UTF_8)
        return if (bytes.size <= maxBytes) bytes else bytes.copyOfRange(0, maxBytes)
    }
}
