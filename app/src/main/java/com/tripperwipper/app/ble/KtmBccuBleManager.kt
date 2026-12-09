package com.tripperwipper.app.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.tripperwipper.app.logging.DiagnosticLogger
import com.tripperwipper.app.protocol.NavState
import com.tripperwipper.app.protocol.ktm.KtmBccuCrypto
import com.tripperwipper.app.protocol.ktm.KtmBccuProtocol
import com.tripperwipper.app.service.BleConnectionPhase
import com.tripperwipper.app.service.SessionStateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.util.UUID

/**
 * Encrypted-BLE transport for KTM Gen-3 BCCU TFT dashboards (e.g., KTM 390 Adventure Gen-3).
 */
@SuppressLint("MissingPermission")
class KtmBccuBleManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onHandshakeConnected: () -> Unit,
    private val onUnexpectedDisconnect: () -> Unit
) : BikeBleTransport {

    companion object {
        private const val TAG = "KtmBccuBleManager"
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager.adapter
    private val random = SecureRandom()

    private var gattClient: BluetoothGatt? = null
    private var activeDevice: BluetoothDevice? = null
    private var scanJob: Job? = null
    private var navObserveJob: Job? = null

    private var sessionKeys: List<ByteArray> = emptyList()
    private var sessionIv: ByteArray? = null
    private var activeKeyIndex: Int = 0
    private var isAuthenticated: Boolean = false
    private var clientNonceM2: ByteArray? = null
    private var tempSecret: ByteArray? = null

    @Volatile
    override var isIntentionalClockReset: Boolean = false
        private set

    init {
        observeNavigationLoop()
    }

    override fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    override fun startScanAndConnect(targetMacAddress: String?) {
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled) {
            DiagnosticLogger.w(TAG, "Bluetooth adapter disabled")
            return
        }
        if (!hasBluetoothPermission()) {
            DiagnosticLogger.w(TAG, "Missing Bluetooth runtime permissions")
            SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
            return
        }

        if (!targetMacAddress.isNullOrBlank()) {
            val knownDevice = runCatching { adapter.getRemoteDevice(targetMacAddress) }.getOrNull()
            if (knownDevice != null) {
                DiagnosticLogger.i(TAG, "Connecting directly to saved KTM MAC: $targetMacAddress")
                connectToDevice(knownDevice)
                return
            }
        }

        val scanner = adapter.bluetoothLeScanner ?: return
        SessionStateBus.updateBlePhase(BleConnectionPhase.SCANNING)
        DiagnosticLogger.i(TAG, "Scanning for KTM Gen-3 BCCU (service ${KtmBccuProtocol.MAIN_SERVICE})...")
        scanJob?.cancel()

        val filters = listOf(
            ScanFilter.Builder().setServiceUuid(ParcelUuid(KtmBccuProtocol.MAIN_SERVICE)).build()
        )
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device
                DiagnosticLogger.i(TAG, "Found KTM BCCU device: name=${device.name} addr=${device.address} rssi=${result.rssi}")
                runCatching { scanner.stopScan(this) }
                scanJob?.cancel()
                connectToDevice(device)
            }

            override fun onScanFailed(errorCode: Int) {
                DiagnosticLogger.e(TAG, "LE scan failed with errorCode=$errorCode")
                SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
            }
        }

        try {
            scanner.startScan(filters, settings, callback)
        } catch (se: SecurityException) {
            DiagnosticLogger.e(TAG, "SecurityException starting LE scan", se)
            SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
            return
        }

        scanJob = scope.launch {
            delay(20_000L)
            if (isActive) {
                DiagnosticLogger.w(TAG, "KTM BCCU scan timed out after 20s")
                runCatching { scanner.stopScan(callback) }
                SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
            }
        }
    }

    private fun connectToDevice(device: BluetoothDevice) {
        activeDevice = device
        isAuthenticated = false
        sessionKeys = emptyList()
        SessionStateBus.updateBlePhase(BleConnectionPhase.CONNECTING)
        DiagnosticLogger.i(TAG, "Connecting GATT to ${device.address}...")
        try {
            gattClient = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (se: SecurityException) {
            DiagnosticLogger.e(TAG, "SecurityException calling connectGatt", se)
            SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
        }
    }

    override fun disconnect(intentionalReset: Boolean) {
        isIntentionalClockReset = intentionalReset
        scanJob?.cancel()
        isAuthenticated = false
        sessionKeys = emptyList()
        runCatching {
            gattClient?.disconnect()
            gattClient?.close()
        }
        gattClient = null
        SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
        DiagnosticLogger.i(TAG, "Disconnected from KTM BCCU (intentional=$intentionalReset)")
    }

    override fun destroy() {
        navObserveJob?.cancel()
        disconnect(intentionalReset = false)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            DiagnosticLogger.i(TAG, "onConnectionStateChange status=$status newState=$newState")
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                DiagnosticLogger.i(TAG, "GATT connected; discovering services...")
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                val wasAuth = isAuthenticated
                isAuthenticated = false
                sessionKeys = emptyList()
                SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
                if (wasAuth && !isIntentionalClockReset) {
                    onUnexpectedDisconnect()
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            DiagnosticLogger.i(TAG, "onServicesDiscovered status=$status services=${gatt.services.size}")
            if (status != BluetoothGatt.GATT_SUCCESS) return

            gatt.services.forEach { svc ->
                val chars = svc.characteristics.joinToString { it.uuid.toString().substring(4, 8) }
                DiagnosticLogger.d(TAG, "Service ${svc.uuid} -> chars=[$chars]")
            }

            val mainSvc = gatt.getService(KtmBccuProtocol.MAIN_SERVICE)
            if (mainSvc == null) {
                DiagnosticLogger.e(TAG, "MAIN_SERVICE ${KtmBccuProtocol.MAIN_SERVICE} not found!")
                return
            }

            val authReply = mainSvc.getCharacteristic(KtmBccuProtocol.AUTH_REPLY)
            if (authReply != null) {
                gatt.setCharacteristicNotification(authReply, true)
                val cccd = authReply.getDescriptor(KtmBccuProtocol.CCCD)
                if (cccd != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        gatt.writeDescriptor(cccd)
                    }
                    DiagnosticLogger.i(TAG, "Enabled notifications on AUTH_REPLY")
                }
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            DiagnosticLogger.d(TAG, "onDescriptorWrite uuid=${descriptor.uuid} status=$status")
            if (descriptor.characteristic.uuid == KtmBccuProtocol.AUTH_REPLY && status == BluetoothGatt.GATT_SUCCESS) {
                sendAuthHello(gatt)
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: return
            handleCharacteristicNotification(gatt, characteristic.uuid, value)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleCharacteristicNotification(gatt, characteristic.uuid, value)
        }
    }

    private fun sendAuthHello(gatt: BluetoothGatt) {
        val m2 = ByteArray(16).also { random.nextBytes(it) }
        clientNonceM2 = m2
        DiagnosticLogger.i(TAG, "Sending AUTH_REQUEST (M2 nonce, 16 bytes)")
        writeRawCharacteristic(gatt, KtmBccuProtocol.AUTH_REQUEST, m2)
    }

    private fun handleCharacteristicNotification(gatt: BluetoothGatt, uuid: UUID, value: ByteArray) {
        DiagnosticLogger.d(TAG, "Notification from $uuid (${value.size} bytes)")
        if (uuid == KtmBccuProtocol.AUTH_REPLY) {
            if (!isAuthenticated && value.size == 16 && clientNonceM2 != null && tempSecret == null) {
                val (tIv, tSecret) = KtmBccuCrypto.computeTempIvAndSecret(value, clientNonceM2!!)
                sessionIv = tIv
                tempSecret = tSecret
                val hello = KtmBccuCrypto.buildControlMessage(KtmBccuProtocol.CMD_HELLO)
                val encrypted = KtmBccuCrypto.encryptControl(hello, tSecret, tIv)
                DiagnosticLogger.i(TAG, "Derived tempIv/tempSecret; sending encrypted CMD_HELLO")
                writeRawCharacteristic(gatt, KtmBccuProtocol.AUTH_REQUEST, encrypted)
            } else if (!isAuthenticated && value.size == 16 && tempSecret != null && sessionIv != null) {
                val decrypted = KtmBccuCrypto.decryptControl(value, tempSecret!!, sessionIv!!)
                val cmd = decrypted[4].toInt() and 0xFF
                DiagnosticLogger.i(TAG, "Decrypted AUTH_REPLY cmd=$cmd")
                if (cmd == KtmBccuProtocol.CMD_GENERATE_KEYS || cmd >= KtmBccuProtocol.CMD_KEY_ACK_BASE) {
                    val mirrored = KtmBccuCrypto.buildMirrored(decrypted)
                    sessionKeys = KtmBccuCrypto.deriveSessionKeys(decrypted, mirrored, sessionIv!!, tempSecret!!)
                    activeKeyIndex = 0
                    isAuthenticated = true
                    SessionStateBus.updateBlePhase(BleConnectionPhase.CONNECTED_CLOCK)
                    DiagnosticLogger.i(TAG, "KTM BCCU session authenticated (${sessionKeys.size} rotating keys derived)")
                    onHandshakeConnected()
                }
            }
        }
    }

    private fun observeNavigationLoop() {
        navObserveJob = scope.launch {
            SessionStateBus.navState.collectLatest { navState ->
                if (!isAuthenticated) return@collectLatest
                val gatt = gattClient ?: return@collectLatest
                when (navState) {
                    is NavState.Inactive -> {
                        SessionStateBus.updateBlePhase(BleConnectionPhase.CONNECTED_CLOCK)
                        writeEncrypted(gatt, KtmBccuProtocol.NAVIGATION_STATE, byteArrayOf(KtmBccuProtocol.NAV_STATE_IDLE))
                    }
                    is NavState.Active -> {
                        SessionStateBus.updateBlePhase(BleConnectionPhase.CONNECTED_NAVIGATING)
                        writeEncrypted(gatt, KtmBccuProtocol.NAVIGATION_STATE, byteArrayOf(KtmBccuProtocol.NAV_STATE_ACTIVE))
                        writeEncrypted(gatt, KtmBccuProtocol.TURN_ICON, KtmBccuProtocol.encodeTurnIcon(navState.resolvedPrimaryByte.toInt() and 0xFF))
                        writeEncrypted(gatt, KtmBccuProtocol.TURN_DISTANCE, KtmBccuProtocol.encodeDistanceMeters(navState.distanceMeters))
                        navState.totalDistanceMeters?.let { total ->
                            writeEncrypted(gatt, KtmBccuProtocol.REMAINING_DISTANCE, KtmBccuProtocol.encodeDistanceMeters(total))
                        }
                    }
                }
            }
        }
    }

    private fun writeEncrypted(gatt: BluetoothGatt, charUuid: UUID, payload: ByteArray) {
        val iv = sessionIv ?: return
        val key = sessionKeys.getOrNull(activeKeyIndex) ?: return
        val encrypted = KtmBccuCrypto.encryptData(payload, key, iv)
        activeKeyIndex = (activeKeyIndex + 1) % sessionKeys.size
        writeRawCharacteristic(gatt, charUuid, encrypted)
    }

    private fun writeRawCharacteristic(gatt: BluetoothGatt, charUuid: UUID, data: ByteArray) {
        val svc = gatt.getService(KtmBccuProtocol.MAIN_SERVICE) ?: return
        val ch = svc.getCharacteristic(charUuid) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(ch, data, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
        } else {
            @Suppress("DEPRECATION")
            ch.value = data
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(ch)
        }
    }
}
