package com.tripperwipper.app.protocol

object TripperPacketDecoder {

    fun decode(packet: ByteArray): VirtualPodState {
        if (packet.size != 20) {
            return VirtualPodState(
                mode = VirtualPodMode.DISCONNECTED,
                rawPacketHex = Crc16Ccitt.formatHex(packet),
                crcValid = false
            )
        }
        val crcOk = Crc16Ccitt.verify(packet)
        val hex = Crc16Ccitt.formatHex(packet)
        val b0 = packet[0].toInt() and 0xFF
        val b1 = packet[1].toInt() and 0xFF

        if (b0 == 0x03 || b0 == 0x50 || (b0 == 0x21 && b1 == 0x00)) {
            return VirtualPodState(
                mode = VirtualPodMode.NATIVE_CLOCK,
                primaryIconLabel = "Native Clock",
                rawPacketHex = hex,
                crcValid = crcOk
            )
        }

        if (b0 == 0x21 && b1 == 0x01) {
            return VirtualPodState(
                mode = VirtualPodMode.PIN_ENTRY,
                primaryIconLabel = "Enter PIN from Pod",
                rawPacketHex = hex,
                crcValid = crcOk
            )
        }

        if (b0 == 0x10 && b1 == 0x11) {
            val iconByte = packet[2]
            val iconUnsigned = iconByte.toInt() and 0xFF
            val nightAndIntensity = packet[6].toInt() and 0xFF
            val isNight = (nightAndIntensity and 0x01) == 1
            val intensity = (nightAndIntensity and 0xF0) ushr 4

            if (iconUnsigned == 0x41) {
                val sectorByte = packet[14]
                val dirLabel = when (sectorByte.toInt() and 0xFF) {
                    0x10 -> "N"
                    0x50 -> "NE"
                    0x20 -> "E"
                    0x70 -> "SE"
                    0x40 -> "S"
                    0x80 -> "SW"
                    0x30 -> "W"
                    0x60 -> "NW"
                    else -> "N"
                }
                return VirtualPodState(
                    mode = VirtualPodMode.COMPASS,
                    primaryIconCode = iconByte,
                    primaryIconLabel = "Compass ($dirLabel)",
                    compassDirection = dirLabel,
                    compassBearingSectorByte = sectorByte,
                    isNight = isNight,
                    rawPacketHex = hex,
                    crcValid = crcOk
                )
            }

            if (iconUnsigned == 0x45) {
                return VirtualPodState(
                    mode = VirtualPodMode.ROUTE_STARTED,
                    primaryIconCode = iconByte,
                    primaryIconLabel = "Route Started",
                    isNight = isNight,
                    rawPacketHex = hex,
                    crcValid = crcOk
                )
            }

            if (iconUnsigned == 0x1C) {
                return VirtualPodState(
                    mode = VirtualPodMode.REROUTING,
                    primaryIconCode = iconByte,
                    primaryIconLabel = "Rerouting...",
                    isNight = isNight,
                    rawPacketHex = hex,
                    crcValid = crcOk
                )
            }

            val rawDist = ((packet[3].toInt() and 0xFF) shl 8) or (packet[4].toInt() and 0xFF)
            val distUnit = packet[5].toInt() and 0xFF
            val distText = when (distUnit) {
                1 -> "$rawDist m"
                2 -> "%.1f km".format(rawDist / 10.0)
                else -> "$rawDist"
            }

            val bottomLineText = decodeBottomLine(packet[11], packet[12], packet[13])

            return VirtualPodState(
                mode = VirtualPodMode.NAVIGATION,
                primaryIconCode = iconByte,
                primaryIconLabel = TripperIcon.labelForCode(iconByte),
                nextIconCode = packet[7],
                distanceText = distText,
                bottomLineText = bottomLineText,
                isNight = isNight,
                intensityLevel = intensity,
                rawPacketHex = hex,
                crcValid = crcOk
            )
        }

        return VirtualPodState(
            mode = VirtualPodMode.NATIVE_CLOCK,
            rawPacketHex = hex,
            crcValid = crcOk
        )
    }

    private fun decodeBottomLine(b11: Byte, b12: Byte, b13: Byte): String {
        val u11 = b11.toInt() and 0xFF
        val u12 = b12.toInt() and 0xFF
        val u13 = b13.toInt() and 0xFF
        if (u11 == 0xFF && u12 == 0xFF && u13 == 0xFF) return ""

        if (u13 == 0x01 || u13 == 0x02) {
            val rawDist = (u11 shl 8) or u12
            return if (u13 == 1) "$rawDist m" else "%.1f km".format(rawDist / 10.0)
        }

        if ((u11 and 0xC0) != 0) {
            val isAm = (u11 and 0x40) != 0
            val h12 = (u11 and 0x3F).let { if (it == 0) 12 else it }
            return "%d:%02d %s".format(h12, u12, if (isAm) "AM" else "PM")
        }

        return "%02d:%02d".format(u11, u12)
    }
}
