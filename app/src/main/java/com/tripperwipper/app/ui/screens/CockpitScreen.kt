package com.tripperwipper.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tripperwipper.app.ble.BikeProfile
import com.tripperwipper.app.protocol.NavState
import com.tripperwipper.app.protocol.TrafficHandedness
import com.tripperwipper.app.protocol.TripperIcon
import com.tripperwipper.app.protocol.VirtualPodState
import com.tripperwipper.app.scraper.UnmatchedManeuverEntry
import com.tripperwipper.app.service.BleConnectionPhase
import com.tripperwipper.app.service.LiveTelemetryState
import com.tripperwipper.app.ui.components.VirtualTripperPodCanvas
import com.tripperwipper.app.ui.theme.HunterColors
import com.tripperwipper.app.ui.theme.OneUiShapes

enum class CockpitViewMode(val label: String) {
    BOTH("Dial & Map"),
    MAP("Map Only"),
    DIAL("Dial Only")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CockpitScreen(
    blePhase: BleConnectionPhase,
    podState: VirtualPodState,
    telemetry: LiveTelemetryState,
    deskSimEnabled: Boolean,
    packetRate: Float,
    unmatchedLog: List<UnmatchedManeuverEntry>,
    handedness: TrafficHandedness,
    onScanAndConnectClick: () -> Unit,
    onSubmitPin: (String) -> Unit,
    onToggleDeskSim: (Boolean) -> Unit,
    onInjectNavState: (NavState) -> Unit,
    onStartManualRide: () -> Unit,
    onEndRideNow: () -> Unit,
    onToggleSimulatedRide: (Boolean) -> Unit,
    bikeProfile: BikeProfile = BikeProfile.ROYAL_ENFIELD_HUNTER_350
) {
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    if (showPinDialog || blePhase == BleConnectionPhase.PIN_REQUIRED) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = HunterColors.OneUiSurface,
            shape = OneUiShapes.CardShape,
            title = {
                Text(
                    text = "Enter ${bikeProfile.displayUnitName} PIN",
                    color = HunterColors.CrispWhite,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Enter the 6-digit PIN shown on your Royal Enfield Tripper Pod display:",
                        color = HunterColors.MutedSlate,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 6) pinInput = it.filter(Char::isDigit) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        label = { Text("6-Digit PIN") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = pinInput.length == 6,
                    shape = OneUiShapes.PillShape,
                    colors = ButtonDefaults.buttonColors(containerColor = HunterColors.OneUiBlue, contentColor = HunterColors.OnPrimaryAccent),
                    onClick = {
                        onSubmitPin(pinInput)
                        showPinDialog = false
                    }
                ) {
                    Text("Pair & Save", maxLines = 1)
                }
            },
            dismissButton = {
                OutlinedButton(
                    shape = OneUiShapes.PillShape,
                    onClick = { showPinDialog = false }
                ) {
                    Text("Cancel", maxLines = 1)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(HunterColors.AmoledBlack),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // One UI 9 Viewing Header
        item {
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                Text(
                    text = "TripperWipper",
                    color = HunterColors.CrispWhite,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = bikeProfile.companionSubtitle,
                    color = HunterColors.MutedSlate,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 1. Tripper Pod Display Section (Top)
        item {
            val isStandby = blePhase == BleConnectionPhase.DISCONNECTED
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(OneUiShapes.CardShape)
                .then(
                    if (isStandby) {
                        Modifier.clickable(onClick = onScanAndConnectClick)
                    } else Modifier
                ),
            colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiSurface),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            shape = OneUiShapes.CardShape
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live ${bikeProfile.displayUnitName} Mirror",
                        color = HunterColors.MutedSlate,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isStandby) {
                        Box(
                            modifier = Modifier
                                .clip(OneUiShapes.PillShape)
                                .background(HunterColors.OneUiBlue.copy(alpha = 0.15f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Tap Pod to Connect",
                                color = HunterColors.OneUiBlue,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Box(modifier = Modifier.padding(vertical = 4.dp)) {
                    VirtualTripperPodCanvas(
                        podState = podState,
                        brandUpper = bikeProfile.brandUpper,
                        modifier = if (isStandby) {
                            Modifier.clickable(onClick = onScanAndConnectClick)
                        } else Modifier
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                if (isStandby) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Standby | Tap to scan & connect ${bikeProfile.deviceLabel}",
                        color = HunterColors.MutedSlate,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        }

        // 2. Bluetooth Companion Card
        item {
            val isConnected = blePhase == BleConnectionPhase.CONNECTED_CLOCK ||
                blePhase == BleConnectionPhase.CONNECTED_COMPASS ||
                blePhase == BleConnectionPhase.CONNECTED_NAVIGATING

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiSurface),
                shape = OneUiShapes.CardShape
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isConnected -> HunterColors.OneUiGreen
                                        blePhase == BleConnectionPhase.SCANNING ||
                                            blePhase == BleConnectionPhase.CONNECTING -> HunterColors.InstrumentAmber
                                        else -> HunterColors.MutedSlate
                                    }
                                )
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${bikeProfile.displayUnitName} (${bikeProfile.deviceLabel})",
                                color = HunterColors.MutedSlate,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = blePhase.label,
                                color = HunterColors.CrispWhite,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = onScanAndConnectClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = OneUiShapes.PillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = HunterColors.OneUiBlue, contentColor = HunterColors.OnPrimaryAccent)
                    ) {
                        Text(
                            text = if (isConnected) "Reconnect ${bikeProfile.deviceLabel}" else "Scan & Connect ${bikeProfile.deviceLabel}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    if (telemetry.isInGracePeriod) {
                        Text(
                            text = "Disconnect grace period active: ride stays open for ${telemetry.graceSecondsRemaining}s",
                            color = HunterColors.InstrumentAmber,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        // 3. Ride Telemetry & Start/End Ride Controls Card
        item {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiSurface),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            shape = OneUiShapes.CardShape
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ride & Speed Telemetry",
                        color = HunterColors.CrispWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val statusText = when {
                        telemetry.isInGracePeriod -> "Grace ${telemetry.graceSecondsRemaining}s"
                        telemetry.isRecording && telemetry.isSimulatedRide -> "Demo Active"
                        telemetry.isRecording -> "Recording GPS"
                        else -> "Standby"
                    }
                    val statusColor = when {
                        telemetry.isInGracePeriod -> HunterColors.InstrumentAmber
                        telemetry.isRecording -> HunterColors.OneUiGreen
                        else -> HunterColors.MutedSlate
                    }
                    Box(
                        modifier = Modifier
                            .clip(OneUiShapes.PillShape)
                            .background(HunterColors.OneUiElevated)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = statusText,
                            color = statusColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                // 2x2 Grid so numbers never crunch horizontally
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryMetricTile(
                        modifier = Modifier.weight(1f),
                        label = "CURRENT SPEED",
                        value = "%.0f km/h".format(telemetry.currentSpeedKmh),
                        valueColor = Color(telemetry.currentSpeedBracket.colorHex)
                    )
                    TelemetryMetricTile(
                        modifier = Modifier.weight(1f),
                        label = "TOP SPEED",
                        value = "%.0f km/h".format(telemetry.topSpeedKmh),
                        valueColor = HunterColors.InstrumentAmber
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryMetricTile(
                        modifier = Modifier.weight(1f),
                        label = "DISTANCE",
                        value = "%.2f km".format(telemetry.totalDistanceMeters / 1000.0),
                        valueColor = HunterColors.CrispWhite
                    )
                    TelemetryMetricTile(
                        modifier = Modifier.weight(1f),
                        label = "MOVING TIME",
                        value = formatDurationMs(telemetry.movingDurationMs),
                        valueColor = HunterColors.CrispWhite
                    )
                }

                // Explicit Start Ride / End Ride Controls
                if (!telemetry.isRecording) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onStartManualRide,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = OneUiShapes.PillShape,
                            colors = ButtonDefaults.buttonColors(containerColor = HunterColors.OneUiBlue, contentColor = HunterColors.OnPrimaryAccent),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Start GPS Ride",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { onToggleSimulatedRide(true) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = OneUiShapes.PillShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Start Demo Ride",
                                color = HunterColors.CrispWhite,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onEndRideNow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                        shape = OneUiShapes.PillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = HunterColors.RebelRed)
                    ) {
                        Text(
                            text = "End Ride & Save to History",
                            color = HunterColors.CrispWhite,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun TelemetryMetricTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    valueColor: Color
) {
    Column(
        modifier = modifier
            .clip(OneUiShapes.InnerTileShape)
            .background(HunterColors.OneUiElevated)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            color = HunterColors.MutedSlate,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun formatDurationMs(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0) {
        "%d:%02d:%02d".format(hrs, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}
