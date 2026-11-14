package com.tripperwipper.app.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripperPacketAssemblerTest {

    @Test
    fun `navigation packet encodes meters up to 999 with unit 1 and kmx10 above 999 with unit 2`() {
        val prefs = TripperDisplayPrefs(
            idleScreenMode = IdleScreenMode.NATIVE_CLOCK,
            bottomLineMode = BottomLineMode.ETA,
            use24Hour = true,
            dayNightMode = DayNightMode.FORCE_DAY,
            trafficHandedness = TrafficHandedness.LEFT_HAND
        )
        val nav250m = NavState.Active(
            primaryIcon = TripperIcon.TURN_LEFT,
            nextIcon = TripperIcon.BLANK,
            distanceMeters = 250,
            etaHour24 = 10,
            etaMinute = 45,
            remainingMinutes = 18,
            totalDistanceMeters = 5200,
            rawInstruction = "Turn left"
        )
        val pkt250 = TripperPacketAssembler.navigationPacket(nav250m, prefs, isNight = false)
        assertTrue(Crc16Ccitt.verify(pkt250))
        assertEquals(0x10.toByte(), pkt250[0])
        assertEquals(0x11.toByte(), pkt250[1])
        assertEquals(TripperIcon.TURN_LEFT.code, pkt250[2])
        assertEquals(0x00.toByte(), pkt250[3])
        assertEquals(250.toByte(), pkt250[4])
        assertEquals(0x01.toByte(), pkt250[5]) // unit 1 = meters
        assertEquals(0x00.toByte(), pkt250[6]) // >95m day -> 0x00
        assertEquals(10.toByte(), pkt250[11])  // 24h ETA hour
        assertEquals(45.toByte(), pkt250[12])  // ETA minute

        val nav22900m = nav250m.copy(distanceMeters = 22_900, etaHour24 = 14, etaMinute = 30)
        val pktKm = TripperPacketAssembler.navigationPacket(
            nav22900m,
            prefs.copy(use24Hour = false),
            isNight = true
        )
        val distVal = ((pktKm[3].toInt() and 0xFF) shl 8) or (pktKm[4].toInt() and 0xFF)
        assertEquals(229, distVal)
        assertEquals(0x02.toByte(), pktKm[5]) // unit 2 = km * 10
        assertEquals(0x01.toByte(), pktKm[6]) // night flag +1
        // 14:30 in 12h ETA scheme: hour 2 PM -> (2 | 0x80) = 0x82
        assertEquals(0x82.toByte(), pktKm[11])
        assertEquals(30.toByte(), pktKm[12])
    }

    @Test
    fun `roundabout exit encoding respects left-hand vs right-hand traffic setting`() {
        assertEquals(0x0C.toByte(), TripperIcon.roundaboutExitCode(2, TrafficHandedness.LEFT_HAND))
        assertEquals(0x33.toByte(), TripperIcon.roundaboutExitCode(2, TrafficHandedness.RIGHT_HAND))
    }

    @Test
    fun `compass packet applies 5-degree hysteresis on sector boundary`() {
        // N/NE boundary is 22.5 deg. At 20 deg -> N (0x10).
        val (_, sector1) = TripperPacketAssembler.compassPacket(20f, previousSectorByte = null, isNight = false)
        assertEquals(0x10.toByte(), sector1)
        // Moving slightly to 24.5 deg (within 22.5 + 5 = 27.5 deg hysteresis) keeps N (0x10)
        val (_, sector2) = TripperPacketAssembler.compassPacket(24.5f, previousSectorByte = sector1, isNight = false)
        assertEquals(0x10.toByte(), sector2)
        // Moving past 28 deg switches to NE (0x50)
        val (_, sector3) = TripperPacketAssembler.compassPacket(29f, previousSectorByte = sector2, isNight = false)
        assertEquals(0x50.toByte(), sector3)
    }

    @Test
    fun `decoder reconstructs VirtualPodState from navigation packet`() {
        val prefs = TripperDisplayPrefs()
        val nav = NavState.Active(
            primaryIcon = TripperIcon.SHARP_RIGHT,
            nextIcon = TripperIcon.KEEP_LANE_RIGHT,
            distanceMeters = 40,
            etaHour24 = 9,
            etaMinute = 15,
            remainingMinutes = 12,
            totalDistanceMeters = 3400,
            rawInstruction = "Sharp right"
        )
        val pkt = TripperPacketAssembler.navigationPacket(nav, prefs, isNight = true)
        val decoded = TripperPacketDecoder.decode(pkt)
        assertEquals(VirtualPodMode.NAVIGATION, decoded.mode)
        assertEquals(TripperIcon.SHARP_RIGHT.code, decoded.primaryIconCode)
        assertEquals("40 m", decoded.distanceText)
        assertEquals(true, decoded.isNight)
        assertTrue(decoded.crcValid)
    }
}
