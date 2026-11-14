package com.tripperwipper.app.scraper

import com.tripperwipper.app.protocol.NavState
import com.tripperwipper.app.protocol.TrafficHandedness
import com.tripperwipper.app.protocol.TripperIcon
import kotlin.math.roundToInt

data class UnmatchedManeuverEntry(
    val timestampMs: Long,
    val rawTitle: String,
    val rawText: String,
    val rawSubText: String,
    val dHashHex: String
)

data class ParseResult(
    val navState: NavState.Active,
    val wasUnmatched: Boolean
)

object MapsNotificationParser {

    private val DISTANCE_REGEX = Regex("""(\d+(?:[.,]\d+)?)\s*(km|m|ft|mi)\b""", RegexOption.IGNORE_CASE)
    private val ROUNDABOUT_EXIT_REGEX = Regex("""(\d+)(?:st|nd|rd|th)\s+exit""", RegexOption.IGNORE_CASE)
    private val TIME_REMAINING_HR_MIN_REGEX = Regex("""(?:(\d+)\s*h(?:r|ours?)?\s*)?(\d+)\s*min""", RegexOption.IGNORE_CASE)
    private val TIME_REMAINING_HR_ONLY_REGEX = Regex("""(\d+)\s*h(?:r|ours?)\b""", RegexOption.IGNORE_CASE)
    private val ETA_12H_REGEX = Regex("""\b(\d{1,2}):(\d{2})\s*(AM|PM)\b""", RegexOption.IGNORE_CASE)
    private val ETA_24H_REGEX = Regex("""\b([01]?\d|2[0-3]):(\d{2})\b""")

    fun parse(
        title: String,
        text: String,
        subText: String,
        bitmapDHash: Long?,
        handedness: TrafficHandedness,
        customHashMappings: Map<Long, Byte> = emptyMap()
    ): ParseResult {
        val combinedInstruction = "$title $text".trim()
        val distanceMeters = parseFirstDistanceMeters(title)
            ?: parseFirstDistanceMeters(text)
            ?: 0

        val maneuverMatch = classifyManeuverText(combinedInstruction, handedness)
        val (primaryIcon, customByte, nextIcon, matchedByText) = if (maneuverMatch != null) {
            maneuverMatch
        } else {
            val hashMatchedByte = bitmapDHash?.let { hash ->
                customHashMappings.entries
                    .minByOrNull { BitmapPerceptualHasher.hammingDistance(hash, it.key) }
                    ?.takeIf { BitmapPerceptualHasher.hammingDistance(hash, it.key) <= 8 }
                    ?.value
            }
            if (hashMatchedByte != null) {
                ManeuverMatch(TripperIcon.STRAIGHT, hashMatchedByte, TripperIcon.BLANK, true)
            } else {
                ManeuverMatch(TripperIcon.STRAIGHT, null, TripperIcon.BLANK, false)
            }
        }

        val totalDistanceMeters = parseFirstDistanceMeters(subText)
        val remainingMinutes = parseRemainingMinutes(subText)
        val (etaHour24, etaMinute) = parseEta(subText)
        val isRerouting = primaryIcon == TripperIcon.REROUTING

        val active = NavState.Active(
            primaryIcon = primaryIcon,
            customPrimaryIconByte = customByte,
            nextIcon = nextIcon,
            distanceMeters = distanceMeters,
            etaHour24 = etaHour24,
            etaMinute = etaMinute,
            remainingMinutes = remainingMinutes,
            totalDistanceMeters = totalDistanceMeters,
            rawInstruction = text.ifBlank { title },
            rawSubText = subText,
            isRerouting = isRerouting
        )

        return ParseResult(
            navState = active,
            wasUnmatched = !matchedByText
        )
    }

    private data class ManeuverMatch(
        val primary: TripperIcon,
        val customByte: Byte?,
        val next: TripperIcon,
        val matched: Boolean
    )

    private fun classifyManeuverText(
        rawText: String,
        handedness: TrafficHandedness
    ): ManeuverMatch? {
        val lower = rawText.lowercase()

        if (lower.contains("rerouting") || lower.contains("recalculating")) {
            return ManeuverMatch(TripperIcon.REROUTING, null, TripperIcon.BLANK, true)
        }

        if (lower.contains("roundabout") || ROUNDABOUT_EXIT_REGEX.containsMatchIn(lower)) {
            val exitMatch = ROUNDABOUT_EXIT_REGEX.find(lower)
            if (exitMatch != null) {
                val exitNum = exitMatch.groupValues[1].toIntOrNull() ?: 1
                val code = TripperIcon.roundaboutExitCode(exitNum, handedness)
                return ManeuverMatch(TripperIcon.ROUNDABOUT_CW_BASE, code, TripperIcon.BLANK, true)
            }
            val baseIcon = if (handedness == TrafficHandedness.LEFT_HAND) {
                TripperIcon.ROUNDABOUT_CW_BASE
            } else {
                TripperIcon.ROUNDABOUT_CCW_BASE
            }
            return ManeuverMatch(baseIcon, null, TripperIcon.BLANK, true)
        }

        if (lower.contains("u-turn") || lower.contains("u turn")) {
            val uTurnIcon = if (handedness == TrafficHandedness.LEFT_HAND) {
                TripperIcon.U_TURN_CW
            } else {
                TripperIcon.U_TURN_CCW
            }
            return ManeuverMatch(uTurnIcon, null, TripperIcon.BLANK, true)
        }

        if (lower.contains("destination") || lower.contains("arrive")) {
            return when {
                lower.contains("left") -> ManeuverMatch(TripperIcon.DESTINATION_LEFT, null, TripperIcon.BLANK, true)
                lower.contains("right") -> ManeuverMatch(TripperIcon.DESTINATION_RIGHT, null, TripperIcon.BLANK, true)
                else -> ManeuverMatch(TripperIcon.DESTINATION, null, TripperIcon.BLANK, true)
            }
        }

        if (lower.contains("sharp left")) return ManeuverMatch(TripperIcon.SHARP_LEFT, null, TripperIcon.BLANK, true)
        if (lower.contains("sharp right")) return ManeuverMatch(TripperIcon.SHARP_RIGHT, null, TripperIcon.BLANK, true)
        if (lower.contains("slight left")) return ManeuverMatch(TripperIcon.SLIGHT_LEFT, null, TripperIcon.BLANK, true)
        if (lower.contains("slight right")) return ManeuverMatch(TripperIcon.SLIGHT_RIGHT, null, TripperIcon.BLANK, true)

        if ((lower.contains("exit") || lower.contains("off-ramp") || lower.contains("ramp")) && lower.contains("left")) {
            return ManeuverMatch(TripperIcon.EXIT_SHARP_LEFT, null, TripperIcon.KEEP_LANE_LEFT, true)
        }
        if ((lower.contains("exit") || lower.contains("off-ramp") || lower.contains("ramp")) && lower.contains("right")) {
            return ManeuverMatch(TripperIcon.EXIT_SHARP_RIGHT, null, TripperIcon.KEEP_LANE_RIGHT, true)
        }

        if (lower.contains("fork left")) return ManeuverMatch(TripperIcon.FORK_LEFT, null, TripperIcon.BLANK, true)
        if (lower.contains("fork right")) return ManeuverMatch(TripperIcon.FORK_RIGHT, null, TripperIcon.BLANK, true)

        if (lower.contains("keep left")) return ManeuverMatch(TripperIcon.EXIT_SOFT_LEFT, null, TripperIcon.KEEP_LANE_LEFT, true)
        if (lower.contains("keep right")) return ManeuverMatch(TripperIcon.EXIT_SOFT_RIGHT, null, TripperIcon.KEEP_LANE_RIGHT, true)

        if (lower.contains("merge left")) return ManeuverMatch(TripperIcon.MERGE_LEFT, null, TripperIcon.BLANK, true)
        if (lower.contains("merge right")) return ManeuverMatch(TripperIcon.MERGE_RIGHT, null, TripperIcon.BLANK, true)
        if (lower.contains("merge")) return ManeuverMatch(TripperIcon.MERGE, null, TripperIcon.BLANK, true)

        if (lower.contains("turn left")) return ManeuverMatch(TripperIcon.TURN_LEFT, null, TripperIcon.BLANK, true)
        if (lower.contains("turn right")) return ManeuverMatch(TripperIcon.TURN_RIGHT, null, TripperIcon.BLANK, true)

        if (lower.contains("ferry")) return ManeuverMatch(TripperIcon.FERRY_BOAT, null, TripperIcon.BLANK, true)
        if (lower.contains("continue") || lower.contains("straight") || lower.startsWith("head ")) {
            return ManeuverMatch(TripperIcon.STRAIGHT, null, TripperIcon.BLANK, true)
        }

        return null
    }

    fun parseFirstDistanceMeters(input: String): Int? {
        val match = DISTANCE_REGEX.find(input) ?: return null
        val number = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val unit = match.groupValues[2].lowercase()
        return when (unit) {
            "km" -> (number * 1000.0).roundToInt()
            "m" -> number.roundToInt()
            "ft" -> (number * 0.3048).roundToInt()
            "mi" -> (number * 1609.34).roundToInt()
            else -> number.roundToInt()
        }
    }

    private fun parseRemainingMinutes(subText: String): Int? {
        val hmMatch = TIME_REMAINING_HR_MIN_REGEX.find(subText)
        if (hmMatch != null) {
            val hours = hmMatch.groupValues[1].toIntOrNull() ?: 0
            val mins = hmMatch.groupValues[2].toIntOrNull() ?: 0
            return hours * 60 + mins
        }
        val hOnly = TIME_REMAINING_HR_ONLY_REGEX.find(subText)
        if (hOnly != null) {
            val hours = hOnly.groupValues[1].toIntOrNull() ?: 0
            return hours * 60
        }
        return null
    }

    private fun parseEta(subText: String): Pair<Int?, Int?> {
        val m12 = ETA_12H_REGEX.find(subText)
        if (m12 != null) {
            val rawHour = m12.groupValues[1].toIntOrNull() ?: return null to null
            val min = m12.groupValues[2].toIntOrNull() ?: return null to null
            val amPm = m12.groupValues[3].uppercase()
            val hour24 = when {
                amPm == "AM" && rawHour == 12 -> 0
                amPm == "AM" -> rawHour
                amPm == "PM" && rawHour == 12 -> 12
                else -> (rawHour + 12).coerceAtMost(23)
            }
            return hour24 to min
        }
        val m24 = ETA_24H_REGEX.find(subText)
        if (m24 != null) {
            val hour24 = m24.groupValues[1].toIntOrNull() ?: return null to null
            val min = m24.groupValues[2].toIntOrNull() ?: return null to null
            return hour24 to min
        }
        return null to null
    }
}
