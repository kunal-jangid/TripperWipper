package com.tripperwipper.app.data

import com.tripperwipper.app.protocol.DayNightMode
import com.tripperwipper.app.protocol.IdleScreenMode
import com.tripperwipper.app.protocol.TrafficHandedness
import com.tripperwipper.app.protocol.TripperDisplayPrefs
import com.tripperwipper.app.telemetry.SpeedBracket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupSummary(
    val ridesCount: Int,
    val pointsCount: Int,
    val fuelLogsCount: Int
)

/**
 * Exports and restores all TripperWipper data (rides, GPS points, fuel logs, and display preferences)
 * to and from a portable ZIP archive.
 */
object BackupManager {

    suspend fun exportToZip(
        outputStream: OutputStream,
        rideDao: RideDao,
        prefsRepo: UserPreferencesRepository
    ): BackupSummary = withContext(Dispatchers.IO) {
        val rides = rideDao.getAllRidesOnce()
        val points = rideDao.getAllPointsOnce()
        val fuelLogs = rideDao.getAllFuelLogsOnce()
        val displayPrefs = prefsRepo.displayPrefsFlow.first()

        ZipOutputStream(outputStream).use { zip ->
            writeJsonEntry(zip, "rides.json", encodeRides(rides))
            writeJsonEntry(zip, "ride_points.json", encodePoints(points))
            writeJsonEntry(zip, "fuel_logs.json", encodeFuelLogs(fuelLogs))
            writeJsonEntry(zip, "preferences.json", encodePrefs(displayPrefs))
        }

        BackupSummary(
            ridesCount = rides.size,
            pointsCount = points.size,
            fuelLogsCount = fuelLogs.size
        )
    }

    suspend fun restoreFromZip(
        inputStream: InputStream,
        rideDao: RideDao,
        prefsRepo: UserPreferencesRepository
    ): BackupSummary = withContext(Dispatchers.IO) {
        val entries = mutableMapOf<String, String>()
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val rides = entries["rides.json"]?.let(::decodeRides) ?: emptyList()
        val points = entries["ride_points.json"]?.let(::decodePoints) ?: emptyList()
        val fuelLogs = entries["fuel_logs.json"]?.let(::decodeFuelLogs) ?: emptyList()
        val prefs = entries["preferences.json"]?.let(::decodePrefs)

        rideDao.clearAllRides()
        rideDao.clearAllFuelLogs()

        val rideIdMap = mutableMapOf<Long, Long>()
        for (ride in rides) {
            val oldId = ride.id
            val newId = rideDao.insertRide(ride.copy(id = 0))
            rideIdMap[oldId] = newId
        }

        val remappedPoints = points.mapNotNull { pt ->
            val newRideId = rideIdMap[pt.rideId] ?: return@mapNotNull null
            pt.copy(id = 0, rideId = newRideId)
        }
        if (remappedPoints.isNotEmpty()) {
            rideDao.insertPoints(remappedPoints)
        }

        for (log in fuelLogs) {
            rideDao.insertFuelLog(log.copy(id = 0))
        }

        if (prefs != null) {
            prefsRepo.updateDisplayPrefs(prefs)
        }

        BackupSummary(
            ridesCount = rides.size,
            pointsCount = remappedPoints.size,
            fuelLogsCount = fuelLogs.size
        )
    }

    private fun writeJsonEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun encodeRides(rides: List<RideEntity>): String {
        val arr = JSONArray()
        for (r in rides) {
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("startTimeEpochMs", r.startTimeEpochMs)
                    put("endTimeEpochMs", r.endTimeEpochMs ?: JSONObject.NULL)
                    put("totalDistanceMeters", r.totalDistanceMeters)
                    put("totalElapsedMs", r.totalElapsedMs)
                    put("totalMovingMs", r.totalMovingMs)
                    put("avgMovingSpeedKmh", r.avgMovingSpeedKmh.toDouble())
                    put("topSpeedKmh", r.topSpeedKmh.toDouble())
                    put("startLat", r.startLat)
                    put("startLng", r.startLng)
                    put("endLat", r.endLat)
                    put("endLng", r.endLng)
                    put("isActive", r.isActive)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeRides(json: String): List<RideEntity> {
        val arr = JSONArray(json)
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            RideEntity(
                id = o.getLong("id"),
                startTimeEpochMs = o.getLong("startTimeEpochMs"),
                endTimeEpochMs = if (o.isNull("endTimeEpochMs")) null else o.getLong("endTimeEpochMs"),
                totalDistanceMeters = o.getDouble("totalDistanceMeters"),
                totalElapsedMs = o.getLong("totalElapsedMs"),
                totalMovingMs = o.getLong("totalMovingMs"),
                avgMovingSpeedKmh = o.getDouble("avgMovingSpeedKmh").toFloat(),
                topSpeedKmh = o.getDouble("topSpeedKmh").toFloat(),
                startLat = o.getDouble("startLat"),
                startLng = o.getDouble("startLng"),
                endLat = o.getDouble("endLat"),
                endLng = o.getDouble("endLng"),
                isActive = o.optBoolean("isActive", false)
            )
        }
    }

    private fun encodePoints(points: List<RidePointEntity>): String {
        val arr = JSONArray()
        for (p in points) {
            arr.put(
                JSONObject().apply {
                    put("rideId", p.rideId)
                    put("timestampEpochMs", p.timestampEpochMs)
                    put("lat", p.lat)
                    put("lng", p.lng)
                    put("speedKmh", p.speedKmh.toDouble())
                    put("bearingDeg", p.bearingDeg.toDouble())
                    put("accuracyMeters", p.accuracyMeters.toDouble())
                    put("speedBracket", p.speedBracket.name)
                }
            )
        }
        return arr.toString()
    }

    private fun decodePoints(json: String): List<RidePointEntity> {
        val arr = JSONArray(json)
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            RidePointEntity(
                rideId = o.getLong("rideId"),
                timestampEpochMs = o.getLong("timestampEpochMs"),
                lat = o.getDouble("lat"),
                lng = o.getDouble("lng"),
                speedKmh = o.getDouble("speedKmh").toFloat(),
                bearingDeg = o.getDouble("bearingDeg").toFloat(),
                accuracyMeters = o.getDouble("accuracyMeters").toFloat(),
                speedBracket = runCatching {
                    SpeedBracket.valueOf(o.getString("speedBracket"))
                }.getOrDefault(SpeedBracket.CITY)
            )
        }
    }

    private fun encodeFuelLogs(logs: List<FuelLogEntity>): String {
        val arr = JSONArray()
        for (l in logs) {
            arr.put(
                JSONObject().apply {
                    put("timestampEpochMs", l.timestampEpochMs)
                    put("timeZoneId", l.timeZoneId)
                    put("odometerKm", l.odometerKm)
                    put("fuelLiters", l.fuelLiters)
                    put("pricePerLiter", l.pricePerLiter)
                    put("totalCost", l.totalCost)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeFuelLogs(json: String): List<FuelLogEntity> {
        val arr = JSONArray(json)
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            FuelLogEntity(
                timestampEpochMs = o.getLong("timestampEpochMs"),
                timeZoneId = o.getString("timeZoneId"),
                odometerKm = o.getDouble("odometerKm"),
                fuelLiters = o.getDouble("fuelLiters"),
                pricePerLiter = o.getDouble("pricePerLiter"),
                totalCost = o.getDouble("totalCost")
            )
        }
    }

    private fun encodePrefs(prefs: TripperDisplayPrefs): String {
        return JSONObject().apply {
            put("use24Hour", prefs.use24Hour)
            put("idleScreenMode", prefs.idleScreenMode.name)
            put("dayNightMode", prefs.dayNightMode.name)
            put("trafficHandedness", prefs.trafficHandedness.name)
        }.toString()
    }

    private fun decodePrefs(json: String): TripperDisplayPrefs {
        val o = JSONObject(json)
        val defaults = TripperDisplayPrefs()
        return TripperDisplayPrefs(
            use24Hour = o.optBoolean("use24Hour", defaults.use24Hour),
            idleScreenMode = runCatching {
                IdleScreenMode.valueOf(o.getString("idleScreenMode"))
            }.getOrDefault(defaults.idleScreenMode),
            dayNightMode = runCatching {
                DayNightMode.valueOf(o.getString("dayNightMode"))
            }.getOrDefault(defaults.dayNightMode),
            trafficHandedness = runCatching {
                TrafficHandedness.valueOf(o.getString("trafficHandedness"))
            }.getOrDefault(defaults.trafficHandedness)
        )
    }
}
