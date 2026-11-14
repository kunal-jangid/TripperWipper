package com.tripperwipper.app.scraper

import com.tripperwipper.app.protocol.TrafficHandedness
import com.tripperwipper.app.protocol.TripperIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapsNotificationParserTest {

    @Test
    fun `parses standard turn left distance and subText ETA`() {
        val result = MapsNotificationParser.parse(
            title = "250 m",
            text = "Turn left onto 100 Feet Rd",
            subText = "18 min · 6.2 km · 10:45 AM",
            bitmapDHash = null,
            handedness = TrafficHandedness.LEFT_HAND
        )
        val nav = result.navState
        assertEquals(TripperIcon.TURN_LEFT, nav.primaryIcon)
        assertEquals(250, nav.distanceMeters)
        assertEquals(18, nav.remainingMinutes)
        assertEquals(6200, nav.totalDistanceMeters)
        assertEquals(10, nav.etaHour24)
        assertEquals(45, nav.etaMinute)
        assertFalse(result.wasUnmatched)
    }

    @Test
    fun `parses roundabout exit with India left-hand vs right-hand handedness`() {
        val lht = MapsNotificationParser.parse(
            title = "1.4 km",
            text = "At the roundabout, take the 2nd exit onto NH 48",
            subText = "1 hr 5 min · 45 km · 2:15 PM",
            bitmapDHash = null,
            handedness = TrafficHandedness.LEFT_HAND
        )
        assertEquals(0x0C.toByte(), lht.navState.resolvedPrimaryByte)
        assertEquals(1400, lht.navState.distanceMeters)
        assertEquals(65, lht.navState.remainingMinutes)
        assertEquals(45_000, lht.navState.totalDistanceMeters)
        assertEquals(14, lht.navState.etaHour24)
        assertEquals(15, lht.navState.etaMinute)

        val rht = MapsNotificationParser.parse(
            title = "1.4 km",
            text = "At the roundabout, take the 2nd exit onto NH 48",
            subText = "1 hr 5 min · 45 km · 2:15 PM",
            bitmapDHash = null,
            handedness = TrafficHandedness.RIGHT_HAND
        )
        assertEquals(0x33.toByte(), rht.navState.resolvedPrimaryByte)
    }

    @Test
    fun `falls back to perceptual bitmap hash when text has only road name`() {
        val sampleTurnRightHash = 0x0F0F0F0F0F0F0F0FL
        val nearMatchHash = 0x0F0F0F0F0F0F0F0EL // Hamming distance = 1
        val result = MapsNotificationParser.parse(
            title = "80 m",
            text = "Mahatma Gandhi Road",
            subText = "5 min · 1.1 km · 18:20",
            bitmapDHash = nearMatchHash,
            handedness = TrafficHandedness.LEFT_HAND,
            customHashMappings = mapOf(sampleTurnRightHash to TripperIcon.TURN_RIGHT.code)
        )
        assertEquals(TripperIcon.TURN_RIGHT.code, result.navState.resolvedPrimaryByte)
        assertFalse(result.wasUnmatched)
        assertEquals(18, result.navState.etaHour24)
        assertEquals(20, result.navState.etaMinute)
    }

    @Test
    fun `flags unmatched maneuver when neither text nor bitmap hash matches`() {
        val result = MapsNotificationParser.parse(
            title = "400 m",
            text = "Outer Ring Road Flyover",
            subText = "12 min · 8.0 km · 9:05 AM",
            bitmapDHash = 0x123456789ABCDEF0L,
            handedness = TrafficHandedness.LEFT_HAND,
            customHashMappings = emptyMap()
        )
        assertTrue(result.wasUnmatched)
        assertEquals(TripperIcon.STRAIGHT.code, result.navState.resolvedPrimaryByte)
    }
}
