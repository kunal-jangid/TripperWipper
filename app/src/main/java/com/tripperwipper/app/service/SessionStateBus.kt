package com.tripperwipper.app.service

import com.tripperwipper.app.protocol.NavState
import com.tripperwipper.app.protocol.TripperDisplayPrefs
import com.tripperwipper.app.protocol.VirtualPodState
import com.tripperwipper.app.scraper.UnmatchedManeuverEntry
import com.tripperwipper.app.telemetry.SpeedBracket
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class BleConnectionPhase(val label: String) {
    DISCONNECTED("Disconnected"),
    SCANNING("Scanning for RE_DISP..."),
    CONNECTING("Connecting to RE_DISP..."),
    PIN_REQUIRED("PIN Required on Pod"),
    CONNECTED_CLOCK("Connected (Native Clock)"),
    CONNECTED_COMPASS("Connected (GPS Compass)"),
    CONNECTED_NAVIGATING("Connected (Navigating)"),
    CLOCK_RESET_WAIT("Resetting Pod to Clock (~5s)...")
}

data class LiveTelemetryState(
    val isRecording: Boolean = false,
    val isInGracePeriod: Boolean = false,
    val graceSecondsRemaining: Int = 0,
    val currentSpeedKmh: Float = 0f,
    val currentSpeedBracket: SpeedBracket = SpeedBracket.SLOW_TRAFFIC,
    val currentBearingDeg: Float = 0f,
    val movingDurationMs: Long = 0L,
    val totalDistanceMeters: Double = 0.0,
    val topSpeedKmh: Float = 0f,
    val isSimulatedRide: Boolean = false,
    val isManualRide: Boolean = false
)

object SessionStateBus {
    private val _navState = MutableStateFlow<NavState>(NavState.Inactive)
    val navState: StateFlow<NavState> = _navState.asStateFlow()

    private val _blePhase = MutableStateFlow(BleConnectionPhase.DISCONNECTED)
    val blePhase: StateFlow<BleConnectionPhase> = _blePhase.asStateFlow()

    private val _virtualPodState = MutableStateFlow(VirtualPodState())
    val virtualPodState: StateFlow<VirtualPodState> = _virtualPodState.asStateFlow()

    private val _liveTelemetry = MutableStateFlow(LiveTelemetryState())
    val liveTelemetry: StateFlow<LiveTelemetryState> = _liveTelemetry.asStateFlow()

    private val _displayPrefs = MutableStateFlow(TripperDisplayPrefs())
    val displayPrefs: StateFlow<TripperDisplayPrefs> = _displayPrefs.asStateFlow()

    private val _deskSimulatorEnabled = MutableStateFlow(false)
    val deskSimulatorEnabled: StateFlow<Boolean> = _deskSimulatorEnabled.asStateFlow()

    private val _unmatchedLog = MutableStateFlow<List<UnmatchedManeuverEntry>>(emptyList())
    val unmatchedLog: StateFlow<List<UnmatchedManeuverEntry>> = _unmatchedLog.asStateFlow()

    private val _customHashMappings = MutableStateFlow<Map<Long, Byte>>(emptyMap())
    val customHashMappings: StateFlow<Map<Long, Byte>> = _customHashMappings.asStateFlow()

    private val _packetRatePerSec = MutableStateFlow(0f)
    val packetRatePerSec: StateFlow<Float> = _packetRatePerSec.asStateFlow()

    fun updateNavState(state: NavState) {
        _navState.value = state
    }

    fun updateBlePhase(phase: BleConnectionPhase) {
        _blePhase.value = phase
    }

    fun updateVirtualPodState(state: VirtualPodState) {
        _virtualPodState.value = state
    }

    fun updateLiveTelemetry(transform: (LiveTelemetryState) -> LiveTelemetryState) {
        _liveTelemetry.update(transform)
    }

    fun updateDisplayPrefs(prefs: TripperDisplayPrefs) {
        _displayPrefs.value = prefs
    }

    fun setDeskSimulatorEnabled(enabled: Boolean) {
        _deskSimulatorEnabled.value = enabled
    }

    fun updatePacketRate(rate: Float) {
        _packetRatePerSec.value = rate
    }

    fun recordUnmatchedManeuver(entry: UnmatchedManeuverEntry) {
        _unmatchedLog.update { current -> (listOf(entry) + current).take(25) }
    }

    fun bindCustomHash(dHash: Long, iconCode: Byte) {
        _customHashMappings.update { it + (dHash to iconCode) }
    }
}
