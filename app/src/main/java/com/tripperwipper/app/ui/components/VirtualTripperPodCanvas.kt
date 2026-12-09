package com.tripperwipper.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tripperwipper.app.protocol.TripperIcon
import com.tripperwipper.app.protocol.VirtualPodMode
import com.tripperwipper.app.protocol.VirtualPodState
import com.tripperwipper.app.ui.theme.HunterColors
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun VirtualTripperPodCanvas(
    podState: VirtualPodState,
    brandUpper: String = "ROYAL ENFIELD",
    modifier: Modifier = Modifier
) {
    val isNight = podState.isNight || podState.mode == VirtualPodMode.DISCONNECTED
    val dialBg = if (isNight) Color(0xFF0A0B0E) else Color(0xFFF1F5F9)
    val primaryFg = if (isNight) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val accentOrange = Color(0xFFFF6B00)

    Box(
        modifier = modifier
            .size(230.dp)
            .clip(CircleShape)
            .background(Color(0xFF1E222A))
            .border(6.dp, Color(0xFF2E3440), CircleShape)
            .padding(14.dp)
            .clip(CircleShape)
            .background(dialBg),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Outer Tripper Pod instrument ring
            drawCircle(
                color = accentOrange.copy(alpha = 0.85f),
                radius = size.minDimension / 2f - 4.dp.toPx(),
                style = Stroke(width = 3.dp.toPx())
            )
        }

        when (podState.mode) {
            VirtualPodMode.DISCONNECTED, VirtualPodMode.NATIVE_CLOCK -> {
                val timeStr = LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm a"))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = brandUpper,
                        color = accentOrange,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = timeStr,
                        color = primaryFg,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (podState.mode == VirtualPodMode.DISCONNECTED) "STANDBY" else "TRIPPER CLOCK",
                        color = primaryFg.copy(alpha = 0.6f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            VirtualPodMode.PIN_ENTRY -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "PAIRING PIN",
                        color = accentOrange,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "* * * * * *",
                        color = primaryFg,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Check Pod Screen",
                        color = primaryFg.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
            }

            VirtualPodMode.COMPASS -> {
                val angle = when (podState.compassDirection) {
                    "N" -> 0f
                    "NE" -> 45f
                    "E" -> 90f
                    "SE" -> 135f
                    "S" -> 180f
                    "SW" -> 225f
                    "W" -> 270f
                    "NW" -> 315f
                    else -> 0f
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(modifier = Modifier.size(84.dp)) {
                        rotate(angle) {
                            drawLine(
                                color = accentOrange,
                                start = center,
                                end = Offset(center.x, 10.dp.toPx()),
                                strokeWidth = 6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = primaryFg.copy(alpha = 0.4f),
                                start = center,
                                end = Offset(center.x, size.height - 10.dp.toPx()),
                                strokeWidth = 5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    Text(
                        text = podState.compassDirection,
                        color = primaryFg,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            VirtualPodMode.ROUTE_STARTED, VirtualPodMode.REROUTING, VirtualPodMode.NAVIGATION -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(12.dp)
                ) {
                    ManeuverArrowGlyph(
                        iconCode = podState.primaryIconCode,
                        tint = accentOrange,
                        secondaryTint = primaryFg
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = podState.distanceText.ifBlank { podState.primaryIconLabel },
                        color = primaryFg,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = podState.primaryIconLabel,
                        color = primaryFg.copy(alpha = 0.75f),
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                    if (podState.bottomLineText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = podState.bottomLineText,
                                color = accentOrange,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            if (podState.nextIconCode != TripperIcon.BLANK.code) {
                                Text(
                                    text = "  • Next: ${TripperIcon.labelForCode(podState.nextIconCode)}",
                                    color = primaryFg.copy(alpha = 0.7f),
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManeuverArrowGlyph(
    iconCode: Byte,
    tint: Color,
    secondaryTint: Color
) {
    val unsigned = iconCode.toInt() and 0xFF
    Canvas(modifier = Modifier.size(64.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 6.dp.toPx()

        if (unsigned in 0x0B..0x13 || unsigned in 0x32..0x3A || unsigned == 0x0A || unsigned == 0x31) {
            // Roundabout ring + exit stem
            drawCircle(
                color = tint,
                radius = w * 0.28f,
                style = Stroke(width = stroke)
            )
            drawLine(
                color = secondaryTint,
                start = Offset(w * 0.5f, h * 0.92f),
                end = Offset(w * 0.5f, h * 0.78f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            return@Canvas
        }

        val angleDeg = when (unsigned) {
            0x14 -> -90f // Turn Left
            0x15 -> 90f  // Turn Right
            0x16 -> -135f // Sharp Left
            0x17 -> 135f  // Sharp Right
            0x18, 0x28, 0x2E, 0x06, 0x04 -> -45f // Slight / Keep / Exit Left
            0x19, 0x27, 0x2D, 0x05, 0x03 -> 45f  // Slight / Keep / Exit Right
            0x1A, 0x3D -> 180f // U-Turn
            else -> 0f // Straight / Destination
        }

        rotate(angleDeg) {
            drawLine(
                color = tint,
                start = Offset(w * 0.5f, h * 0.85f),
                end = Offset(w * 0.5f, h * 0.18f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.5f, h * 0.18f),
                end = Offset(w * 0.25f, h * 0.42f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.5f, h * 0.18f),
                end = Offset(w * 0.75f, h * 0.42f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}
