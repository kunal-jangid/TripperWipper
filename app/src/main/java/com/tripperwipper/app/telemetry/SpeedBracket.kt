package com.tripperwipper.app.telemetry

enum class SpeedBracket(val label: String, val rangeText: String, val colorHex: Long) {
    SLOW_TRAFFIC("Traffic / Slow", "< 20 km/h", 0xFF3B82F6),
    CITY("City Commute", "20–50 km/h", 0xFF10B981),
    CRUISING("Cruising", "50–80 km/h", 0xFFF59E0B),
    SPIRITED("Spirited / Highway", "> 80 km/h", 0xFFEF4444);

    companion object {
        fun fromSpeedKmh(speedKmh: Float): SpeedBracket = when {
            speedKmh < 20.0f -> SLOW_TRAFFIC
            speedKmh < 50.0f -> CITY
            speedKmh < 80.0f -> CRUISING
            else -> SPIRITED
        }
    }
}
