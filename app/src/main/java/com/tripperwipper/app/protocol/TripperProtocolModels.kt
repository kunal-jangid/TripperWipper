package com.tripperwipper.app.protocol

import java.util.UUID

object TripperProtocolConstants {
    const val DEVICE_NAME = "RE_DISP"
    val SERVICE_UUID: UUID = UUID.fromString("01FF0100-BA5E-F4EE-5CA1-EB1E5E4B1CE0")
    val CHARACTERISTIC_UUID: UUID = UUID.fromString("01FF0101-BA5E-F4EE-5CA1-EB1E5E4B1CE0")
    const val POST_DISCOVERY_DELAY_MS = 200L
    const val WATCHDOG_INTERVAL_MS = 1800L
    const val CLOCK_RESET_RECONNECT_DELAY_MS = 1000L
}

enum class IdleScreenMode {
    NATIVE_CLOCK,
    GPS_COMPASS
}

enum class BottomLineMode {
    ETA,
    TIME_REMAINING,
    TOTAL_DISTANCE
}

enum class DayNightMode {
    AUTO_SYSTEM,
    FORCE_DAY,
    FORCE_NIGHT
}

enum class TrafficHandedness {
    LEFT_HAND,  // India: clockwise roundabouts (0x0B + exit - 1), clockwise U-turn (0x1A)
    RIGHT_HAND  // Counter-clockwise roundabouts (0x32 + exit - 1), counter-clockwise U-turn (0x3D)
}

data class TripperDisplayPrefs(
    val idleScreenMode: IdleScreenMode = IdleScreenMode.NATIVE_CLOCK,
    val bottomLineMode: BottomLineMode = BottomLineMode.ETA,
    val use24Hour: Boolean = false,
    val dayNightMode: DayNightMode = DayNightMode.AUTO_SYSTEM,
    val trafficHandedness: TrafficHandedness = TrafficHandedness.LEFT_HAND
)

enum class TripperIcon(val code: Byte, val label: String) {
    DESTINATION(0x00, "Destination"),
    DESTINATION_LEFT(0x01, "Destination Left"),
    DESTINATION_RIGHT(0x02, "Destination Right"),
    MERGE_RIGHT(0x03, "Merge Right"),
    MERGE_LEFT(0x04, "Merge Left"),
    FORK_RIGHT(0x05, "Fork Right"),
    FORK_LEFT(0x06, "Fork Left"),
    OFF_RAMP_RIGHT(0x07, "Off-Ramp Right"),
    OFF_RAMP_LEFT(0x08, "Off-Ramp Left"),
    STRAIGHT(0x09, "Straight"),
    ROUNDABOUT_CW_BASE(0x0A, "Roundabout (CW)"),
    TURN_LEFT(0x14, "Turn Left"),
    TURN_RIGHT(0x15, "Turn Right"),
    SHARP_LEFT(0x16, "Sharp Left"),
    SHARP_RIGHT(0x17, "Sharp Right"),
    SLIGHT_LEFT(0x18, "Slight Left"),
    SLIGHT_RIGHT(0x19, "Slight Right"),
    U_TURN_CW(0x1A, "U-Turn (CW)"),
    MERGE(0x1B, "Merge"),
    REROUTING(0x1C, "Rerouting"),
    ON_RAMP_RIGHT(0x1D, "On-Ramp Right"),
    ON_RAMP_LEFT(0x1E, "On-Ramp Left"),
    EXIT_SOFT_RIGHT(0x27, "Keep Right"),
    EXIT_SOFT_LEFT(0x28, "Keep Left"),
    KEEP_LANE_LEFT(0x2B, "Keep Lane Left"),
    KEEP_LANE_RIGHT(0x2C, "Keep Lane Right"),
    EXIT_SHARP_RIGHT(0x2D, "Exit Right"),
    EXIT_SHARP_LEFT(0x2E, "Exit Left"),
    ROUNDABOUT_CCW_BASE(0x31, "Roundabout (CCW)"),
    DEPART(0x3C, "Depart"),
    U_TURN_CCW(0x3D, "U-Turn (CCW)"),
    FERRY_BOAT(0x3E, "Ferry"),
    COMPASS(0x41, "Compass"),
    ROUTE_STARTED(0x45, "Route Started"),
    BLANK(0xFF.toByte(), "Blank");

    companion object {
        fun roundaboutExitCode(exitNumber: Int, handedness: TrafficHandedness): Byte {
            val clamped = exitNumber.coerceIn(1, 9)
            val base = if (handedness == TrafficHandedness.LEFT_HAND) 0x0B else 0x32
            return (base + (clamped - 1)).toByte()
        }

        fun labelForCode(code: Byte): String {
            entries.firstOrNull { it.code == code }?.let { return it.label }
            val unsigned = code.toInt() and 0xFF
            return when (unsigned) {
                in 0x0B..0x13 -> "Roundabout (LHT) Exit ${unsigned - 0x0B + 1}"
                in 0x32..0x3A -> "Roundabout (RHT) Exit ${unsigned - 0x32 + 1}"
                else -> "Icon 0x%02X".format(unsigned)
            }
        }
    }
}

sealed interface NavState {
    data object Inactive : NavState
    data class Active(
        val primaryIcon: TripperIcon,
        val customPrimaryIconByte: Byte? = null,
        val nextIcon: TripperIcon = TripperIcon.BLANK,
        val distanceMeters: Int,
        val etaHour24: Int? = null,
        val etaMinute: Int? = null,
        val remainingMinutes: Int? = null,
        val totalDistanceMeters: Int? = null,
        val rawInstruction: String = "",
        val rawSubText: String = "",
        val isRerouting: Boolean = false
    ) : NavState {
        val resolvedPrimaryByte: Byte
            get() = customPrimaryIconByte ?: primaryIcon.code
    }
}

enum class VirtualPodMode {
    DISCONNECTED,
    NATIVE_CLOCK,
    COMPASS,
    NAVIGATION,
    ROUTE_STARTED,
    REROUTING,
    PIN_ENTRY
}

data class VirtualPodState(
    val mode: VirtualPodMode = VirtualPodMode.DISCONNECTED,
    val primaryIconCode: Byte = TripperIcon.BLANK.code,
    val primaryIconLabel: String = "Clock",
    val nextIconCode: Byte = TripperIcon.BLANK.code,
    val distanceText: String = "",
    val bottomLineText: String = "",
    val compassDirection: String = "N",
    val compassBearingSectorByte: Byte = 0x10,
    val isNight: Boolean = false,
    val intensityLevel: Int = 0,
    val rawPacketHex: String = "",
    val crcValid: Boolean = true
)
