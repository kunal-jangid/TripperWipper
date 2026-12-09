package com.tripperwipper.app.telemetry

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.tripperwipper.app.data.RideDao
import com.tripperwipper.app.data.RideEntity
import com.tripperwipper.app.data.RidePointEntity
import com.tripperwipper.app.service.LiveTelemetryState
import com.tripperwipper.app.service.SessionStateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

@SuppressLint("MissingPermission")
class RideTelemetryRecorder(
    context: Context,
    private val scope: CoroutineScope,
    private val rideDao: RideDao
) {
    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)
    private val prefsRepo = com.tripperwipper.app.data.UserPreferencesRepository(context)
    private var activeRideId: Long? = null
    private val recordedSamples = mutableListOf<RidePointSample>()

    private var gracePeriodJob: Job? = null
    private var simulationJob: Job? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            if (loc.hasAccuracy() && loc.accuracy > RideCalculator.MAX_ACCEPTABLE_ACCURACY_METERS) {
                return
            }
            val now = if (loc.time > 0) loc.time else System.currentTimeMillis()
            val prevSample = recordedSamples.lastOrNull()
            val speedKmh = if (loc.hasSpeed()) {
                loc.speed * 3.6f
            } else if (prevSample != null && now > prevSample.timestampEpochMs) {
                val distM = RideCalculator.haversineMeters(prevSample.lat, prevSample.lng, loc.latitude, loc.longitude)
                val dtSec = (now - prevSample.timestampEpochMs) / 1000.0
                ((distM / dtSec) * 3.6).toFloat()
            } else {
                0f
            }

            recordPoint(
                timestampEpochMs = now,
                lat = loc.latitude,
                lng = loc.longitude,
                speedKmh = speedKmh,
                bearingDeg = if (loc.hasBearing()) loc.bearing else 0f,
                accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else 5f
            )
        }
    }

    fun onBleConnected() {
        gracePeriodJob?.cancel()
        gracePeriodJob = null
        SessionStateBus.updateLiveTelemetry {
            it.copy(isInGracePeriod = false, graceSecondsRemaining = 0)
        }
        if (activeRideId != null) return

        startGpsRecordingSession(isManual = false)
    }

    fun startManualGpsRide() {
        gracePeriodJob?.cancel()
        gracePeriodJob = null
        if (activeRideId != null) return

        startGpsRecordingSession(isManual = true)
    }

    private fun startGpsRecordingSession(isManual: Boolean) {
        scope.launch {
            val now = System.currentTimeMillis()
            val newRideId = rideDao.insertRide(
                RideEntity(
                    startTimeEpochMs = now,
                    endTimeEpochMs = null,
                    totalDistanceMeters = 0.0,
                    totalElapsedMs = 0L,
                    totalMovingMs = 0L,
                    avgMovingSpeedKmh = 0f,
                    topSpeedKmh = 0f,
                    startLat = 0.0,
                    startLng = 0.0,
                    endLat = 0.0,
                    endLng = 0.0,
                    isActive = true
                )
            )
            activeRideId = newRideId
            recordedSamples.clear()
            SessionStateBus.updateLiveTelemetry {
                LiveTelemetryState(
                    isRecording = true,
                    isSimulatedRide = false,
                    isManualRide = isManual
                )
            }
            // Seed initial point from last known location if available
            runCatching {
                fusedClient.lastLocation.addOnSuccessListener { loc ->
                    if (loc != null && activeRideId == newRideId && recordedSamples.isEmpty()) {
                        recordPoint(
                            timestampEpochMs = System.currentTimeMillis(),
                            lat = loc.latitude,
                            lng = loc.longitude,
                            speedKmh = if (loc.hasSpeed()) loc.speed * 3.6f else 0f,
                            bearingDeg = if (loc.hasBearing()) loc.bearing else 0f,
                            accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else 10f
                        )
                    }
                }
            }
            startLocationUpdates()
        }
    }

    fun onUnexpectedBleDisconnect() {
        if (activeRideId == null || gracePeriodJob != null) return
        gracePeriodJob = scope.launch {
            val totalSeconds = (RideCalculator.DISCONNECT_GRACE_PERIOD_MS / 1000L).toInt()
            for (remaining in totalSeconds downTo 1) {
                SessionStateBus.updateLiveTelemetry {
                    it.copy(isInGracePeriod = true, graceSecondsRemaining = remaining)
                }
                delay(1000L)
            }
            finalizeAndStopRide()
        }
    }

    fun startSimulatedDeskRide() {
        if (activeRideId != null) return
        scope.launch {
            val now = System.currentTimeMillis()
            val newRideId = rideDao.insertRide(
                RideEntity(
                    startTimeEpochMs = now,
                    endTimeEpochMs = null,
                    totalDistanceMeters = 0.0,
                    totalElapsedMs = 0L,
                    totalMovingMs = 0L,
                    avgMovingSpeedKmh = 0f,
                    topSpeedKmh = 0f,
                    startLat = 12.9716,
                    startLng = 77.5946,
                    endLat = 12.9716,
                    endLng = 77.5946,
                    isActive = true
                )
            )
            activeRideId = newRideId
            recordedSamples.clear()
            SessionStateBus.updateLiveTelemetry {
                LiveTelemetryState(
                    isRecording = true,
                    isSimulatedRide = true,
                    isManualRide = true
                )
            }

            simulationJob?.cancel()
            simulationJob = scope.launch {
                var lat = 12.9716
                var lng = 77.5946
                var step = 0
                val simulatedSpeeds = listOf(14f, 28f, 42f, 64f, 86f, 55f, 32f, 18f)
                while (isActive) {
                    val speedKmh = simulatedSpeeds[(step / 6) % simulatedSpeeds.size]
                    val bearingDeg = ((step * 8) % 360).toFloat()
                    val metersStep = (speedKmh / 3.6) * 1.5
                    lat += (metersStep * cos(Math.toRadians(bearingDeg.toDouble()))) / 111_320.0
                    lng += (metersStep * sin(Math.toRadians(bearingDeg.toDouble()))) / 108_000.0
                    recordPoint(
                        timestampEpochMs = System.currentTimeMillis(),
                        lat = lat,
                        lng = lng,
                        speedKmh = speedKmh,
                        bearingDeg = bearingDeg,
                        accuracyMeters = 4.0f
                    )
                    step++
                    delay(1500L)
                }
            }
        }
    }

    fun finalizeAndStopRide() {
        gracePeriodJob?.cancel()
        gracePeriodJob = null
        simulationJob?.cancel()
        simulationJob = null
        runCatching { fusedClient.removeLocationUpdates(locationCallback) }

        val rideId = activeRideId ?: return
        activeRideId = null
        val snapshot = recordedSamples.toList()
        recordedSamples.clear()

        scope.launch {
            val summary = RideCalculator.computeSummary(snapshot)
            val telemetryState = SessionStateBus.liveTelemetry.value
            val isUserInitiated = telemetryState.isSimulatedRide || telemetryState.isManualRide
            val minDistanceMeters = prefsRepo.minRideDistanceMetersFlow.firstOrNull() ?: 1000
            val belowThreshold = !telemetryState.isSimulatedRide && summary.totalDistanceMeters < minDistanceMeters
            if (belowThreshold || (!isUserInitiated && RideCalculator.shouldDiscardMicroRide(summary.totalElapsedMs, summary.totalDistanceMeters))) {
                rideDao.deleteRideById(rideId)
            } else if (snapshot.isNotEmpty()) {
                val first = snapshot.first()
                val last = snapshot.last()
                rideDao.updateRide(
                    RideEntity(
                        id = rideId,
                        startTimeEpochMs = first.timestampEpochMs,
                        endTimeEpochMs = last.timestampEpochMs,
                        totalDistanceMeters = summary.totalDistanceMeters,
                        totalElapsedMs = summary.totalElapsedMs,
                        totalMovingMs = summary.totalMovingMs,
                        avgMovingSpeedKmh = summary.avgMovingSpeedKmh,
                        topSpeedKmh = summary.topSpeedKmh,
                        startLat = first.lat,
                        startLng = first.lng,
                        endLat = last.lat,
                        endLng = last.lng,
                        isActive = false
                    )
                )
            } else {
                rideDao.deleteRideById(rideId)
            }
            SessionStateBus.updateLiveTelemetry { LiveTelemetryState() }
        }
    }

    private fun startLocationUpdates() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1500L)
            .setMinUpdateIntervalMillis(1000L)
            .build()
        runCatching {
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        }
    }

    private fun recordPoint(
        timestampEpochMs: Long,
        lat: Double,
        lng: Double,
        speedKmh: Float,
        bearingDeg: Float,
        accuracyMeters: Float
    ) {
        val rideId = activeRideId ?: return
        val sample = RidePointSample(timestampEpochMs, lat, lng, speedKmh)
        recordedSamples.add(sample)
        val bracket = SpeedBracket.fromSpeedKmh(speedKmh)
        val summary = RideCalculator.computeSummary(recordedSamples)

        SessionStateBus.updateLiveTelemetry { current ->
            current.copy(
                currentSpeedKmh = speedKmh,
                currentSpeedBracket = bracket,
                currentBearingDeg = bearingDeg,
                movingDurationMs = summary.totalMovingMs,
                totalDistanceMeters = summary.totalDistanceMeters,
                topSpeedKmh = summary.topSpeedKmh
            )
        }

        scope.launch {
            rideDao.insertPoint(
                RidePointEntity(
                    rideId = rideId,
                    timestampEpochMs = timestampEpochMs,
                    lat = lat,
                    lng = lng,
                    speedKmh = speedKmh,
                    bearingDeg = bearingDeg,
                    accuracyMeters = accuracyMeters,
                    speedBracket = bracket
                )
            )
        }
    }
}
