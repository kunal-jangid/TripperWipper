package com.tripperwipper.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.tripperwipper.app.MainActivity
import com.tripperwipper.app.R
import com.tripperwipper.app.ble.TripperBleManager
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
    private lateinit var bleManager: TripperBleManager
    private lateinit var telemetryRecorder: RideTelemetryRecorder

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        prefsRepo = UserPreferencesRepository(applicationContext)
        val db = RideDatabase.getInstance(applicationContext)

        telemetryRecorder = RideTelemetryRecorder(
            context = applicationContext,
            scope = serviceScope,
            rideDao = db.rideDao()
        )
        bleManager = TripperBleManager(
            context = applicationContext,
            scope = serviceScope,
            prefsRepo = prefsRepo,
            onHandshakeConnected = { telemetryRecorder.onBleConnected() },
            onUnexpectedDisconnect = { telemetryRecorder.onUnexpectedBleDisconnect() }
        )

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
                val targetMac = intent.getStringExtra(EXTRA_TARGET_MAC)
                bleManager.startScanAndConnect(targetMac)
            }
            ACTION_SUBMIT_PIN -> {
                val pin = intent.getStringExtra(EXTRA_PIN_DIGITS).orEmpty()
                bleManager.submitPin(pin)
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
                bleManager.disconnectAndClose()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        telemetryRecorder.finalizeAndStopRide()
        bleManager.disconnectAndClose()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground() {
        val initialNotification = buildNotification(
            SessionStateBus.blePhase.value,
            SessionStateBus.liveTelemetry.value
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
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

        val subtitle = when {
            telemetry.isInGracePeriod ->
                "RE_DISP disconnected — Ride pauses in ${telemetry.graceSecondsRemaining}s"
            telemetry.isRecording ->
                "Speed: %.0f km/h • Dist: %.2f km".format(
                    telemetry.currentSpeedKmh,
                    telemetry.totalDistanceMeters / 1000.0
                )
            else -> phase.label
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Hunter 350 • ${phase.label}")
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
