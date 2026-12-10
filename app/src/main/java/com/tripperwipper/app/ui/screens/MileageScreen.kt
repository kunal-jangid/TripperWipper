package com.tripperwipper.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tripperwipper.app.ble.BikeProfile
import com.tripperwipper.app.telemetry.ComputedFuelEntry
import com.tripperwipper.app.telemetry.FuelMileageCalculator
import com.tripperwipper.app.telemetry.FuelTrackerSummary
import com.tripperwipper.app.ui.theme.HunterColors
import com.tripperwipper.app.ui.theme.OneUiShapes
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun MileageScreen(
    summary: FuelTrackerSummary,
    onAddFuelLog: (odometerKm: Double, fuelLiters: Double, pricePerLiter: Double) -> Unit,
    onDeleteFuelLog: (Long) -> Unit,
    onExportCsv: (FuelTrackerSummary) -> Unit,
    onImportCsv: () -> Unit,
    bikeProfile: BikeProfile = BikeProfile.ROYAL_ENFIELD_HUNTER_350
) {
    val isFirstSetup = summary.entriesNewestFirst.isEmpty()
    var showForm by remember(isFirstSetup) { mutableStateOf(isFirstSetup) }
    var odoInput by remember { mutableStateOf("") }
    var fuelInput by remember { mutableStateOf("") }
    var priceInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Live clock for read-only captured timestamp preview while form is open
    var capturedNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(showForm) {
        while (showForm) {
            capturedNowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val currentZone = remember { ZoneId.systemDefault() }
    val dateTimeFormatter = remember {
        DateTimeFormatter.ofPattern("dd MMM yyyy • hh:mm:ss a", Locale.getDefault())
    }
    val capturedDateTimeText = remember(capturedNowMs, currentZone) {
        val zdt = Instant.ofEpochMilli(capturedNowMs).atZone(currentZone)
        "${dateTimeFormatter.format(zdt)} (${currentZone.id})"
    }

    val parsedOdo = odoInput.toDoubleOrNull()
    val parsedFuel = fuelInput.toDoubleOrNull()
    val parsedPrice = priceInput.toDoubleOrNull()
    val liveTotalCost = if (parsedFuel != null && parsedPrice != null) {
        FuelMileageCalculator.calculateTotalCost(parsedFuel, parsedPrice)
    } else {
        0.0
    }

    val livePreviewMileage = if (!isFirstSetup && parsedOdo != null && parsedFuel != null && parsedFuel > 0.0) {
        val prevOdo = summary.latestOdometerKm ?: 0.0
        val delta = parsedOdo - prevOdo
        if (delta > 0.0) delta / parsedFuel else null
    } else {
        null
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(HunterColors.AmoledBlack)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // One UI 9 Header
        item {
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                Text(
                    text = "Mileage & Fuel",
                    color = HunterColors.CrispWhite,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = bikeProfile.refuelSubtitle,
                    color = HunterColors.MutedSlate,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 2x2 Summary Card + Action Row
        item {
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MileageStatTile(
                            modifier = Modifier.weight(1f),
                            label = "AVERAGE MILEAGE",
                            value = summary.averageKmPerLiter?.let { "%.1f km/L".format(it) } ?: "-- km/L",
                            valueColor = HunterColors.OneUiBlue
                        )
                        val lastColor = when (summary.lastIsAboveOrEqualAverage) {
                            true -> HunterColors.OneUiGreen
                            false -> HunterColors.RebelRed
                            null -> HunterColors.InstrumentAmber
                        }
                        val lastLabel = when {
                            summary.lastKmPerLiter != null -> "%.1f km/L".format(summary.lastKmPerLiter)
                            summary.entriesNewestFirst.size == 1 -> "Baseline Set"
                            else -> "-- km/L"
                        }
                        MileageStatTile(
                            modifier = Modifier.weight(1f),
                            label = "LAST REFUEL",
                            value = lastLabel,
                            valueColor = lastColor
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MileageStatTile(
                            modifier = Modifier.weight(1f),
                            label = "TOTAL FUEL",
                            value = "%.2f L".format(summary.totalFuelLiters),
                            valueColor = HunterColors.CrispWhite
                        )
                        MileageStatTile(
                            modifier = Modifier.weight(1f),
                            label = "TOTAL COST",
                            value = "₹%.0f".format(summary.totalCost),
                            valueColor = HunterColors.InstrumentAmber
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                validationError = null
                                showForm = !showForm
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = OneUiShapes.PillShape,
                            colors = ButtonDefaults.buttonColors(containerColor = HunterColors.OneUiBlue, contentColor = HunterColors.OnPrimaryAccent),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = if (isFirstSetup) "Initial Setup" else if (showForm) "Hide Form" else "+ Log Refuel",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { onExportCsv(summary) },
                            enabled = summary.entriesNewestFirst.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = OneUiShapes.PillShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Export CSV",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onImportCsv,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp),
                        shape = OneUiShapes.PillShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Import CSV",
                            color = HunterColors.InstrumentAmber,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Expandable Add Refuel / Initial Setup Card
        item {
            AnimatedVisibility(visible = showForm) {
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
                            text = if (isFirstSetup) {
                                "Initial Odometer & Refuel Setup"
                            } else {
                                "Log New Refuel"
                            },
                            color = HunterColors.CrispWhite,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = if (isFirstSetup) {
                                "Starting up: log your current odometer and refuel to establish your baseline. Mileage (km/L) will be calculated from your second refuel onwards."
                            } else {
                                "Previous odometer: ${"%.1f".format(summary.latestOdometerKm ?: 0.0)} km. Enter your current odometer reading, litres filled, and price/L."
                            },
                            color = HunterColors.MutedSlate,
                            fontSize = 13.sp
                        )

                        // Read-Only Auto-Captured Phone Date, Time & Timezone Tile
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(OneUiShapes.InnerTileShape)
                                .background(HunterColors.OneUiElevated)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "CAPTURED DATE & TIME (READ-ONLY • PHONE TIMEZONE)",
                                color = HunterColors.MutedSlate,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = capturedDateTimeText,
                                color = HunterColors.CrispWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedTextField(
                            value = odoInput,
                            onValueChange = {
                                odoInput = it.filter { ch -> ch.isDigit() || ch == '.' }
                                validationError = null
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            label = {
                                Text(
                                    if (isFirstSetup) {
                                        "Starting Odometer (km)"
                                    } else {
                                        "Current Odometer (km) • > ${"%.1f".format(summary.latestOdometerKm ?: 0.0)}"
                                    }
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = fuelInput,
                                onValueChange = {
                                    fuelInput = it.filter { ch -> ch.isDigit() || ch == '.' }
                                    validationError = null
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                label = { Text("Fuel (L)") },
                                modifier = Modifier.weight(1f)
                            )

                            OutlinedTextField(
                                value = priceInput,
                                onValueChange = {
                                    priceInput = it.filter { ch -> ch.isDigit() || ch == '.' }
                                    validationError = null
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                label = { Text("Price / L") },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Auto-Calculated Total Cost & Live Mileage Preview Banner
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(OneUiShapes.InnerTileShape)
                                .background(HunterColors.OneUiElevated)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "CALCULATED TOTAL COST",
                                    color = HunterColors.MutedSlate,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "₹%.2f".format(liveTotalCost),
                                    color = HunterColors.InstrumentAmber,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (isFirstSetup) "MILEAGE MODE" else "EST. MILEAGE",
                                    color = HunterColors.MutedSlate,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = when {
                                        isFirstSetup -> "Baseline (No km/L)"
                                        livePreviewMileage != null -> "%.1f km/L".format(livePreviewMileage)
                                        else -> "-- km/L"
                                    },
                                    color = when {
                                        isFirstSetup -> HunterColors.OneUiBlue
                                        livePreviewMileage != null && summary.averageKmPerLiter != null ->
                                            if (livePreviewMileage >= summary.averageKmPerLiter) {
                                                HunterColors.OneUiGreen
                                            } else {
                                                HunterColors.RebelRed
                                            }
                                        livePreviewMileage != null -> HunterColors.OneUiGreen
                                        else -> HunterColors.MutedSlate
                                    },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1
                                )
                            }
                        }

                        if (validationError != null) {
                            Text(
                                text = validationError!!,
                                color = HunterColors.RebelRed,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            onClick = {
                                val odo = odoInput.toDoubleOrNull()
                                val fuel = fuelInput.toDoubleOrNull()
                                val price = priceInput.toDoubleOrNull()
                                val minOdo = summary.latestOdometerKm
                                when {
                                    odo == null || odo < 0.0 ->
                                        validationError = "Please enter a valid odometer reading in km."
                                    minOdo != null && odo <= minOdo ->
                                        validationError = "Odometer must be greater than your last reading (${"%.1f".format(minOdo)} km)."
                                    fuel == null || fuel <= 0.0 ->
                                        validationError = "Please enter a fuel quantity greater than 0 L."
                                    price == null || price <= 0.0 ->
                                        validationError = "Please enter the fuel price per litre."
                                    else -> {
                                        onAddFuelLog(odo, fuel, price)
                                        odoInput = ""
                                        fuelInput = ""
                                        validationError = null
                                        showForm = false
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp),
                            shape = OneUiShapes.PillShape,
                            colors = ButtonDefaults.buttonColors(containerColor = HunterColors.OneUiBlue, contentColor = HunterColors.OnPrimaryAccent)
                        ) {
                            Text(
                                text = if (isFirstSetup) {
                                    "Save Initial Odometer & Refuel"
                                } else {
                                    "Save Refuel & Calculate Mileage"
                                },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Refuel History List
        if (summary.entriesNewestFirst.isNotEmpty()) {
            item {
                Text(
                    text = "Refuel History (${summary.entriesNewestFirst.size})",
                    color = HunterColors.CrispWhite,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            items(summary.entriesNewestFirst, key = { it.entity.id }) { entry ->
                FuelEntryCard(
                    entry = entry,
                    averageKmPerLiter = summary.averageKmPerLiter,
                    onDelete = { onDeleteFuelLog(entry.entity.id) }
                )
            }
        }
    }
}

@Composable
private fun FuelEntryCard(
    entry: ComputedFuelEntry,
    averageKmPerLiter: Double?,
    onDelete: () -> Unit
) {
    val zone = remember(entry.entity.timeZoneId) {
        runCatching { ZoneId.of(entry.entity.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
    }
    val formatter = remember {
        DateTimeFormatter.ofPattern("dd MMM yyyy • hh:mm a", Locale.getDefault())
    }
    val formattedDate = remember(entry.entity.timestampEpochMs, zone) {
        val zdt = Instant.ofEpochMilli(entry.entity.timestampEpochMs).atZone(zone)
        "${formatter.format(zdt)} (${zone.id})"
    }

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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (entry.isBaseline) {
                            "Refuel #1 • Initial Setup"
                        } else {
                            "Refuel #${entry.chronologicalIndex + 1}"
                        },
                        color = HunterColors.CrispWhite,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedDate,
                        color = HunterColors.MutedSlate,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Mileage Badge: Baseline (no km/L) vs Over Avg (Green) vs Under Avg (Red)
                if (entry.isBaseline || entry.mileageKmPerLiter == null) {
                    Box(
                        modifier = Modifier
                            .clip(OneUiShapes.PillShape)
                            .background(HunterColors.OneUiElevated)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Baseline Setup",
                            color = HunterColors.OneUiBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                } else {
                    val isGreen = entry.isAboveOrEqualAverage != false
                    val badgeColor = if (isGreen) HunterColors.OneUiGreen else HunterColors.RebelRed
                    val vsLabel = if (isGreen) "▲ Over Avg" else "▼ Under Avg"
                    Column(horizontalAlignment = Alignment.End) {
                        Box(
                            modifier = Modifier
                                .clip(OneUiShapes.PillShape)
                                .background(badgeColor.copy(alpha = 0.16f))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "%.1f km/L".format(entry.mileageKmPerLiter),
                                color = badgeColor,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1
                            )
                        }
                        if (averageKmPerLiter != null) {
                            Text(
                                text = vsLabel,
                                color = badgeColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = HunterColors.OneUiDivider)

            // 2x2 Detail Chips inside the entry card
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val odoText = if (entry.distanceDeltaKm != null && entry.distanceDeltaKm > 0.0) {
                    "%.1f km (+%.1f)".format(entry.entity.odometerKm, entry.distanceDeltaKm)
                } else {
                    "%.1f km".format(entry.entity.odometerKm)
                }
                EntryDetailChip(
                    modifier = Modifier.weight(1f),
                    label = "ODOMETER",
                    value = odoText
                )
                EntryDetailChip(
                    modifier = Modifier.weight(1f),
                    label = "FUEL QUANTITY",
                    value = "%.2f L".format(entry.entity.fuelLiters)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EntryDetailChip(
                    modifier = Modifier.weight(1f),
                    label = "PRICE / LITRE",
                    value = "₹%.2f / L".format(entry.entity.pricePerLiter)
                )
                EntryDetailChip(
                    modifier = Modifier.weight(1f),
                    label = "TOTAL COST",
                    value = "₹%.2f".format(entry.entity.totalCost)
                )
                OutlinedButton(
                    onClick = onDelete,
                    shape = OneUiShapes.PillShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Delete",
                        color = HunterColors.RebelRed,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun MileageStatTile(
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
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EntryDetailChip(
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
            fontSize = 9.sp,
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
