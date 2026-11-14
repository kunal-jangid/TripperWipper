package com.tripperwipper.app.telemetry

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class RidePointSample(
    val timestampEpochMs: Long,
    val lat: Double,
    val lng: Double,
    val speedKmh: Float
)

data class RideSummaryMetrics(
    val totalDistanceMeters: Double,
    val totalElapsedMs: Long,
    val totalMovingMs: Long,
    val avgMovingSpeedKmh: Float,
    val topSpeedKmh: Float
)

object RideCalculator {
    const val MOVING_THRESHOLD_KMH = 3.0f
    const val MIN_RIDE_DURATION_MS = 60_000L
    const val MIN_RIDE_DISTANCE_METERS = 100.0
    const val DISCONNECT_GRACE_PERIOD_MS = 90_000L
    const val MAX_ACCEPTABLE_ACCURACY_METERS = 25.0f

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthRadiusMeters = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1.0 - a))
        return earthRadiusMeters * c
    }

    fun shouldDiscardMicroRide(totalElapsedMs: Long, totalDistanceMeters: Double): Boolean {
        return totalElapsedMs < MIN_RIDE_DURATION_MS || totalDistanceMeters < MIN_RIDE_DISTANCE_METERS
    }

    fun computeSummary(points: List<RidePointSample>): RideSummaryMetrics {
        if (points.isEmpty()) {
            return RideSummaryMetrics(0.0, 0L, 0L, 0f, 0f)
        }
        val sorted = points.sortedBy { it.timestampEpochMs }
        val totalElapsedMs = (sorted.last().timestampEpochMs - sorted.first().timestampEpochMs).coerceAtLeast(0L)
        var totalDistanceMeters = 0.0
        var totalMovingMs = 0L
        var topSpeedKmh = sorted.first().speedKmh

        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val curr = sorted[i]
            val dtMs = (curr.timestampEpochMs - prev.timestampEpochMs).coerceAtLeast(0L)
            topSpeedKmh = max(topSpeedKmh, curr.speedKmh)

            if (curr.speedKmh >= MOVING_THRESHOLD_KMH && dtMs in 1..30_000L) {
                totalMovingMs += dtMs
                totalDistanceMeters += haversineMeters(prev.lat, prev.lng, curr.lat, curr.lng)
            }
        }

        val avgMovingSpeedKmh = if (totalMovingMs > 0L) {
            val hours = totalMovingMs / 3_600_000.0
            ((totalDistanceMeters / 1000.0) / hours).toFloat()
        } else {
            0f
        }

        return RideSummaryMetrics(
            totalDistanceMeters = totalDistanceMeters,
            totalElapsedMs = totalElapsedMs,
            totalMovingMs = totalMovingMs,
            avgMovingSpeedKmh = avgMovingSpeedKmh,
            topSpeedKmh = topSpeedKmh
        )
    }
}
