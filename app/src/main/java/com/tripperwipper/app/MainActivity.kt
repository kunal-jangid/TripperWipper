package com.tripperwipper.app

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanFilter
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tripperwipper.app.data.RideWithPoints
import com.tripperwipper.app.protocol.TripperProtocolConstants
import com.tripperwipper.app.telemetry.FuelMileageCalculator
import com.tripperwipper.app.telemetry.FuelTrackerSummary
import com.tripperwipper.app.telemetry.GpxExporter
import com.tripperwipper.app.ui.MainViewModel
import com.tripperwipper.app.ui.screens.CockpitScreen
import com.tripperwipper.app.ui.screens.MileageScreen
import com.tripperwipper.app.ui.screens.RidesScreen
import com.tripperwipper.app.ble.BikeProfile
import com.tripperwipper.app.data.UserPreferencesRepository
import com.tripperwipper.app.logging.DiagnosticLogger
import com.tripperwipper.app.ui.screens.SettingsScreen
import com.tripperwipper.app.ui.theme.DesignSystemPreset
import com.tripperwipper.app.ui.theme.HunterColors
import com.tripperwipper.app.ui.theme.HunterTheme
import java.util.concurrent.Executor
import java.util.regex.Pattern

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val prefsRepo = remember { UserPreferencesRepository(applicationContext) }
            val bikeProfile by prefsRepo.bikeProfileFlow.collectAsState(initial = BikeProfile.ROYAL_ENFIELD_HUNTER_350)
            val diagnosticLoggingEnabled by prefsRepo.diagnosticLoggingEnabledFlow.collectAsState(initial = false)
            val designPreset by prefsRepo.designPresetFlow.collectAsState(initial = DesignSystemPreset.NORDIC_PRECISION)

            HunterTheme(
                designPreset = designPreset,
                bikeProfile = bikeProfile
            ) {
                var selectedTab by remember { mutableIntStateOf(0) }
                val blePhase by viewModel.blePhase.collectAsState()
                val podState by viewModel.virtualPodState.collectAsState()
                val telemetry by viewModel.liveTelemetry.collectAsState()
                val deskSimEnabled by viewModel.deskSimulatorEnabled.collectAsState()
                val packetRate by viewModel.packetRate.collectAsState()
                val unmatchedLog by viewModel.unmatchedLog.collectAsState()
                val displayPrefs by viewModel.displayPrefs.collectAsState()
                val pairingPrefs by viewModel.pairingPrefs.collectAsState()
                val minRideDistanceMeters by viewModel.minRideDistanceMeters.collectAsState()
                val completedRides by viewModel.completedRides.collectAsState()
                val selectedRide by viewModel.selectedRideWithPoints.collectAsState()
                val fuelSummary by viewModel.fuelSummary.collectAsState()

                var arePermissionsGranted by remember { mutableStateOf(areRuntimePermissionsGranted()) }
                var isNotificationListenerEnabled by remember { mutableStateOf(isNotificationServiceEnabled()) }
                var isBatteryUnrestricted by remember { mutableStateOf(isIgnoringBatteryOptimizations()) }
                var pendingConnectAfterPermissions by remember { mutableStateOf(false) }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            arePermissionsGranted = areRuntimePermissionsGranted()
                            isNotificationListenerEnabled = isNotificationServiceEnabled()
                            isBatteryUnrestricted = isIgnoringBatteryOptimizations()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    arePermissionsGranted = areRuntimePermissionsGranted()
                    if (arePermissionsGranted && pendingConnectAfterPermissions) {
                        pendingConnectAfterPermissions = false
                        viewModel.startScanAndConnect()
                    }
                }

                LaunchedEffect(Unit) {
                    if (!arePermissionsGranted) {
                        permissionLauncher.launch(requiredRuntimePermissions())
                    }
                }

                val cdmLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartIntentSenderForResult()
                ) {
                    if (arePermissionsGranted) {
                        viewModel.startScanAndConnect()
                    } else {
                        pendingConnectAfterPermissions = true
                        permissionLauncher.launch(requiredRuntimePermissions())
                    }
                }

                val exportLogLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("text/plain")
                ) { uri ->
                    if (uri != null) {
                        val file = DiagnosticLogger.getLogFile()
                        if (file != null && file.exists()) {
                            runCatching {
                                contentResolver.openOutputStream(uri)?.use { out ->
                                    file.inputStream().use { it.copyTo(out) }
                                }
                                Toast.makeText(this@MainActivity, "Diagnostic log exported", Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(this@MainActivity, "Failed to export log", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(this@MainActivity, "No diagnostic log recorded yet", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                val coroutineScope = rememberCoroutineScope()
                val prefsRepo = remember { UserPreferencesRepository(applicationContext) }
                val bikeProfile by prefsRepo.bikeProfileFlow.collectAsState(initial = BikeProfile.ROYAL_ENFIELD_HUNTER_350)
                val diagnosticLoggingEnabled by prefsRepo.diagnosticLoggingEnabledFlow.collectAsState(initial = false)
                val designPreset by prefsRepo.designPresetFlow.collectAsState(initial = DesignSystemPreset.NORDIC_PRECISION)

                val exportBackupLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("application/zip")
                ) { uri ->
                    if (uri != null) {
                        viewModel.exportBackup(uri) { result ->
                            val msg = result.fold(
                                onSuccess = { "Backed up ${it.ridesCount} rides & ${it.fuelLogsCount} fuel logs" },
                                onFailure = { "Backup failed: ${it.message}" }
                            )
                            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                }

                val restoreBackupLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        viewModel.restoreBackup(uri) { result ->
                            val msg = result.fold(
                                onSuccess = { "Restored ${it.ridesCount} rides & ${it.fuelLogsCount} fuel logs" },
                                onFailure = { "Restore failed: ${it.message}" }
                            )
                            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                }

                val importCsvLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        viewModel.importFuelCsv(uri) { result ->
                            val msg = result.fold(
                                onSuccess = { "Imported $it fuel log(s)" },
                                onFailure = { "CSV import failed: ${it.message}" }
                            )
                            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                }

                Scaffold(
                    containerColor = HunterColors.AmoledBlack,
                    bottomBar = {
                        NavigationBar(containerColor = HunterColors.OneUiSurface) {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.AutoMirrored.Filled.DirectionsBike, contentDescription = "Cockpit") },
                                label = { Text("Cockpit", maxLines = 1) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Default.Map, contentDescription = "Rides") },
                                label = { Text("Rides", maxLines = 1) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                icon = { Icon(Icons.Default.LocalGasStation, contentDescription = "Mileage") },
                                label = { Text("Mileage", maxLines = 1) }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 3,
                                onClick = { selectedTab = 3 },
                                icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                                label = { Text("Settings", maxLines = 1) }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (selectedTab) {
                            0 -> CockpitScreen(
                                bikeProfile = bikeProfile,
                                blePhase = blePhase,
                                podState = podState,
                                telemetry = telemetry,
                                deskSimEnabled = deskSimEnabled,
                                packetRate = packetRate,
                                unmatchedLog = unmatchedLog,
                                handedness = displayPrefs.trafficHandedness,
                                onScanAndConnectClick = {
                                    if (!arePermissionsGranted) {
                                        pendingConnectAfterPermissions = true
                                        permissionLauncher.launch(requiredRuntimePermissions())
                                    } else {
                                        val btManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                                        val isBtOn = btManager?.adapter?.isEnabled == true
                                        if (!isBtOn) {
                                            Toast.makeText(
                                                this@MainActivity,
                                                "Please enable Bluetooth to connect to Tripper Pod",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            runCatching {
                                                startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                            }
                                        } else {
                                            viewModel.startScanAndConnect()
                                        }
                                    }
                                },
                                onSubmitPin = { viewModel.submitPin(it) },
                                onToggleDeskSim = { viewModel.setDeskSimulatorEnabled(it) },
                                onInjectNavState = { viewModel.injectMockNavState(it) },
                                onStartManualRide = { viewModel.startManualRide() },
                                onEndRideNow = { viewModel.endRideNow() },
                                onToggleSimulatedRide = { viewModel.setSimulatedRideRecording(it) }
                            )
                            1 -> RidesScreen(
                                bikeProfile = bikeProfile,
                                rides = completedRides,
                                selectedRide = selectedRide,
                                onSelectRide = { viewModel.selectRide(it) },
                                onDeleteRide = { viewModel.deleteRide(it) },
                                onGroupRides = { ids, name -> viewModel.groupRides(ids, name) },
                                onExportGpx = { shareRideGpx(it) }
                            )
                            2 -> MileageScreen(
                                bikeProfile = bikeProfile,
                                summary = fuelSummary,
                                onAddFuelLog = { odo, fuel, price ->
                                    viewModel.addFuelLog(odo, fuel, price)
                                },
                                onDeleteFuelLog = { viewModel.deleteFuelLog(it) },
                                onExportCsv = { shareFuelCsv(it) },
                                onImportCsv = {
                                    importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                                }
                            )
                            3 -> SettingsScreen(
                                displayPrefs = displayPrefs,
                                pairingPrefs = pairingPrefs,
                                minRideDistanceMeters = minRideDistanceMeters,
                                arePermissionsGranted = arePermissionsGranted,
                                isNotificationListenerEnabled = isNotificationListenerEnabled,
                                isBatteryUnrestricted = isBatteryUnrestricted,
                                onAssociateCompanionDevice = {
                                    associateCompanionDevice { intentSender ->
                                        cdmLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                                    }
                                },
                                onOpenNotificationListenerSettings = {
                                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                },
                                onRequestPermissions = {
                                    permissionLauncher.launch(requiredRuntimePermissions())
                                },
                                onRequestBatteryUnrestricted = {
                                    requestIgnoreBatteryOptimizations()
                                },
                                onUpdateDisplayPrefs = { viewModel.updateDisplayPrefs(it) },
                                onResetPairing = { viewModel.resetPairing() },
                                onUpdateMinRideDistance = { viewModel.setMinRideDistanceMeters(it) },
                                bikeProfile = bikeProfile,
                                diagnosticLoggingEnabled = diagnosticLoggingEnabled,
                                onUpdateBikeProfile = { profile ->
                                    coroutineScope.launch { prefsRepo.setBikeProfile(profile) }
                                },
                                onToggleDiagnosticLogging = { enabled ->
                                    coroutineScope.launch { prefsRepo.setDiagnosticLoggingEnabled(enabled) }
                                },
                                onExportDiagnosticLogs = {
                                    exportLogLauncher.launch("tripper_ble_log.txt")
                                },
                                onClearDiagnosticLogs = {
                                    DiagnosticLogger.clear()
                                    Toast.makeText(this@MainActivity, "Diagnostic log cleared", Toast.LENGTH_SHORT).show()
                                },
                                designPreset = designPreset,
                                onUpdateDesignPreset = { preset ->
                                    coroutineScope.launch { prefsRepo.setDesignPreset(preset) }
                                },
                                onExportBackup = {
                                    exportBackupLauncher.launch("TripperWipper-Backup.zip")
                                },
                                onRestoreBackup = {
                                    restoreBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun requiredRuntimePermissions(): Array<String> {
        val perms = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return perms.toTypedArray()
    }

    private fun areRuntimePermissionsGranted(): Boolean =
        requiredRuntimePermissions().all { perm ->
            ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
        }

    private fun isNotificationServiceEnabled(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

    private fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun requestIgnoreBatteryOptimizations() {
        val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
        }
        runCatching { startActivity(detailsIntent) }
    }

    private fun associateCompanionDevice(onIntentSender: (IntentSender) -> Unit) {
        val cdm = getSystemService(Context.COMPANION_DEVICE_SERVICE) as? CompanionDeviceManager ?: return
        val deviceFilter = BluetoothLeDeviceFilter.Builder()
            .setNamePattern(Pattern.compile(TripperProtocolConstants.DEVICE_NAME))
            .setScanFilter(ScanFilter.Builder().setDeviceName(TripperProtocolConstants.DEVICE_NAME).build())
            .build()
        val request = AssociationRequest.Builder()
            .addDeviceFilter(deviceFilter)
            .setSingleDevice(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            cdm.associate(
                request,
                Executor { it.run() },
                object : CompanionDeviceManager.Callback() {
                    override fun onAssociationPending(intentSender: IntentSender) {
                        onIntentSender(intentSender)
                    }
                    override fun onAssociationCreated(associationInfo: AssociationInfo) {
                        associationInfo.deviceMacAddress?.toString()?.let { mac ->
                            cdm.startObservingDevicePresence(mac)
                        }
                    }
                    override fun onFailure(error: CharSequence?) {}
                }
            )
        } else {
            @Suppress("DEPRECATION")
            cdm.associate(
                request,
                object : CompanionDeviceManager.Callback() {
                    @Deprecated("Deprecated in Java")
                    override fun onDeviceFound(chooserLauncher: IntentSender) {
                        onIntentSender(chooserLauncher)
                    }
                    override fun onFailure(error: CharSequence?) {}
                },
                null
            )
        }
    }

    private fun shareRideGpx(rideWithPoints: RideWithPoints) {
        val gpxText = GpxExporter.toGpxXml(rideWithPoints)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/gpx+xml"
            putExtra(Intent.EXTRA_SUBJECT, "Hunter 350 Ride #${rideWithPoints.ride.id}.gpx")
            putExtra(Intent.EXTRA_TEXT, gpxText)
        }
        startActivity(Intent.createChooser(sendIntent, "Export Ride GPX"))
    }

    private fun shareFuelCsv(summary: FuelTrackerSummary) {
        val csvText = FuelMileageCalculator.toCsv(summary)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, "hunter350_fuel_mileage.csv")
            putExtra(Intent.EXTRA_TEXT, csvText)
        }
        startActivity(Intent.createChooser(sendIntent, "Export Fuel & Mileage CSV"))
    }
}
