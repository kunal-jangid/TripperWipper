package com.tripperwipper.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tripperwipper.app.ble.BikeProfile
import com.tripperwipper.app.data.RideEntity
import com.tripperwipper.app.data.RidePointEntity
import com.tripperwipper.app.data.RideWithPoints
import com.tripperwipper.app.telemetry.SpeedBracket
import com.tripperwipper.app.ui.theme.HunterColors
import com.tripperwipper.app.ui.theme.OneUiShapes
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val OPENFREEMAP_FIORD_STYLE_URL = "https://tiles.openfreemap.org/styles/fiord"
private const val OPENFREEMAP_POSITRON_STYLE_URL = "https://tiles.openfreemap.org/styles/positron"

@Composable
fun RidesScreen(
    rides: List<RideEntity>,
    selectedRide: RideWithPoints?,
    onSelectRide: (Long?) -> Unit,
    onDeleteRide: (Long) -> Unit,
    onGroupRides: (List<Long>, String?) -> Unit,
    bikeProfile: BikeProfile = BikeProfile.ROYAL_ENFIELD_HUNTER_350,
    onExportGpx: (RideWithPoints) -> Unit
) {
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var groupNameInput by remember { mutableStateOf("") }

    if (showGroupDialog) {
        AlertDialog(
            onDismissRequest = { showGroupDialog = false },
            containerColor = HunterColors.OneUiSurface,
            shape = OneUiShapes.CardShape,
            title = {
                Text(
                    text = "Group ${selectedIds.size} Ride(s)",
                    color = HunterColors.CrispWhite,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = groupNameInput,
                    onValueChange = { groupNameInput = it },
                    label = { Text("Group Name (e.g. Nandi Hills Trip)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onGroupRides(selectedIds.toList(), groupNameInput)
                        showGroupDialog = false
                        groupNameInput = ""
                        selectionMode = false
                        selectedIds = emptySet()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HunterColors.OneUiBlue, contentColor = HunterColors.OnPrimaryAccent)
                ) {
                    Text("Save Group", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGroupDialog = false }) {
                    Text("Cancel", color = HunterColors.MutedSlate)
                }
            }
        )
    }

    if (selectedRide != null) {
        RideDetailMapView(
            rideWithPoints = selectedRide,
            onBack = { onSelectRide(null) },
            onDelete = {
                onDeleteRide(selectedRide.ride.id)
                onSelectRide(null)
            },
            onExportGpx = { onExportGpx(selectedRide) }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(HunterColors.AmoledBlack)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ride History",
                        color = HunterColors.CrispWhite,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "MapLibre + OpenFreeMap • Offline-First Room Storage",
                        color = HunterColors.MutedSlate,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (rides.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            selectionMode = !selectionMode
                            selectedIds = emptySet()
                        },
                        shape = OneUiShapes.PillShape
                    ) {
                        Text(
                            text = if (selectionMode) "Done" else "Select",
                            color = HunterColors.OneUiBlue,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            if (selectionMode && selectedIds.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showGroupDialog = true },
                        shape = OneUiShapes.PillShape,
                        colors = ButtonDefaults.buttonColors(containerColor = HunterColors.OneUiBlue, contentColor = HunterColors.OnPrimaryAccent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Group (${selectedIds.size})", color = Color.White, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            selectedIds.forEach { onDeleteRide(it) }
                            selectedIds = emptySet()
                            selectionMode = false
                        },
                        shape = OneUiShapes.PillShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = HunterColors.RebelRed)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete (${selectedIds.size})", color = HunterColors.RebelRed, maxLines = 1)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (rides.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiSurface),
                    shape = OneUiShapes.CardShape
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No Completed Rides Yet",
                            color = HunterColors.CrispWhite,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tap \"Start GPS Ride\" on the Cockpit tab, or connect your ${bikeProfile.shortName} ${bikeProfile.deviceLabel} to record automatically.",
                            color = HunterColors.MutedSlate,
                            fontSize = 14.sp
                        )
                    }
                }
            } else {
                val grouped = remember(rides) {
                    rides.groupBy { it.groupName?.takeIf { g -> g.isNotBlank() } }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    grouped.forEach { (groupName, groupRides) ->
                        if (groupName != null) {
                            item(key = "header_$groupName") {
                                Text(
                                    text = "📁 $groupName (${groupRides.size})",
                                    color = HunterColors.InstrumentAmber,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                        items(groupRides, key = { it.id }) { ride ->
                            val isSelected = selectedIds.contains(ride.id)
                            RideSummaryCard(
                                ride = ride,
                                selectionMode = selectionMode,
                                isSelected = isSelected,
                                onDeleteClick = { onDeleteRide(ride.id) },
                                onClick = {
                                    if (selectionMode) {
                                        selectedIds = if (isSelected) {
                                            selectedIds - ride.id
                                        } else {
                                            selectedIds + ride.id
                                        }
                                    } else {
                                        onSelectRide(ride.id)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RideSummaryCard(
    ride: RideEntity,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onDeleteClick: () -> Unit = {},
    onClick: () -> Unit
) {
    val formatter = remember {
        DateTimeFormatter.ofPattern("dd MMM yyyy • hh:mm a").withZone(ZoneId.systemDefault())
    }
    val dateStr = formatter.format(Instant.ofEpochMilli(ride.startTimeEpochMs))

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) HunterColors.OneUiElevated else HunterColors.OneUiSurface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = OneUiShapes.CardShape
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectionMode) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isSelected) HunterColors.OneUiBlue else HunterColors.MutedSlate
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = dateStr,
                    color = HunterColors.CrispWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "%.2f km".format(ride.totalDistanceMeters / 1000.0),
                    color = HunterColors.OneUiBlue,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    maxLines = 1
                )
                if (!selectionMode) {
                    IconButton(onClick = onDeleteClick) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete Ride",
                            tint = HunterColors.RebelRed
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatChip(
                    modifier = Modifier.weight(1f),
                    label = "MOVING",
                    value = formatDurationMs(ride.totalMovingMs)
                )
                MiniStatChip(
                    modifier = Modifier.weight(1f),
                    label = "AVG SPEED",
                    value = "%.1f km/h".format(ride.avgMovingSpeedKmh)
                )
                MiniStatChip(
                    modifier = Modifier.weight(1f),
                    label = "TOP SPEED",
                    value = "%.1f km/h".format(ride.topSpeedKmh)
                )
            }
        }
    }
}

@Composable
private fun MiniStatChip(
    modifier: Modifier = Modifier,
    label: String,
    value: String
) {
    Column(
        modifier = modifier
            .clip(OneUiShapes.InnerTileShape)
            .background(HunterColors.OneUiElevated)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = HunterColors.MutedSlate,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = HunterColors.CrispWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class PolylineSegment(
    val bracket: SpeedBracket,
    val points: List<LatLng>
)

@Composable
private fun RideDetailMapView(
    rideWithPoints: RideWithPoints,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    onExportGpx: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isDarkTheme = isSystemInDarkTheme()
    val mapStyleUrl = if (isDarkTheme) OPENFREEMAP_FIORD_STYLE_URL else OPENFREEMAP_POSITRON_STYLE_URL
    val ride = rideWithPoints.ride
    val sortedPoints = remember(rideWithPoints.points) {
        rideWithPoints.points.sortedBy { it.timestampEpochMs }
    }
    val segments = remember(sortedPoints) { buildSpeedBracketSegments(sortedPoints) }

    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply {
            onCreate(null)
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HunterColors.AmoledBlack)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top One UI Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onBack,
                shape = OneUiShapes.PillShape,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("Back", maxLines = 1)
            }
            Text(
                text = "Ride #${ride.id} • %.2f km".format(ride.totalDistanceMeters / 1000.0),
                color = HunterColors.CrispWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onExportGpx,
                    shape = OneUiShapes.PillShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("GPX", maxLines = 1)
                }
                Button(
                    onClick = onDelete,
                    shape = OneUiShapes.PillShape,
                    colors = ButtonDefaults.buttonColors(containerColor = HunterColors.RebelRed),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Delete", maxLines = 1)
                }
            }
        }

        // MapLibre + OpenFreeMap Vector Map Container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(OneUiShapes.CardShape)
                .background(HunterColors.OneUiSurface)
        ) {
            AndroidView(
                factory = { mapView },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    view.getMapAsync { map ->
                        map.setStyle(mapStyleUrl) {
                            map.clear()

                            segments.forEach { seg ->
                                map.addPolyline(
                                    PolylineOptions()
                                        .addAll(seg.points)
                                        .color(seg.bracket.colorHex.toInt())
                                        .width(5.5f)
                                )
                            }

                            sortedPoints.firstOrNull()?.let { start ->
                                map.addMarker(
                                    MarkerOptions()
                                        .position(LatLng(start.lat, start.lng))
                                        .title("Start")
                                )
                            }

                            if (sortedPoints.size > 1) {
                                sortedPoints.lastOrNull()?.let { end ->
                                    map.addMarker(
                                        MarkerOptions()
                                            .position(LatLng(end.lat, end.lng))
                                            .title("Finish")
                                    )
                                }
                            }

                            if (sortedPoints.size >= 2) {
                                val distinctCoords = sortedPoints
                                    .map { LatLng(it.lat, it.lng) }
                                    .distinct()
                                if (distinctCoords.size >= 2) {
                                    val boundsBuilder = LatLngBounds.Builder()
                                    distinctCoords.forEach { boundsBuilder.include(it) }
                                    runCatching {
                                        map.easeCamera(
                                            CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 96),
                                            650
                                        )
                                    }
                                } else {
                                    val only = distinctCoords.first()
                                    map.cameraPosition = CameraPosition.Builder()
                                        .target(only)
                                        .zoom(15.0)
                                        .build()
                                }
                            } else if (sortedPoints.size == 1) {
                                val pt = sortedPoints.first()
                                map.cameraPosition = CameraPosition.Builder()
                                    .target(LatLng(pt.lat, pt.lng))
                                    .zoom(15.0)
                                    .build()
                            }
                        }
                    }
                }
            )
        }

        // Analytics Breakdown & 2x2 Speed Legend Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiSurface),
            shape = OneUiShapes.CardShape
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MiniStatChip(
                        modifier = Modifier.weight(1f),
                        label = "MOVING TIME",
                        value = formatDurationMs(ride.totalMovingMs)
                    )
                    MiniStatChip(
                        modifier = Modifier.weight(1f),
                        label = "AVG SPEED",
                        value = "%.1f km/h".format(ride.avgMovingSpeedKmh)
                    )
                    MiniStatChip(
                        modifier = Modifier.weight(1f),
                        label = "TOP SPEED",
                        value = "%.1f km/h".format(ride.topSpeedKmh)
                    )
                }

                SpeedBracketDistributionBar(points = sortedPoints)

                // 2x2 Speed Bracket Legend so text never crunches on narrow screens
                val brackets = SpeedBracket.entries
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LegendItem(modifier = Modifier.weight(1f), bracket = brackets[0])
                        LegendItem(modifier = Modifier.weight(1f), bracket = brackets[1])
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LegendItem(modifier = Modifier.weight(1f), bracket = brackets[2])
                        LegendItem(modifier = Modifier.weight(1f), bracket = brackets[3])
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendItem(
    modifier: Modifier = Modifier,
    bracket: SpeedBracket
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(Color(bracket.colorHex))
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "${bracket.label} (${bracket.rangeText})",
            color = HunterColors.MutedSlate,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SpeedBracketDistributionBar(points: List<RidePointEntity>) {
    val total = points.size.coerceAtLeast(1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(HunterColors.OneUiElevated)
    ) {
        SpeedBracket.entries.forEach { bracket ->
            val count = points.count { it.speedBracket == bracket }
            val fraction = count.toFloat() / total.toFloat()
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .weight(fraction)
                        .fillMaxHeight()
                        .background(Color(bracket.colorHex))
                )
            }
        }
    }
}

private fun buildSpeedBracketSegments(points: List<RidePointEntity>): List<PolylineSegment> {
    if (points.size < 2) return emptyList()
    val segments = mutableListOf<PolylineSegment>()
    var currentBracket = points.first().speedBracket
    var currentList = mutableListOf(LatLng(points.first().lat, points.first().lng))

    for (i in 1 until points.size) {
        val pt = points[i]
        val latLng = LatLng(pt.lat, pt.lng)
        currentList.add(latLng)
        if (pt.speedBracket != currentBracket) {
            segments.add(PolylineSegment(currentBracket, currentList.toList()))
            currentBracket = pt.speedBracket
            currentList = mutableListOf(latLng)
        }
    }
    if (currentList.size >= 2) {
        segments.add(PolylineSegment(currentBracket, currentList))
    }
    return segments
}
