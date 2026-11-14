package com.tripperwipper.app.protocol

import kotlin.math.roundToInt

object TripperPacketAssembler {

    private val COMPASS_SECTOR_BYTES = byteArrayOf(
        0x10, // N  (0 deg)
        0x50, // NE (45 deg)
        0x20, // E  (90 deg)
        0x70, // SE (135 deg)
        0x40, // S  (180 deg)
        0x80.toByte(), // SW (225 deg)
        0x30, // W  (270 deg)
        0x60  // NW (315 deg)
    )

    fun handshakeShowPin(): ByteArray {
        val payload = ByteArray(18)
        payload[0] = 0x21
        payload[1] = 0x01
        return Crc16Ccitt.appendCrc(payload)
    }

    fun handshakeResume(): ByteArray {
        val payload = ByteArray(18)
        payload[0] = 0x21
        payload[1] = 0x00
        return Crc16Ccitt.appendCrc(payload)
    }

    fun pingFw(): ByteArray {
        val payload = ByteArray(18)
        payload[0] = 0x03
        return Crc16Ccitt.appendCrc(payload)
    }

    fun pinPacket(pinDigits: String): ByteArray {
        val clean = pinDigits.trim().take(6)
        val payload = ByteArray(18)
        payload[0] = 0x20
        for (i in clean.indices) {
            payload[1 + i] = clean[i].code.toByte()
        }
        return Crc16Ccitt.appendCrc(payload)
    }

    fun setTimePacket(hour24: Int, minute: Int, use24Hour: Boolean): ByteArray {
        val payload = ByteArray(18)
        payload[0] = 0x50
        val h = hour24.coerceIn(0, 23)
        payload[1] = if (use24Hour) {
            h.toByte()
        } else {
            val hour12 = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            val amFlag = if (h < 12) 0x40 else 0x00
            (hour12 or amFlag).toByte()
        }
        payload[2] = minute.coerceIn(0, 59).toByte()
        return Crc16Ccitt.appendCrc(payload)
    }

    fun compassPacket(
        bearingDeg: Float,
        previousSectorByte: Byte?,
        isNight: Boolean
    ): Pair<ByteArray, Byte> {
        val normalized = ((bearingDeg % 360f) + 360f) % 360f
        val previousIndex = previousSectorByte?.let { COMPASS_SECTOR_BYTES.indexOf(it) } ?: -1

        val chosenIndex = if (previousIndex in 0..7) {
            val center = previousIndex * 45f
            val delta = angularDistance(normalized, center)
            // Keep previous sector until bearing crosses 22.5 + 5.0 = 27.5 degrees from center
            if (delta <= 27.5f) {
                previousIndex
            } else {
                (((normalized + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
            }
        } else {
            (((normalized + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
        }

        val sectorByte = COMPASS_SECTOR_BYTES[chosenIndex]
        val payload = ByteArray(18)
        payload[0] = 0x10
        payload[1] = 0x11
        payload[2] = 0x41
        payload[6] = if (isNight) 0x01 else 0x00
        payload[7] = 0xFF.toByte()
        payload[11] = 0xFF.toByte()
        payload[12] = 0xFF.toByte()
        payload[13] = 0xFF.toByte()
        payload[14] = sectorByte
        return Crc16Ccitt.appendCrc(payload) to sectorByte
    }

    fun routeStartedPacket(isNight: Boolean): ByteArray {
        val payload = ByteArray(18)
        payload[0] = 0x10
        payload[1] = 0x11
        payload[2] = 0x45
        payload[3] = 0x00
        payload[4] = 0x00
        payload[5] = 0x01
        payload[6] = if (isNight) 0x01 else 0x00
        payload[7] = 0xFF.toByte()
        payload[8] = 0xFF.toByte()
        payload[9] = 0xFF.toByte()
        payload[10] = 0x41
        payload[11] = 0xFF.toByte()
        payload[12] = 0xFF.toByte()
        payload[13] = 0xFF.toByte()
        return Crc16Ccitt.appendCrc(payload)
    }

    fun navigationPacket(
        nav: NavState.Active,
        prefs: TripperDisplayPrefs,
        isNight: Boolean
    ): ByteArray {
        val payload = ByteArray(18)
        payload[0] = 0x10
        payload[1] = 0x11

        if (nav.isRerouting || nav.resolvedPrimaryByte == TripperIcon.REROUTING.code) {
            payload[2] = TripperIcon.REROUTING.code
            payload[6] = if (isNight) 0x01 else 0x00
            return Crc16Ccitt.appendCrc(payload)
        }

        payload[2] = nav.resolvedPrimaryByte
        val (distVal, distUnit) = encodeDistance(nav.distanceMeters)
        payload[3] = ((distVal ushr 8) and 0xFF).toByte()
        payload[4] = (distVal and 0xFF).toByte()
        payload[5] = distUnit

        val baseIntensity = when {
            nav.distanceMeters <= 10 -> 0x50
            nav.distanceMeters <= 20 -> 0x40
            nav.distanceMeters <= 45 -> 0x30
            nav.distanceMeters <= 70 -> 0x20
            nav.distanceMeters <= 95 -> 0x10
            else -> 0x00
        }
        payload[6] = (baseIntensity + if (isNight) 1 else 0).toByte()
        payload[7] = nav.nextIcon.code
        payload[8] = 0xFF.toByte()
        payload[9] = 0xFF.toByte()
        payload[10] = 0x41

        val bottomBytes = encodeBottomLine(nav, prefs)
        payload[11] = bottomBytes[0]
        payload[12] = bottomBytes[1]
        payload[13] = bottomBytes[2]

        return Crc16Ccitt.appendCrc(payload)
    }

    fun encodeDistance(meters: Int): Pair<Int, Byte> {
        val clamped = meters.coerceAtLeast(0)
        return if (clamped <= 999) {
            clamped to 0x01.toByte()
        } else {
            val kmTimes10 = (clamped / 100.0).roundToInt().coerceIn(10, 65535)
            kmTimes10 to 0x02.toByte()
        }
    }

    private fun encodeBottomLine(nav: NavState.Active, prefs: TripperDisplayPrefs): ByteArray {
        return when (prefs.bottomLineMode) {
            BottomLineMode.ETA -> {
                val h24 = nav.etaHour24
                val min = nav.etaMinute
                if (h24 == null || min == null) {
                    byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
                } else if (prefs.use24Hour) {
                    byteArrayOf(h24.coerceIn(0, 23).toByte(), min.coerceIn(0, 59).toByte(), 0x00)
                } else {
                    val h12Mod = h24.coerceIn(0, 23) % 12
                    val flag = if (h24 < 12) 0x40 else 0x80
                    byteArrayOf((h12Mod or flag).toByte(), min.coerceIn(0, 59).toByte(), 0x00)
                }
            }
            BottomLineMode.TIME_REMAINING -> {
                val rem = nav.remainingMinutes
                if (rem == null) {
                    byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
                } else {
                    val hours = (rem / 60).coerceIn(0, 99)
                    val mins = (rem % 60).coerceIn(0, 59)
                    byteArrayOf(hours.toByte(), mins.toByte(), 0x00)
                }
            }
            BottomLineMode.TOTAL_DISTANCE -> {
                val totalM = nav.totalDistanceMeters
                if (totalM == null) {
                    byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
                } else {
                    val (v, u) = encodeDistance(totalM)
                    byteArrayOf(((v ushr 8) and 0xFF).toByte(), (v and 0xFF).toByte(), u)
                }
            }
        }
    }

    private fun angularDistance(a: Float, b: Float): Float {
        val diff = kotlin.math.abs(a - b) % 360f
        return if (diff > 180f) 360f - diff else diff
    }
}
