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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import com.tripperwipper.app.BuildConfig
import com.tripperwipper.app.protocol.NavState
import com.tripperwipper.app.protocol.TrafficHandedness
import com.tripperwipper.app.protocol.TripperIcon
import com.tripperwipper.app.protocol.VirtualPodState
import com.tripperwipper.app.routing.FreeRoutingEngine
import com.tripperwipper.app.routing.GeocodedPlace
import com.tripperwipper.app.routing.InAppNavigationManager
import com.tripperwipper.app.routing.NavigationRoute
import com.tripperwipper.app.routing.RoutePoint
import com.tripperwipper.app.scraper.UnmatchedManeuverEntry
import com.tripperwipper.app.service.BleConnectionPhase
import com.tripperwipper.app.service.LiveTelemetryState
import com.tripperwipper.app.ui.components.LiveNavigationMapView
import com.tripperwipper.app.ui.components.VirtualTripperPodCanvas
import com.tripperwipper.app.ui.theme.HunterColors
import com.tripperwipper.app.ui.theme.OneUiShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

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
    onToggleSimulatedRide: (Boolean) -> Unit
) {
    val isStandalone = BuildConfig.IS_STANDALONE
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    val navManager = remember { InAppNavigationManager(scope) }
    var isRoutingLoading by remember { mutableStateOf(false) }
    var routingStatusText by remember { mutableStateOf<String?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<GeocodedPlace>>(emptyList()) }
    val isNavigating by navManager.isNavigating.collectAsState()
    val activeDestination by navManager.activeDestinationName.collectAsState()
    val activeRoute by navManager.activeRoute.collectAsState()

    var showMapWhenIdle by remember { mutableStateOf(false) }
    var userLocation by remember { mutableStateOf<RoutePoint?>(null) }

    LaunchedEffect(Unit) {
        userLocation = FreeRoutingEngine.getCurrentLocation(context)
    }

    // Auto-polling search suggestions after 2 seconds of no character change
    LaunchedEffect(searchQuery) {
        val query = searchQuery.trim()
        if (query.length < 2) {
            searchResults = emptyList()
            return@LaunchedEffect
        }
        // Debounce: wait 2000ms after user stops typing
        delay(2000L)
        isSearching = true
        routingStatusText = "Finding options near you for \"$query\"..."
        val result = FreeRoutingEngine.searchPlaces(
            query = query,
            context = context,
            userLat = userLocation?.lat,
            userLng = userLocation?.lng
        )
        isSearching = false
        result.onSuccess { places ->
            searchResults = places
            if (places.isNotEmpty()) {
                routingStatusText = "Found ${places.size} options. Tap one to navigate:"
            } else {
                routingStatusText = "No places found for \"$query\"."
            }
        }.onFailure { err ->
            routingStatusText = "Search failed: ${err.message}"
        }
    }

    val onNavigateToPlace: (GeocodedPlace) -> Unit = { place ->
        keyboardController?.hide()
        scope.launch {
            isRoutingLoading = true
            routingStatusText = "Acquiring current GPS location..."
            val currentLoc = FreeRoutingEngine.getCurrentLocation(context)
            userLocation = currentLoc
            val startLat = currentLoc?.lat ?: 12.9716
            val startLng = currentLoc?.lng ?: 77.5946
            val locSource = if (currentLoc != null) "Current GPS position" else "Default city location"

            routingStatusText = "Calculating route from $locSource to ${place.shortName}..."
            val result = FreeRoutingEngine.calculateRoute(
                startLat = startLat,
                startLng = startLng,
                destLat = place.lat,
                destLng = place.lng
            )
            isRoutingLoading = false
            result.onSuccess { route ->
                val distKm = String.format(Locale.US, "%.1f", route.totalDistanceMeters / 1000.0)
                val durMins = (route.totalDurationSeconds / 60).coerceAtLeast(1)
                routingStatusText = "Navigating to ${place.shortName} • $distKm km (~$durMins mins)"
                searchResults = emptyList()
                navManager.startRoute(place.shortName, route)
            }.onFailure { err ->
                routingStatusText = "Route calculation failed: ${err.message}"
            }
        }
    }

    val onPerformSearch: () -> Unit = {
        keyboardController?.hide()
        val query = searchQuery.trim()
        if (query.isNotEmpty()) {
            scope.launch {
                isSearching = true
                routingStatusText = "Searching near your location for \"$query\"..."
                val result = FreeRoutingEngine.searchPlaces(
                    query = query,
                    context = context,
                    userLat = userLocation?.lat,
                    userLng = userLocation?.lng
                )
                isSearching = false
                result.onSuccess { places ->
                    searchResults = places
                    if (places.isEmpty()) {
                        routingStatusText = "No places found for \"$query\"."
                    } else if (places.size == 1) {
                        onNavigateToPlace(places.first())
                    } else {
                        routingStatusText = "Found ${places.size} locations. Tap one to navigate:"
                    }
                }.onFailure { err ->
                    routingStatusText = "Search failed: ${err.message}"
                }
            }
        }
    }

    if (!isStandalone && (showPinDialog || blePhase == BleConnectionPhase.PIN_REQUIRED)) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = HunterColors.OneUiSurface,
            shape = OneUiShapes.CardShape,
            title = {
                Text(
                    text = "Enter Tripper Pod PIN",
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
                    colors = ButtonDefaults.buttonColors(containerColor = HunterColors.OneUiBlue),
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HunterColors.AmoledBlack)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // One UI 9 Viewing Header
        Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
            Text(
                text = "TripperWipper",
                color = HunterColors.CrispWhite,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = if (isStandalone) "Motorcycle Cockpit & Navigation (Standalone)" else "Royal Enfield Tripper Pod Companion",
                color = HunterColors.MutedSlate,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // 1. Tripper Pod Display Section (Top)
        val isStandby = blePhase == BleConnectionPhase.DISCONNECTED
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(OneUiShapes.CardShape)
                .then(
                    if (isStandby && !isStandalone) {
                        Modifier.clickable(onClick = onScanAndConnectClick)
                    } else Modifier
                ),
            colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiSurface),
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
                        text = if (isStandalone) "Motorcycle Gauge Mirror" else "Live Tripper Pod Mirror",
                        color = HunterColors.MutedSlate,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isStandby && !isStandalone) {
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
                VirtualTripperPodCanvas(
                    podState = podState,
                    modifier = if (isStandby && !isStandalone) {
                        Modifier.clickable(onClick = onScanAndConnectClick)
                    } else Modifier
                )
                if (isStandby && !isStandalone) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Standby • Tap to scan & connect RE_DISP",
                        color = HunterColors.MutedSlate,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // 2. Map (Visible if navigation is live or toggled on)
        if (isNavigating || showMapWhenIdle) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiSurface),
                shape = OneUiShapes.CardShape
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Map,
                                contentDescription = null,
                                tint = HunterColors.OneUiBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isNavigating) "Live Route Navigation Map" else "Live Navigation Map",
                                color = HunterColors.CrispWhite,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (isNavigating) {
                            Box(
                                modifier = Modifier
                                    .clip(OneUiShapes.PillShape)
                                    .background(HunterColors.OneUiGreen.copy(alpha = 0.2f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "LIVE",
                                    color = HunterColors.OneUiGreen,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Text(
                                text = "OpenFreeMap",
                                color = HunterColors.MutedSlate,
                                fontSize = 11.sp
                            )
                        }
                    }

                    LiveNavigationMapView(
                        currentLat = userLocation?.lat ?: activeRoute?.polyline?.firstOrNull()?.lat,
                        currentLng = userLocation?.lng ?: activeRoute?.polyline?.firstOrNull()?.lng,
                        route = activeRoute,
                        destinationName = activeDestination,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                    )
                }
            }
        }

        // 3. Navigation Bar / Destination Search Section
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
                            text = "Turn-by-Turn GPS Navigation",
                            color = HunterColors.CrispWhite,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Search destination • Routes from your current GPS location",
                            color = HunterColors.MutedSlate,
                            fontSize = 12.sp
                        )
                    }

                    if (!isNavigating) {
                        OutlinedButton(
                            onClick = { showMapWhenIdle = !showMapWhenIdle },
                            shape = OneUiShapes.PillShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Default.Map,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (showMapWhenIdle) "Hide Map" else "Show Map", fontSize = 12.sp)
                        }
                    }
                }

                // Active Navigation Banner (if currently navigating)
                if (isNavigating && activeDestination != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiElevated),
                        shape = OneUiShapes.CardShape
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Navigation,
                                    contentDescription = null,
                                    tint = HunterColors.OneUiGreen,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = activeDestination!!,
                                        color = HunterColors.CrispWhite,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    activeRoute?.let { route ->
                                        val km = String.format(Locale.US, "%.1f km", route.totalDistanceMeters / 1000.0)
                                        val min = "${(route.totalDurationSeconds / 60).coerceAtLeast(1)} min"
                                        Text(
                                            text = "$km remaining • $min",
                                            color = HunterColors.OneUiGreen,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    navManager.stopRoute()
                                    routingStatusText = "Navigation stopped."
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = HunterColors.RebelRed),
                                shape = OneUiShapes.PillShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Stop", fontSize = 13.sp)
                            }
                        }
                    }
                }

                // Destination Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        if (it.isBlank()) searchResults = emptyList()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text("Search location, address, or landmark...", color = HunterColors.MutedSlate, fontSize = 14.sp)
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = "Search", tint = HunterColors.OneUiBlue)
                    },
                    trailingIcon = {
                        if (isSearching || isRoutingLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = HunterColors.OneUiBlue
                            )
                        } else if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                searchQuery = ""
                                searchResults = emptyList()
                            }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = HunterColors.MutedSlate)
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = { onPerformSearch() }
                    ),
                    singleLine = true,
                    shape = OneUiShapes.PillShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HunterColors.OneUiBlue,
                        unfocusedBorderColor = HunterColors.OneUiDivider,
                        focusedTextColor = HunterColors.CrispWhite,
                        unfocusedTextColor = HunterColors.CrispWhite,
                        cursorColor = HunterColors.OneUiBlue
                    )
                )

                // Action buttons: Search & Stop
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPerformSearch,
                        enabled = searchQuery.isNotBlank() && !isSearching && !isRoutingLoading,
                        shape = OneUiShapes.PillShape,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = HunterColors.OneUiBlue)
                    ) {
                        Icon(Icons.Default.NearMe, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isSearching) "Searching..." else "Search & Route")
                    }

                    if (isNavigating) {
                        OutlinedButton(
                            onClick = {
                                navManager.stopRoute()
                                routingStatusText = "Navigation stopped."
                            },
                            shape = OneUiShapes.PillShape
                        ) {
                            Text("Stop")
                        }
                    }
                }

                // Quick Suggested Destination Chips
                val quickDestinations = listOf(
                    "✈️ Airport" to "Kempegowda International Airport",
                    "🏙️ City Center" to "MG Road, Bengaluru",
                    "⛽ Petrol Pump" to "Indian Oil Petrol Pump",
                    "☕ Cafe" to "Third Wave Coffee"
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickDestinations.forEach { (label, dest) ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                searchQuery = dest
                                onPerformSearch()
                            },
                            label = { Text(label, fontSize = 12.sp) },
                            shape = OneUiShapes.PillShape
                        )
                    }
                }

                // Search Results List (if multiple found)
                if (searchResults.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiElevated),
                        shape = OneUiShapes.CardShape
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = "Select Destination:",
                                color = HunterColors.MutedSlate,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            searchResults.forEachIndexed { index, place ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        color = HunterColors.OneUiDivider
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(OneUiShapes.PillShape)
                                        .clickable { onNavigateToPlace(place) }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Place,
                                        contentDescription = null,
                                        tint = HunterColors.OneUiBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = place.shortName,
                                                color = HunterColors.CrispWhite,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            place.formattedDistance()?.let { distStr ->
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .clip(OneUiShapes.PillShape)
                                                        .background(HunterColors.OneUiBlue.copy(alpha = 0.15f))
                                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = distStr,
                                                        color = HunterColors.OneUiBlue,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = place.displayName,
                                            color = HunterColors.MutedSlate,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = { onNavigateToPlace(place) },
                                        colors = ButtonDefaults.buttonColors(containerColor = HunterColors.OneUiBlue),
                                        shape = OneUiShapes.PillShape,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text("Go", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                if (routingStatusText != null) {
                    Text(
                        text = routingStatusText!!,
                        color = HunterColors.InstrumentAmber,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // 4. Bluetooth Companion Card (Full flavor only)
        if (!isStandalone) {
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
                                text = "Tripper Pod (RE_DISP)",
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
                        colors = ButtonDefaults.buttonColors(containerColor = HunterColors.OneUiBlue)
                    ) {
                        Text(
                            text = if (isConnected) "Reconnect RE_DISP" else "Scan & Connect RE_DISP",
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

        // One UI 9 Ride Telemetry & Start/End Ride Controls Card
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
                            colors = ButtonDefaults.buttonColors(containerColor = HunterColors.OneUiBlue),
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

        // Desk Debug Simulator Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = HunterColors.OneUiSurface),
            shape = OneUiShapes.CardShape
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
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
                            text = "Desk Debug Simulator",
                            style = MaterialTheme.typography.titleMedium,
                            color = HunterColors.CrispWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isStandalone) "Test maneuvers & 20-byte packets locally" else "Test Google Maps scraping & 20-byte packets without the bike",
                            color = HunterColors.MutedSlate,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = deskSimEnabled,
                        onCheckedChange = onToggleDeskSim
                    )
                }

                AnimatedVisibility(visible = deskSimEnabled) {
                    Column(modifier = Modifier.padding(top = 14.dp)) {
                        Text(
                            text = "OUTGOING 20-BYTE FRAME (${"%.1f".format(packetRate)} pkt/s • CRC ${if (podState.crcValid) "OK" else "ERR"})",
                            color = HunterColors.InstrumentAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = podState.rawPacketHex.ifBlank { "No packet sent yet" },
                            color = HunterColors.CrispWhite,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(HunterColors.OneUiElevated, OneUiShapes.InnerTileShape)
                                .padding(12.dp)
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "INJECT MOCK NAVIGATION MANEUVER",
                            color = HunterColors.MutedSlate,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = false,
                                shape = OneUiShapes.PillShape,
                                onClick = {
                                    onInjectNavState(
                                        NavState.Active(
                                            primaryIcon = TripperIcon.TURN_LEFT,
                                            distanceMeters = 250,
                                            etaHour24 = 10,
                                            etaMinute = 45,
                                            remainingMinutes = 16,
                                            totalDistanceMeters = 4800,
                                            rawInstruction = "Turn left onto 100 Feet Rd"
                                        )
                                    )
                                },
                                label = { Text("Turn Left 250m", maxLines = 1) }
                            )
                            FilterChip(
                                selected = false,
                                shape = OneUiShapes.PillShape,
                                onClick = {
                                    val code = TripperIcon.roundaboutExitCode(2, handedness)
                                    onInjectNavState(
                                        NavState.Active(
                                            primaryIcon = TripperIcon.ROUNDABOUT_CW_BASE,
                                            customPrimaryIconByte = code,
                                            distanceMeters = 1200,
                                            etaHour24 = 11,
                                            etaMinute = 10,
                                            remainingMinutes = 35,
                                            totalDistanceMeters = 18_400,
                                            rawInstruction = "Roundabout 2nd exit"
                                        )
                                    )
                                },
                                label = { Text("Roundabout Exit 2", maxLines = 1) }
                            )
                            FilterChip(
                                selected = false,
                                shape = OneUiShapes.PillShape,
                                onClick = {
                                    onInjectNavState(
                                        NavState.Active(
                                            primaryIcon = TripperIcon.SHARP_RIGHT,
                                            nextIcon = TripperIcon.KEEP_LANE_RIGHT,
                                            distanceMeters = 15,
                                            etaHour24 = 10,
                                            etaMinute = 32,
                                            remainingMinutes = 4,
                                            totalDistanceMeters = 900,
                                            rawInstruction = "Sharp right"
                                        )
                                    )
                                },
                                label = { Text("Sharp Right 15m", maxLines = 1) }
                            )
                            FilterChip(
                                selected = false,
                                shape = OneUiShapes.PillShape,
                                onClick = {
                                    onInjectNavState(
                                        NavState.Active(
                                            primaryIcon = TripperIcon.REROUTING,
                                            distanceMeters = 0,
                                            isRerouting = true,
                                            rawInstruction = "Rerouting..."
                                        )
                                    )
                                },
                                label = { Text("Rerouting", maxLines = 1) }
                            )
                            FilterChip(
                                selected = false,
                                shape = OneUiShapes.PillShape,
                                onClick = { onInjectNavState(NavState.Inactive) },
                                label = { Text("End Route (Idle)", maxLines = 1) }
                            )
                        }

                        if (!isStandalone && unmatchedLog.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "UNMATCHED NOTIFICATION LOG (${unmatchedLog.size})",
                                color = HunterColors.InstrumentAmber,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            unmatchedLog.take(3).forEach { entry ->
                                Text(
                                    text = "• \"${entry.rawTitle} | ${entry.rawText}\" [dHash=${entry.dHashHex}]",
                                    color = HunterColors.MutedSlate,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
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
