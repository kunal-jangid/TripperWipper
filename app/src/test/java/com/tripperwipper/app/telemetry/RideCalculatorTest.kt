package com.tripperwipper.app.telemetry

import com.tripperwipper.app.data.RideSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RideCalculatorTest {

    @Test
    fun `classifies speeds into the 4 Hunter 350 speed brackets`() {
        assertEquals(SpeedBracket.SLOW_TRAFFIC, SpeedBracket.fromSpeedKmh(12.5f))
        assertEquals(SpeedBracket.CITY, SpeedBracket.fromSpeedKmh(20.0f))
        assertEquals(SpeedBracket.CITY, SpeedBracket.fromSpeedKmh(49.9f))
        assertEquals(SpeedBracket.CRUISING, SpeedBracket.fromSpeedKmh(50.0f))
        assertEquals(SpeedBracket.CRUISING, SpeedBracket.fromSpeedKmh(79.9f))
        assertEquals(SpeedBracket.SPIRITED, SpeedBracket.fromSpeedKmh(80.0f))
    }

    @Test
    fun `counts only intervals with speed at least 3 kmh as moving time`() {
        val points = listOf(
            RidePointSample(timestampEpochMs = 0L, lat = 12.9716, lng = 77.5946, speedKmh = 0.0f),
            // 10s stopped at traffic light (1.5 km/h < 3.0 km/h) -> not moving
            RidePointSample(timestampEpochMs = 10_000L, lat = 12.9716, lng = 77.5946, speedKmh = 1.5f),
            // 20s moving at 36 km/h (10 m/s -> ~200m north)
            RidePointSample(timestampEpochMs = 30_000L, lat = 12.9734, lng = 77.5946, speedKmh = 36.0f),
            // 20s moving at 72 km/h (20 m/s -> ~400m north)
            RidePointSample(timestampEpochMs = 50_000L, lat = 12.9770, lng = 77.5946, speedKmh = 72.0f)
        )
        val summary = RideCalculator.computeSummary(points)
        assertEquals(50_000L, summary.totalElapsedMs)
        assertEquals(40_000L, summary.totalMovingMs)
        assertEquals(72.0f, summary.topSpeedKmh, 0.01f)
        assertTrue(summary.totalDistanceMeters > 550.0)
        assertTrue(summary.avgMovingSpeedKmh in 50.0f..58.0f)
    }

    @Test
    fun `discards micro rides shorter than 60s or 100m`() {
        assertTrue(RideCalculator.shouldDiscardMicroRide(totalElapsedMs = 45_000L, totalDistanceMeters = 300.0))
        assertTrue(RideCalculator.shouldDiscardMicroRide(totalElapsedMs = 120_000L, totalDistanceMeters = 85.0))
        assertFalse(RideCalculator.shouldDiscardMicroRide(totalElapsedMs = 95_000L, totalDistanceMeters = 450.0))
    }

    @Test
    fun `ride session defaults to unsynced offline-first state for Supabase readiness`() {
        val session = RideSession(
            startTimeEpochMs = 1_700_000_000_000L,
            endTimeEpochMs = 1_700_000_600_000L,
            totalDistanceMeters = 4200.0,
            totalElapsedMs = 600_000L,
            totalMovingMs = 540_000L,
            avgMovingSpeedKmh = 28.0f,
            topSpeedKmh = 64.0f,
            startLat = 12.9716,
            startLng = 77.5946,
            endLat = 12.9916,
            endLng = 77.6146,
            isActive = false
        )
        assertFalse(session.syncedToCloud)
        assertNull(session.remoteId)
        assertNull(session.userId)
    }
}
