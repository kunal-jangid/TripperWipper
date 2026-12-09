package com.tripperwipper.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tripperwipper.app.data.BackupManager
import com.tripperwipper.app.data.BackupSummary
import com.tripperwipper.app.data.FuelLogEntity
import com.tripperwipper.app.data.PairingPrefs
import com.tripperwipper.app.data.RideDatabase
import com.tripperwipper.app.data.RideEntity
import com.tripperwipper.app.data.RideWithPoints
import com.tripperwipper.app.data.UserPreferencesRepository
import com.tripperwipper.app.protocol.NavState
import com.tripperwipper.app.protocol.TripperDisplayPrefs
import com.tripperwipper.app.service.SessionStateBus
import com.tripperwipper.app.service.TripperCompanionService
import com.tripperwipper.app.telemetry.FuelMileageCalculator
import com.tripperwipper.app.telemetry.FuelTrackerSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = RideDatabase.getInstance(application)
    private val rideDao = db.rideDao()
    private val prefsRepo = UserPreferencesRepository(application)

    val blePhase = SessionStateBus.blePhase
    val virtualPodState = SessionStateBus.virtualPodState
    val liveTelemetry = SessionStateBus.liveTelemetry
    val deskSimulatorEnabled = SessionStateBus.deskSimulatorEnabled
    val packetRate = SessionStateBus.packetRatePerSec
    val unmatchedLog = SessionStateBus.unmatchedLog

    val displayPrefs: StateFlow<TripperDisplayPrefs> = prefsRepo.displayPrefsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TripperDisplayPrefs())

    val pairingPrefs: StateFlow<PairingPrefs> = prefsRepo.pairingPrefsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PairingPrefs())

    val minRideDistanceMeters: StateFlow<Int> = prefsRepo.minRideDistanceMetersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1000)

    val completedRides: StateFlow<List<RideEntity>> = rideDao.observeCompletedRides()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fuelSummary: StateFlow<FuelTrackerSummary> = rideDao.observeFuelLogsChronological()
        .map { logs -> FuelMileageCalculator.compute(logs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FuelTrackerSummary())

    private val selectedRideId = MutableStateFlow<Long?>(null)
    val selectedRideWithPoints: StateFlow<RideWithPoints?> = selectedRideId
        .flatMapLatest { id ->
            if (id == null) flowOf(null) else rideDao.observeRideWithPoints(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun startScanAndConnect() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, TripperCompanionService::class.java).apply {
            action = TripperCompanionService.ACTION_START_SCAN_OR_CONNECT
            putExtra(TripperCompanionService.EXTRA_TARGET_MAC, pairingPrefs.value.pairedMacAddress)
        }
        ContextCompat.startForegroundService(ctx, intent)
    }

    fun submitPin(pinDigits: String) {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, TripperCompanionService::class.java).apply {
            action = TripperCompanionService.ACTION_SUBMIT_PIN
            putExtra(TripperCompanionService.EXTRA_PIN_DIGITS, pinDigits)
        }
        ContextCompat.startForegroundService(ctx, intent)
    }

    fun setDeskSimulatorEnabled(enabled: Boolean) {
        SessionStateBus.setDeskSimulatorEnabled(enabled)
        if (enabled) {
            val ctx = getApplication<Application>()
            val intent = Intent(ctx, TripperCompanionService::class.java)
            ContextCompat.startForegroundService(ctx, intent)
        } else {
            SessionStateBus.updateNavState(NavState.Inactive)
        }
    }

    fun injectMockNavState(navState: NavState) {
        SessionStateBus.updateNavState(navState)
    }

    fun startManualRide() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, TripperCompanionService::class.java).apply {
            action = TripperCompanionService.ACTION_START_MANUAL_RIDE
        }
        ContextCompat.startForegroundService(ctx, intent)
    }

    fun endRideNow() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, TripperCompanionService::class.java).apply {
            action = TripperCompanionService.ACTION_END_RIDE_NOW
        }
        ContextCompat.startForegroundService(ctx, intent)
    }

    fun setSimulatedRideRecording(enabled: Boolean) {
        val ctx = getApplication<Application>()
        val action = if (enabled) {
            TripperCompanionService.ACTION_START_SIMULATED_RIDE
        } else {
            TripperCompanionService.ACTION_END_RIDE_NOW
        }
        val intent = Intent(ctx, TripperCompanionService::class.java).apply {
            this.action = action
        }
        ContextCompat.startForegroundService(ctx, intent)
    }

    fun selectRide(rideId: Long?) {
        selectedRideId.value = rideId
    }

    fun deleteRide(rideId: Long) {
        viewModelScope.launch {
            rideDao.deleteRideById(rideId)
        }
    }

    fun groupRides(rideIds: List<Long>, groupName: String?) {
        if (rideIds.isEmpty()) return
        viewModelScope.launch {
            rideDao.updateRideGroup(rideIds, groupName?.trim()?.takeIf { it.isNotEmpty() })
        }
    }

    fun addFuelLog(
        odometerKm: Double,
        fuelLiters: Double,
        pricePerLiter: Double
    ) {
        val totalCost = FuelMileageCalculator.calculateTotalCost(fuelLiters, pricePerLiter)
        val nowEpochMs = System.currentTimeMillis()
        val timeZoneId = ZoneId.systemDefault().id
        viewModelScope.launch {
            rideDao.insertFuelLog(
                FuelLogEntity(
                    timestampEpochMs = nowEpochMs,
                    timeZoneId = timeZoneId,
                    odometerKm = odometerKm,
                    fuelLiters = fuelLiters,
                    pricePerLiter = pricePerLiter,
                    totalCost = totalCost
                )
            )
        }
    }

    fun deleteFuelLog(id: Long) {
        viewModelScope.launch {
            rideDao.deleteFuelLogById(id)
        }
    }

    fun importFuelCsv(uri: Uri, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    ?: error("Unable to read CSV file")
                val entries = FuelMileageCalculator.parseCsv(text)
                for (entry in entries) {
                    rideDao.insertFuelLog(entry)
                }
                entries.size
            }
            onResult(result)
        }
    }

    fun updateDisplayPrefs(prefs: TripperDisplayPrefs) {
        viewModelScope.launch {
            prefsRepo.updateDisplayPrefs(prefs)
            SessionStateBus.updateDisplayPrefs(prefs)
        }
    }

    fun resetPairing() {
        viewModelScope.launch {
            prefsRepo.setPaired(false, null)
        }
    }

    fun setMinRideDistanceMeters(meters: Int) {
        viewModelScope.launch {
            prefsRepo.setMinRideDistanceMeters(meters)
        }
    }

    fun exportBackup(uri: Uri, onResult: (Result<BackupSummary>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                val stream = getApplication<Application>().contentResolver.openOutputStream(uri)
                    ?: error("Unable to open destination file")
                BackupManager.exportToZip(stream, rideDao, prefsRepo)
            }
            onResult(result)
        }
    }

    fun restoreBackup(uri: Uri, onResult: (Result<BackupSummary>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                val stream = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?: error("Unable to open backup file")
                BackupManager.restoreFromZip(stream, rideDao, prefsRepo)
            }
            onResult(result)
        }
    }
}
