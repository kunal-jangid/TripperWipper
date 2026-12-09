package com.tripperwipper.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tripperwipper.app.BuildConfig
import com.tripperwipper.app.data.PairingPrefs
import com.tripperwipper.app.protocol.BottomLineMode
import com.tripperwipper.app.protocol.DayNightMode
import com.tripperwipper.app.protocol.IdleScreenMode
import com.tripperwipper.app.protocol.TrafficHandedness
import com.tripperwipper.app.protocol.TripperDisplayPrefs
import com.tripperwipper.app.ui.theme.HunterColors
import com.tripperwipper.app.ui.theme.OneUiShapes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    displayPrefs: TripperDisplayPrefs,
    pairingPrefs: PairingPrefs,
    minRideDistanceMeters: Int,
    arePermissionsGranted: Boolean,
    isNotificationListenerEnabled: Boolean,
    isBatteryUnrestricted: Boolean,
    onAssociateCompanionDevice: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    onUpdateDisplayPrefs: (TripperDisplayPrefs) -> Unit,
    onResetPairing: () -> Unit,
    onUpdateMinRideDistance: (Int) -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HunterColors.AmoledBlack)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
            Text(
                text = "Settings",
                color = HunterColors.CrispWhite,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "System Permissions & Tripper Pod Preferences",
                color = HunterColors.MutedSlate,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // System Permissions Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiSurface),
            shape = OneUiShapes.CardShape
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "System Permissions",
                    color = HunterColors.CrispWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )

                ChecklistRow(
                    title = "1. BLE & Location Permissions",
                    subtitle = if (arePermissionsGranted) {
                        "Granted • Ready for GPS telemetry & speed logging"
                    } else {
                        "Required for 1.5s ride telemetry and GPS tracking"
                    },
                    actionLabel = if (arePermissionsGranted) "Granted" else "Grant",
                    isConfigured = arePermissionsGranted,
                    onClick = onRequestPermissions
                )

                HorizontalDivider(color = HunterColors.OneUiDivider)
                ChecklistRow(
                    title = "2. Companion Device (RE_DISP)",
                    subtitle = if (pairingPrefs.isPaired) {
                        "Paired (${pairingPrefs.pairedMacAddress ?: "RE_DISP"})"
                    } else {
                        "Associate RE_DISP for 30s ignition auto-wake"
                    },
                    actionLabel = if (pairingPrefs.isPaired) "Re-pair" else "Associate",
                    isConfigured = pairingPrefs.isPaired,
                    onClick = onAssociateCompanionDevice
                )
                HorizontalDivider(color = HunterColors.OneUiDivider)
                ChecklistRow(
                    title = "3. Google Maps Notification Access",
                    subtitle = if (isNotificationListenerEnabled) {
                        "Active • Reading Google Maps directions"
                    } else {
                        "Enable TripperWipper Maps Bridge"
                    },
                    actionLabel = if (isNotificationListenerEnabled) "Active" else "Enable",
                    isConfigured = isNotificationListenerEnabled,
                    onClick = onOpenNotificationListenerSettings
                )

                HorizontalDivider(color = HunterColors.OneUiDivider)
                ChecklistRow(
                    title = "4. Unrestricted Battery",
                    subtitle = if (isBatteryUnrestricted) {
                        "Unrestricted • Background GPS protected"
                    } else {
                        "Prevent OS from pausing GPS during background rides"
                    },
                    actionLabel = if (isBatteryUnrestricted) "Active" else "Exempt",
                    isConfigured = isBatteryUnrestricted,
                    onClick = onRequestBatteryUnrestricted
                )
            }
        }

        // Display Preferences Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiSurface),
            shape = OneUiShapes.CardShape
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Tripper Pod Display Preferences",
                    color = HunterColors.CrispWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )

                Text(
                    text = "Idle Screen Mode",
                    color = HunterColors.MutedSlate,
                    fontSize = 12.sp
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = displayPrefs.idleScreenMode == IdleScreenMode.NATIVE_CLOCK,
                        shape = OneUiShapes.PillShape,
                        onClick = { onUpdateDisplayPrefs(displayPrefs.copy(idleScreenMode = IdleScreenMode.NATIVE_CLOCK)) },
                        label = { Text("Native Clock (Default)", maxLines = 1) }
                    )
                    FilterChip(
                        selected = displayPrefs.idleScreenMode == IdleScreenMode.GPS_COMPASS,
                        shape = OneUiShapes.PillShape,
                        onClick = { onUpdateDisplayPrefs(displayPrefs.copy(idleScreenMode = IdleScreenMode.GPS_COMPASS)) },
                        label = { Text("GPS Compass", maxLines = 1) }
                    )
                }

                Text(
                    text = "Bottom Line Metric",
                    color = HunterColors.MutedSlate,
                    fontSize = 12.sp
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = displayPrefs.bottomLineMode == BottomLineMode.ETA,
                        shape = OneUiShapes.PillShape,
                        onClick = { onUpdateDisplayPrefs(displayPrefs.copy(bottomLineMode = BottomLineMode.ETA)) },
                        label = { Text("Arrival Time (ETA)", maxLines = 1) }
                    )
                    FilterChip(
                        selected = displayPrefs.bottomLineMode == BottomLineMode.TIME_REMAINING,
                        shape = OneUiShapes.PillShape,
                        onClick = { onUpdateDisplayPrefs(displayPrefs.copy(bottomLineMode = BottomLineMode.TIME_REMAINING)) },
                        label = { Text("Time Remaining", maxLines = 1) }
                    )
                    FilterChip(
                        selected = displayPrefs.bottomLineMode == BottomLineMode.TOTAL_DISTANCE,
                        shape = OneUiShapes.PillShape,
                        onClick = { onUpdateDisplayPrefs(displayPrefs.copy(bottomLineMode = BottomLineMode.TOTAL_DISTANCE)) },
                        label = { Text("Total Distance", maxLines = 1) }
                    )
                }

                Text(
                    text = "Roundabout & U-Turn Traffic Handedness",
                    color = HunterColors.MutedSlate,
                    fontSize = 12.sp
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = displayPrefs.trafficHandedness == TrafficHandedness.LEFT_HAND,
                        shape = OneUiShapes.PillShape,
                        onClick = { onUpdateDisplayPrefs(displayPrefs.copy(trafficHandedness = TrafficHandedness.LEFT_HAND)) },
                        label = { Text("Left-Hand (India • 0x0B)", maxLines = 1) }
                    )
                    FilterChip(
                        selected = displayPrefs.trafficHandedness == TrafficHandedness.RIGHT_HAND,
                        shape = OneUiShapes.PillShape,
                        onClick = { onUpdateDisplayPrefs(displayPrefs.copy(trafficHandedness = TrafficHandedness.RIGHT_HAND)) },
                        label = { Text("Right-Hand (0x32)", maxLines = 1) }
                    )
                }

                Text(
                    text = "Day / Night Backlight Mode",
                    color = HunterColors.MutedSlate,
                    fontSize = 12.sp
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = displayPrefs.dayNightMode == DayNightMode.AUTO_SYSTEM,
                        shape = OneUiShapes.PillShape,
                        onClick = { onUpdateDisplayPrefs(displayPrefs.copy(dayNightMode = DayNightMode.AUTO_SYSTEM)) },
                        label = { Text("Auto (System)", maxLines = 1) }
                    )
                    FilterChip(
                        selected = displayPrefs.dayNightMode == DayNightMode.FORCE_DAY,
                        shape = OneUiShapes.PillShape,
                        onClick = { onUpdateDisplayPrefs(displayPrefs.copy(dayNightMode = DayNightMode.FORCE_DAY)) },
                        label = { Text("Always Day", maxLines = 1) }
                    )
                    FilterChip(
                        selected = displayPrefs.dayNightMode == DayNightMode.FORCE_NIGHT,
                        shape = OneUiShapes.PillShape,
                        onClick = { onUpdateDisplayPrefs(displayPrefs.copy(dayNightMode = DayNightMode.FORCE_NIGHT)) },
                        label = { Text("Always Night", maxLines = 1) }
                    )
                }

                HorizontalDivider(color = HunterColors.OneUiDivider)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Use 24-Hour Time Format",
                        color = HunterColors.CrispWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    )
                    Switch(
                        checked = displayPrefs.use24Hour,
                        onCheckedChange = { onUpdateDisplayPrefs(displayPrefs.copy(use24Hour = it)) }
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onResetPairing,
                    shape = OneUiShapes.PillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "Forget RE_DISP & Force New PIN (21 01)",
                        color = HunterColors.RebelRed,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // Minimum Ride Distance Threshold
                HorizontalDivider(color = HunterColors.OneUiDivider)
                Text(
                    text = "Minimum Ride Distance (Auto-Discard Short Rides)",
                    color = HunterColors.CrispWhite,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0 to "All", 500 to "0.5 km", 1000 to "1.0 km", 2000 to "2.0 km").forEach { (meters, label) ->
                        FilterChip(
                            selected = minRideDistanceMeters == meters,
                            onClick = { onUpdateMinRideDistance(meters) },
                            label = { Text(label, maxLines = 1, fontSize = 12.sp) },
                            shape = OneUiShapes.PillShape
                        )
                    }
                }
            }
        }

        // Backup & Restore Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiSurface),
            shape = OneUiShapes.CardShape
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Backup & Restore",
                    fontSize = 16.sp,
                    color = HunterColors.CrispWhite,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Export or restore all trips, GPS tracks, fuel mileage logs, and display preferences as a portable ZIP file.",
                    color = HunterColors.MutedSlate,
                    fontSize = 12.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportBackup,
                        shape = OneUiShapes.PillShape,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Export ZIP",
                            color = HunterColors.OneUiBlue,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = onRestoreBackup,
                        shape = OneUiShapes.PillShape,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Restore ZIP",
                            color = HunterColors.InstrumentAmber,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChecklistRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    isConfigured: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                color = HunterColors.CrispWhite,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            Text(
                text = subtitle,
                color = HunterColors.MutedSlate,
                fontSize = 12.sp
            )
        }
        Button(
            onClick = onClick,
            shape = OneUiShapes.PillShape,
            modifier = Modifier.defaultMinSize(minWidth = 96.dp, minHeight = 40.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isConfigured) HunterColors.OneUiElevated else HunterColors.OneUiBlue
            )
        ) {
            Text(
                text = actionLabel,
                color = if (isConfigured) HunterColors.OneUiGreen else HunterColors.CrispWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
