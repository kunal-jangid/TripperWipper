package com.tripperwipper.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.tripperwipper.app.MainActivity
import com.tripperwipper.app.R
import com.tripperwipper.app.ble.BikeBleTransport
import com.tripperwipper.app.ble.BikeProfile
import com.tripperwipper.app.ble.KtmBccuBleManager
import com.tripperwipper.app.ble.TripperBleManager
import com.tripperwipper.app.logging.DiagnosticLogger
import com.tripperwipper.app.data.RideDatabase
import com.tripperwipper.app.data.UserPreferencesRepository
import com.tripperwipper.app.telemetry.RideTelemetryRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class TripperCompanionService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var prefsRepo: UserPreferencesRepository
    private var bleManager: BikeBleTransport? = null
    private var currentBikeProfile: BikeProfile? = null
    private lateinit var telemetryRecorder: RideTelemetryRecorder

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        DiagnosticLogger.init(applicationContext, enabled = false)
        prefsRepo = UserPreferencesRepository(applicationContext)
        val db = RideDatabase.getInstance(applicationContext)

        telemetryRecorder = RideTelemetryRecorder(
            context = applicationContext,
            scope = serviceScope,
            rideDao = db.rideDao()
        )
        switchBikeTransport(BikeProfile.ROYAL_ENFIELD_HUNTER_350)

        serviceScope.launch {
            prefsRepo.diagnosticLoggingEnabledFlow.collect { enabled ->
                DiagnosticLogger.setEnabled(enabled)
            }
        }

        serviceScope.launch {
            prefsRepo.bikeProfileFlow.collect { profile ->
                if (profile != currentBikeProfile) {
                    switchBikeTransport(profile)
                }
            }
        }

        serviceScope.launch {
            prefsRepo.displayPrefsFlow.collect { prefs ->
                SessionStateBus.updateDisplayPrefs(prefs)
            }
        }

        serviceScope.launch {
            combine(
                SessionStateBus.blePhase,
                SessionStateBus.liveTelemetry
            ) { phase, telemetry -> phase to telemetry }.collect { (phase, telemetry) ->
                val notification = buildNotification(phase, telemetry)
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFICATION_ID, notification)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promoteToForeground()

        when (intent?.action) {
            ACTION_START_SCAN_OR_CONNECT -> {
                val hasBluetooth = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.BLUETOOTH_CONNECT
                    ) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.BLUETOOTH_SCAN
                        ) == PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }

                if (!hasBluetooth) {
                    Log.w("TripperCompanionService", "Skipping scan: Bluetooth runtime permission not granted")
                    SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
                } else {
                    val targetMac = intent.getStringExtra(EXTRA_TARGET_MAC)
                    bleManager?.startScanAndConnect(targetMac)
                }
            }
            ACTION_SUBMIT_PIN -> {
                val pin = intent.getStringExtra(EXTRA_PIN_DIGITS).orEmpty()
                (bleManager as? TripperBleManager)?.submitPin(pin)
            }
            ACTION_START_MANUAL_RIDE -> {
                telemetryRecorder.startManualGpsRide()
            }
            ACTION_START_SIMULATED_RIDE -> {
                telemetryRecorder.startSimulatedDeskRide()
            }
            ACTION_END_RIDE_NOW -> {
                telemetryRecorder.finalizeAndStopRide()
            }
            ACTION_STOP_SERVICE -> {
                telemetryRecorder.finalizeAndStopRide()
                bleManager?.disconnect(intentionalReset = false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        telemetryRecorder.finalizeAndStopRide()
        bleManager?.destroy()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun switchBikeTransport(profile: BikeProfile) {
        bleManager?.destroy()
        currentBikeProfile = profile
        DiagnosticLogger.i("TripperCompanionService", "Switching BLE transport to ${profile.displayName}")
        bleManager = when (profile) {
            BikeProfile.ROYAL_ENFIELD_HUNTER_350 -> TripperBleManager(
                context = applicationContext,
                scope = serviceScope,
                prefsRepo = prefsRepo,
                onHandshakeConnected = { telemetryRecorder.onBleConnected() },
                onUnexpectedDisconnect = { telemetryRecorder.onUnexpectedBleDisconnect() }
            )
            BikeProfile.KTM_390_ADV_GEN3 -> KtmBccuBleManager(
                context = applicationContext,
                scope = serviceScope,
                onHandshakeConnected = { telemetryRecorder.onBleConnected() },
                onUnexpectedDisconnect = { telemetryRecorder.onUnexpectedBleDisconnect() }
            )
        }
    }

    private fun promoteToForeground() {
        val initialNotification = buildNotification(
            SessionStateBus.blePhase.value,
            SessionStateBus.liveTelemetry.value
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var fgsType = 0
            val hasLocation = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

            val hasBluetooth = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.BLUETOOTH_SCAN
                    ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }

            if (hasLocation) {
                fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            }
            if (hasBluetooth) {
                fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            }

            try {
                if (fgsType != 0) {
                    startForeground(NOTIFICATION_ID, initialNotification, fgsType)
                } else {
                    startForeground(NOTIFICATION_ID, initialNotification)
                }
            } catch (se: SecurityException) {
                Log.e("TripperCompanionService", "SecurityException during startForeground: missing runtime permissions", se)
                SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
                stopSelf()
            }
        } else {
            try {
                startForeground(NOTIFICATION_ID, initialNotification)
            } catch (se: SecurityException) {
                Log.e("TripperCompanionService", "SecurityException during startForeground", se)
                SessionStateBus.updateBlePhase(BleConnectionPhase.DISCONNECTED)
                stopSelf()
            }
        }
    }

    private fun buildNotification(
        phase: BleConnectionPhase,
        telemetry: LiveTelemetryState
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val endRideIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, TripperCompanionService::class.java).apply { action = ACTION_END_RIDE_NOW },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val profile = currentBikeProfile ?: BikeProfile.ROYAL_ENFIELD_HUNTER_350
        val subtitle = when {
            telemetry.isInGracePeriod ->
                "${profile.deviceLabel} disconnected — Ride pauses in ${telemetry.graceSecondsRemaining}s"
            telemetry.isRecording ->
                "Speed: %.0f km/h • Dist: %.2f km".format(
                    telemetry.currentSpeedKmh,
                    telemetry.totalDistanceMeters / 1000.0
                )
            else -> phase.label
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("${profile.shortName} • ${phase.label}")
            .setContentText(subtitle)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .apply {
                if (telemetry.isRecording) {
                    addAction(android.R.drawable.ic_media_pause, "End Ride Now", endRideIntent)
                }
            }
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "tripper_companion_channel"
        const val NOTIFICATION_ID = 3501

        const val ACTION_START_SCAN_OR_CONNECT = "com.tripperwipper.app.action.START_SCAN_OR_CONNECT"
        const val ACTION_SUBMIT_PIN = "com.tripperwipper.app.action.SUBMIT_PIN"
        const val ACTION_START_MANUAL_RIDE = "com.tripperwipper.app.action.START_MANUAL_RIDE"
        const val ACTION_START_SIMULATED_RIDE = "com.tripperwipper.app.action.START_SIMULATED_RIDE"
        const val ACTION_END_RIDE_NOW = "com.tripperwipper.app.action.END_RIDE_NOW"
        const val ACTION_STOP_SERVICE = "com.tripperwipper.app.action.STOP_SERVICE"

        const val EXTRA_TARGET_MAC = "extra_target_mac"
        const val EXTRA_PIN_DIGITS = "extra_pin_digits"
    }
}
