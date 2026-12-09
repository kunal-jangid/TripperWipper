package com.tripperwipper.app.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.tripperwipper.app.data.UserPreferencesRepository
import com.tripperwipper.app.protocol.DayNightMode
import com.tripperwipper.app.protocol.IdleScreenMode
import com.tripperwipper.app.protocol.NavState
import com.tripperwipper.app.protocol.TripperPacketAssembler
import com.tripperwipper.app.protocol.TripperPacketDecoder
import com.tripperwipper.app.protocol.TripperProtocolConstants
import com.tripperwipper.app.service.BleConnectionPhase
import com.tripperwipper.app.service.SessionStateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalTime

@SuppressLint("MissingPermission")
class TripperBleManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val prefsRepo: UserPreferencesRepository,
    private val onHandshakeConnected: () -> Unit,
    private val onUnexpectedDisconnect: () -> Unit
) : BikeBleTransport {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager.adapter

    private var gattClient: BluetoothGatt? = null
    private var gattServer: BluetoothGattServer? = null
    private var writableCharacteristic: BluetoothGattCharacteristic? = null
    private var activeDevice: BluetoothDevice? = null

    private var watchdogJob: Job? = null
    private var scanJob: Job? = null
    private var autoReconnectJob: Job? = null
    private var routeStartedUntilMs: Long = 0L
    private var lastCompassSectorByte: Byte? = null
    private var wasNavigating: Boolean = false

    @Volatile
    override var isIntentionalClockReset: Boolean = false
        private set

    private val packetTimestamps = ArrayDeque<Long>()

    private val writeQueue = GattWriteQueue(scope = scope) { packet ->
        dispatchPacketToUiAndBle(packet)
    }

    init {
        observeNavigationAndSimulatorLoop()
    }

    override fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_SCAN
                ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    override fun startScanAndConnect(targetMacAddress: String?) {
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled) return
        if (!hasBluetoothPermission()) {
            Log.w("TripperBleManager", "Cannot scan/connect: Bluetooth runtime permission missing")
            SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
            return
        }

        ensureLocalGattServerOpen()

        if (!targetMacAddress.isNullOrBlank()) {
            val knownDevice = runCatching { adapter.getRemoteDevice(targetMacAddress) }.getOrNull()
            if (knownDevice != null) {
                connectToDevice(knownDevice)
                return
            }
        }

        val scanner = adapter.bluetoothLeScanner ?: return
        SessionStateBus.updateBlePhase(BleConnectionPhase.SCANNING)
        scanJob?.cancel()

        val filters = listOf(
            ScanFilter.Builder().setDeviceName(TripperProtocolConstants.DEVICE_NAME).build()
        )
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        try {
            scanner.startScan(filters, settings, scanCallback)
        } catch (se: SecurityException) {
            Log.e("TripperBleManager", "SecurityException starting LE scan", se)
            SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
            return
        }
        scanJob = scope.launch {
            delay(15_000L)
            runCatching { scanner.stopScan(scanCallback) }
            if (SessionStateBus.blePhase.value == BleConnectionPhase.SCANNING) {
                SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
            }
        }
    }

    fun connectToDevice(device: BluetoothDevice) {
        if (!hasBluetoothPermission()) {
            Log.w("TripperBleManager", "Cannot connect to device: Bluetooth runtime permission missing")
            SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
            return
        }
        scanJob?.cancel()
        runCatching { bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        ensureLocalGattServerOpen()
        activeDevice = device
        SessionStateBus.updateBlePhase(BleConnectionPhase.CONNECTING)
        gattClient?.close()
        try {
            gattClient = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (se: SecurityException) {
            Log.e("TripperBleManager", "SecurityException calling connectGatt", se)
            SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
        }
    }

    fun submitPin(pinDigits: String) {
        if (pinDigits.length != 6) return
        scope.launch {
            writeQueue.enqueue(TripperPacketAssembler.pinPacket(pinDigits))
            delay(200L)
            val prefs = SessionStateBus.displayPrefs.value
            val now = LocalTime.now()
            writeQueue.enqueue(TripperPacketAssembler.setTimePacket(now.hour, now.minute, prefs.use24Hour))
            delay(150L)
            writeQueue.enqueue(TripperPacketAssembler.pingFw())
            prefsRepo.setPaired(true, activeDevice?.address)
            transitionToConnectedIdle()
            onHandshakeConnected()
        }
    }

    override fun disconnect(intentionalReset: Boolean) {
        disconnectAndClose()
    }

    override fun destroy() {
        disconnectAndClose()
    }

    fun disconnectAndClose() {
        isIntentionalClockReset = false
        stopAutoReconnectPolling()
        watchdogJob?.cancel()
        scanJob?.cancel()
        writeQueue.clear()
        runCatching { gattClient?.disconnect() }
        runCatching { gattClient?.close() }
        gattClient = null
        writableCharacteristic = null
        SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
    }

    private fun ensureLocalGattServerOpen() {
        if (gattServer != null) return
        if (!hasBluetoothPermission()) return
        val server = runCatching { bluetoothManager.openGattServer(context, gattServerCallback) }.getOrNull() ?: return
        val service = BluetoothGattService(
            TripperProtocolConstants.SERVICE_UUID,
            BluetoothGattService.SERVICE_TYPE_PRIMARY
        )
        val characteristic = BluetoothGattCharacteristic(
            TripperProtocolConstants.CHARACTERISTIC_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE
        )
        service.addCharacteristic(characteristic)
        server.addService(service)
        gattServer = server
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            val device = result?.device ?: return
            if (device.name == TripperProtocolConstants.DEVICE_NAME ||
                result.scanRecord?.deviceName == TripperProtocolConstants.DEVICE_NAME
            ) {
                connectToDevice(device)
            }
        }
    }

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice?,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic?,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            if (responseNeeded && device != null) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    gatt.discoverServices()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    writableCharacteristic = null
                    writeQueue.clear()
                    gatt.close()
                    gattClient = null

                    if (isIntentionalClockReset) {
                        scope.launch {
                            delay(TripperProtocolConstants.CLOCK_RESET_RECONNECT_DELAY_MS)
                            isIntentionalClockReset = false
                            activeDevice?.let { connectToDevice(it) }
                        }
                    } else {
                        SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
                        onUnexpectedDisconnect()
                        startAutoReconnectPolling()
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            val service = gatt.getService(TripperProtocolConstants.SERVICE_UUID) ?: return
            val char = service.getCharacteristic(TripperProtocolConstants.CHARACTERISTIC_UUID) ?: return
            writableCharacteristic = char

            scope.launch {
                // Wait 200ms after discovery before first write (per PROTOCOL.md §1)
                delay(TripperProtocolConstants.POST_DISCOVERY_DELAY_MS)
                val pairing = prefsRepo.pairingPrefsFlow.first()
                if (pairing.isPaired) {
                    runResumeHandshake()
                } else {
                    runShowPinHandshake()
                }
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            writeQueue.onCharacteristicWriteCompleted(status)
        }
    }

    private suspend fun runShowPinHandshake() {
        stopAutoReconnectPolling()
        SessionStateBus.updateBlePhase(BleConnectionPhase.PIN_REQUIRED)
        writeQueue.enqueue(TripperPacketAssembler.handshakeShowPin())
        startWatchdogLoop()
    }

    private suspend fun runResumeHandshake() {
        stopAutoReconnectPolling()
        val prefs = SessionStateBus.displayPrefs.value
        val now = LocalTime.now()
        writeQueue.enqueue(TripperPacketAssembler.handshakeResume())
        delay(200L)
        writeQueue.enqueue(TripperPacketAssembler.setTimePacket(now.hour, now.minute, prefs.use24Hour))
        delay(150L)
        writeQueue.enqueue(TripperPacketAssembler.pingFw())
        delay(150L)
        writeQueue.enqueue(TripperPacketAssembler.pingFw())
        delay(300L)
        prefsRepo.setPaired(true, activeDevice?.address)
        transitionToConnectedIdle()
        startWatchdogLoop()
        onHandshakeConnected()
    }

    fun startAutoReconnectPolling() {
        if (autoReconnectJob?.isActive == true) return
        autoReconnectJob = scope.launch {
            while (isActive) {
                // Poll every 6 seconds to reconnect to RE_DISP after unexpected drop (e.g. ignition off at red light)
                delay(6000L)

                val phase = SessionStateBus.blePhase.value
                val isConnected = phase == BleConnectionPhase.CONNECTED_CLOCK ||
                    phase == BleConnectionPhase.CONNECTED_COMPASS ||
                    phase == BleConnectionPhase.CONNECTED_NAVIGATING

                if (isConnected) {
                    break
                }

                val adapter = bluetoothAdapter
                if (adapter == null || !adapter.isEnabled || !hasBluetoothPermission()) {
                    continue
                }

                ensureLocalGattServerOpen()

                val pairing = prefsRepo.pairingPrefsFlow.first()
                val targetMac = activeDevice?.address ?: pairing.pairedMacAddress

                if (!targetMac.isNullOrBlank()) {
                    val knownDevice = runCatching { adapter.getRemoteDevice(targetMac) }.getOrNull()
                    if (knownDevice != null) {
                        SessionStateBus.updateBlePhase(BleConnectionPhase.CONNECTING)
                        gattClient?.close()
                        try {
                            gattClient = knownDevice.connectGatt(
                                context,
                                false,
                                gattCallback,
                                BluetoothDevice.TRANSPORT_LE
                            )
                        } catch (se: SecurityException) {
                            Log.e("TripperBleManager", "SecurityException during autoReconnect connectGatt", se)
                        }
                        continue
                    }
                }

                // If MAC not known yet, run a short 3.5s scan
                val scanner = adapter.bluetoothLeScanner
                if (scanner != null) {
                    SessionStateBus.updateBlePhase(BleConnectionPhase.SCANNING)
                    val filters = listOf(
                        ScanFilter.Builder().setDeviceName(TripperProtocolConstants.DEVICE_NAME).build()
                    )
                    val settings = ScanSettings.Builder()
                        .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                        .build()

                    try {
                        scanner.startScan(filters, settings, scanCallback)
                        delay(3500L)
                        runCatching { scanner.stopScan(scanCallback) }
                    } catch (se: SecurityException) {
                        Log.e("TripperBleManager", "SecurityException during autoReconnect scan", se)
                    }

                    if (SessionStateBus.blePhase.value == BleConnectionPhase.SCANNING) {
                        SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
                    }
                }
            }
        }
    }

    fun stopAutoReconnectPolling() {
        autoReconnectJob?.cancel()
        autoReconnectJob = null
    }

    private fun transitionToConnectedIdle() {
        val nav = SessionStateBus.navState.value
        val prefs = SessionStateBus.displayPrefs.value
        val phase = when {
            nav is NavState.Active -> BleConnectionPhase.CONNECTED_NAVIGATING
            prefs.idleScreenMode == IdleScreenMode.GPS_COMPASS -> BleConnectionPhase.CONNECTED_COMPASS
            else -> BleConnectionPhase.CONNECTED_CLOCK
        }
        SessionStateBus.updateBlePhase(phase)
    }

    private fun startWatchdogLoop() {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            while (isActive) {
                delay(1000L)
                if (isIntentionalClockReset) continue

                val elapsedSinceWrite = System.currentTimeMillis() - writeQueue.lastWriteTimestampMs
                if (elapsedSinceWrite >= TripperProtocolConstants.WATCHDOG_INTERVAL_MS) {
                    emitCurrentScreenOrKeepalive()
                }
            }
        }
    }

    private fun observeNavigationAndSimulatorLoop() {
        scope.launch {
            SessionStateBus.navState.collectLatest { nav ->
                val phase = SessionStateBus.blePhase.value
                val simEnabled = SessionStateBus.deskSimulatorEnabled.value
                val isBleReady = phase == BleConnectionPhase.CONNECTED_CLOCK ||
                    phase == BleConnectionPhase.CONNECTED_COMPASS ||
                    phase == BleConnectionPhase.CONNECTED_NAVIGATING

                if (!isBleReady && !simEnabled) return@collectLatest

                val prefs = SessionStateBus.displayPrefs.value
                when (nav) {
                    is NavState.Active -> {
                        if (!wasNavigating) {
                            wasNavigating = true
                            routeStartedUntilMs = System.currentTimeMillis() + 2000L
                            writeQueue.enqueue(TripperPacketAssembler.routeStartedPacket(isNightActive()))
                            delay(2000L)
                        }
                        if (isBleReady) {
                            SessionStateBus.updateBlePhase(BleConnectionPhase.CONNECTED_NAVIGATING)
                        }
                        writeQueue.enqueue(
                            TripperPacketAssembler.navigationPacket(nav, prefs, isNightActive())
                        )
                    }
                    is NavState.Inactive -> {
                        if (wasNavigating) {
                            wasNavigating = false
                            if (prefs.idleScreenMode == IdleScreenMode.NATIVE_CLOCK && isBleReady) {
                                // Trigger ~5s firmware watchdog drop + 1s reconnect to return Pod to clock
                                triggerIntentionalClockReset()
                                return@collectLatest
                            }
                        }
                        emitCurrentScreenOrKeepalive()
                    }
                }
            }
        }
    }

    private fun triggerIntentionalClockReset() {
        isIntentionalClockReset = true
        writeQueue.clear()
        SessionStateBus.updateBlePhase(BleConnectionPhase.CLOCK_RESET_WAIT)
        // Also update virtual pod immediately for clarity
        SessionStateBus.updateVirtualPodState(
            TripperPacketDecoder.decode(TripperPacketAssembler.pingFw())
        )
        // Safety fallback: if Pod does not drop link within 6000ms, force reconnect
        scope.launch {
            delay(6000L)
            if (isIntentionalClockReset) {
                isIntentionalClockReset = false
                runCatching { gattClient?.disconnect() }
                runCatching { gattClient?.close() }
                gattClient = null
                delay(TripperProtocolConstants.CLOCK_RESET_RECONNECT_DELAY_MS)
                activeDevice?.let { connectToDevice(it) }
            }
        }
    }

    private fun emitCurrentScreenOrKeepalive() {
        val phase = SessionStateBus.blePhase.value
        val simEnabled = SessionStateBus.deskSimulatorEnabled.value
        if (phase == BleConnectionPhase.PIN_REQUIRED) {
            writeQueue.enqueue(TripperPacketAssembler.pingFw())
            return
        }
        val isBleConnected = phase == BleConnectionPhase.CONNECTED_CLOCK ||
            phase == BleConnectionPhase.CONNECTED_COMPASS ||
            phase == BleConnectionPhase.CONNECTED_NAVIGATING

        if (!isBleConnected && !simEnabled) return

        val nav = SessionStateBus.navState.value
        val prefs = SessionStateBus.displayPrefs.value
        val isNight = isNightActive()

        if (nav is NavState.Active) {
            val pkt = if (System.currentTimeMillis() < routeStartedUntilMs) {
                TripperPacketAssembler.routeStartedPacket(isNight)
            } else {
                TripperPacketAssembler.navigationPacket(nav, prefs, isNight)
            }
            writeQueue.enqueue(pkt)
        } else {
            when (prefs.idleScreenMode) {
                IdleScreenMode.NATIVE_CLOCK -> {
                    if (isBleConnected) SessionStateBus.updateBlePhase(BleConnectionPhase.CONNECTED_CLOCK)
                    writeQueue.enqueue(TripperPacketAssembler.pingFw())
                }
                IdleScreenMode.GPS_COMPASS -> {
                    if (isBleConnected) SessionStateBus.updateBlePhase(BleConnectionPhase.CONNECTED_COMPASS)
                    val bearing = SessionStateBus.liveTelemetry.value.currentBearingDeg
                    val (pkt, sectorByte) = TripperPacketAssembler.compassPacket(
                        bearingDeg = bearing,
                        previousSectorByte = lastCompassSectorByte,
                        isNight = isNight
                    )
                    lastCompassSectorByte = sectorByte
                    writeQueue.enqueue(pkt)
                }
            }
        }
    }

    private fun dispatchPacketToUiAndBle(packet20: ByteArray): Boolean {
        val now = System.currentTimeMillis()
        packetTimestamps.addLast(now)
        while (packetTimestamps.isNotEmpty() && now - packetTimestamps.first() > 5000L) {
            packetTimestamps.removeFirst()
        }
        SessionStateBus.updatePacketRate(packetTimestamps.size / 5.0f)
        SessionStateBus.updateVirtualPodState(TripperPacketDecoder.decode(packet20))

        val gatt = gattClient
        val characteristic = writableCharacteristic
        if (gatt == null || characteristic == null) {
            // Desk simulator mode (no physical BLE link): complete immediately
            writeQueue.onCharacteristicWriteCompleted(BluetoothGatt.GATT_SUCCESS)
            return true
        }

        val supportsNoResponse =
            (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
        val writeType = if (supportsNoResponse) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(characteristic, packet20, writeType) == BluetoothGatt.GATT_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            characteristic.writeType = writeType
            @Suppress("DEPRECATION")
            characteristic.value = packet20
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(characteristic)
        }
    }

    private fun isNightActive(): Boolean {
        return when (SessionStateBus.displayPrefs.value.dayNightMode) {
            DayNightMode.FORCE_DAY -> false
            DayNightMode.FORCE_NIGHT -> true
            DayNightMode.AUTO_SYSTEM -> {
                val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                uiMode == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }
}
