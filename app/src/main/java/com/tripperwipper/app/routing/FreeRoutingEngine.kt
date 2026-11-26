package com.tripperwipper.app.routing

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.tripperwipper.app.protocol.NavState
import com.tripperwipper.app.protocol.TripperIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

data class RoutePoint(val lat: Double, val lng: Double)

data class RouteStep(
    val instruction: String,
    val distanceMeters: Int,
    val icon: TripperIcon,
    val location: RoutePoint
)

data class NavigationRoute(
    val totalDistanceMeters: Int,
    val totalDurationSeconds: Int,
    val polyline: List<RoutePoint>,
    val steps: List<RouteStep>
)

data class GeocodedPlace(
    val displayName: String,
    val shortName: String,
    val lat: Double,
    val lng: Double,
    val distanceMeters: Int? = null
) {
    fun formattedDistance(): String? {
        val dist = distanceMeters ?: return null
        return if (dist < 1000) {
            "${dist} m away"
        } else {
            String.format(Locale.US, "%.1f km away", dist / 1000.0)
        }
    }
}

object FreeRoutingEngine {

    /**
     * Resolves the device's current GPS location using Google Play Services FusedLocationProviderClient.
     * Returns null if permissions are not granted or location is unavailable.
     */
    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(context: Context): RoutePoint? = withContext(Dispatchers.IO) {
        runCatching {
            val hasFine = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasFine && !hasCoarse) return@runCatching null

            val fused = LocationServices.getFusedLocationProviderClient(context)
            val lastLoc = fused.lastLocation.await()
            if (lastLoc != null) {
                return@runCatching RoutePoint(lastLoc.latitude, lastLoc.longitude)
            }

            val currentLoc = fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
            if (currentLoc != null) {
                return@runCatching RoutePoint(currentLoc.latitude, currentLoc.longitude)
            }
            null
        }.getOrNull()
    }

    /**
     * Calculates distance between two coordinates in meters using the Haversine formula.
     */
    fun calculateDistanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Int {
        val r = 6371000.0 // Earth radius in meters
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
                kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
                kotlin.math.sin(dLng / 2) * kotlin.math.sin(dLng / 2)
        val c = 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
        return (r * c).roundToInt()
    }

    /**
     * Searches for locations matching [query] using Android's Geocoder (with OpenStreetMap Nominatim fallback).
     * When [userLat] and [userLng] are provided, search is prioritized around user's proximity
     * and results are tagged with distance and sorted by closest distance.
     * Zero API keys required.
     */
    suspend fun searchPlaces(
        query: String,
        context: Context? = null,
        userLat: Double? = null,
        userLng: Double? = null
    ): Result<List<GeocodedPlace>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@runCatching emptyList()

            var candidates: List<GeocodedPlace>? = null

            // 1. Try Android native Geocoder if available on device
            if (context != null && Geocoder.isPresent()) {
                try {
                    @Suppress("DEPRECATION")
                    val geocoder = Geocoder(context, Locale.getDefault())
                    val addresses = if (userLat != null && userLng != null) {
                        val delta = 0.5 // ~55 km radius around user
                        val lowerLat = (userLat - delta).coerceAtLeast(-90.0)
                        val lowerLng = (userLng - delta).coerceAtLeast(-180.0)
                        val upperLat = (userLat + delta).coerceAtMost(90.0)
                        val upperLng = (userLng + delta).coerceAtMost(180.0)
                        geocoder.getFromLocationName(trimmed, 8, lowerLat, lowerLng, upperLat, upperLng)
                    } else {
                        geocoder.getFromLocationName(trimmed, 8)
                    }

                    if (!addresses.isNullOrEmpty()) {
                        candidates = addresses.map { addr ->
                            val shortName = addr.featureName
                                ?: addr.locality
                                ?: addr.thoroughfare
                                ?: trimmed
                            val display = addr.getAddressLine(0) ?: shortName
                            GeocodedPlace(
                                displayName = display,
                                shortName = shortName,
                                lat = addr.latitude,
                                lng = addr.longitude
                            )
                        }
                    }
                } catch (_: Exception) {
                    // Fall back to Nominatim web service below
                }
            }

            // 2. Fallback: Free OpenStreetMap Nominatim geocoding API with viewbox proximity bias
            if (candidates.isNullOrEmpty()) {
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                val viewboxParam = if (userLat != null && userLng != null) {
                    val minLon = userLng - 0.75
                    val maxLon = userLng + 0.75
                    val minLat = userLat - 0.75
                    val maxLat = userLat + 0.75
                    "&viewbox=$minLon,$maxLat,$maxLon,$minLat&bounded=0"
                } else ""

                val urlString = "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=8&addressdetails=1$viewboxParam"
                val conn = URL(urlString).openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.setRequestProperty("User-Agent", "TripperWipper-Android-App/1.0 (motorcycle cockpit)")
                conn.connectTimeout = 8000
                conn.readTimeout = 8000

                val response = conn.inputStream.bufferedReader().use { it.readText() }
                candidates = parseNominatimJson(response)
            }

            val list = candidates ?: emptyList()
            if (userLat != null && userLng != null) {
                list.map { place ->
                    val dist = calculateDistanceMeters(userLat, userLng, place.lat, place.lng)
                    place.copy(distanceMeters = dist)
                }.sortedBy { it.distanceMeters ?: Int.MAX_VALUE }
            } else {
                list
            }
        }
    }

    /**
     * Parses Nominatim JSON array response into a list of [GeocodedPlace].
     */
    fun parseNominatimJson(jsonStr: String): List<GeocodedPlace> {
        val array = JSONArray(jsonStr)
        val list = mutableListOf<GeocodedPlace>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val displayName = obj.optString("display_name", "")
            val name = obj.optString("name", "")
            val short = if (name.isNotBlank()) name else displayName.split(",").firstOrNull()?.trim() ?: displayName
            val lat = obj.optDouble("lat", 0.0)
            val lon = obj.optDouble("lon", 0.0)
            if (lat != 0.0 || lon != 0.0) {
                list.add(GeocodedPlace(displayName = displayName, shortName = short, lat = lat, lng = lon))
            }
        }
        return list
    }

    /**
     * Queries free OpenStreetMap / OSRM public routing API (zero API key required).
     */
    suspend fun calculateRoute(
        startLat: Double,
        startLng: Double,
        destLat: Double,
        destLng: Double
    ): Result<NavigationRoute> = withContext(Dispatchers.IO) {
        runCatching {
            val urlString = "https://router.project-osrm.org/route/v1/driving/$startLng,$startLat;$destLng,$destLat?overview=full&geometries=geojson&steps=true"
            val connection = URL(urlString).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "TripperWipper-Android-App/1.0 (motorcycle cockpit)")
            connection.connectTimeout = 12000
            connection.readTimeout = 12000

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                val err = connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                throw IllegalStateException("OSRM server error ($responseCode): $err")
            }

            val response = connection.inputStream.bufferedReader().use { it.readText() }
            parseOsrmRouteJson(response)
        }
    }

    /**
     * Parses OSRM JSON response into a [NavigationRoute].
     */
    fun parseOsrmRouteJson(jsonStr: String): NavigationRoute {
        val json = JSONObject(jsonStr)
        val routes = json.getJSONArray("routes")
        if (routes.length() == 0) throw IllegalStateException("No route found")

        val route = routes.getJSONObject(0)
        // OSRM returns distance and duration as doubles (e.g. 12969.2)
        val distance = route.optDouble("distance", 0.0).roundToInt()
        val duration = route.optDouble("duration", 0.0).roundToInt()

        val geometry = route.getJSONObject("geometry")
        val coords = geometry.getJSONArray("coordinates")
        val points = mutableListOf<RoutePoint>()
        for (i in 0 until coords.length()) {
            val coord = coords.getJSONArray(i)
            points.add(RoutePoint(coord.getDouble(1), coord.getDouble(0)))
        }

        val legs = route.getJSONArray("legs")
        val stepsList = mutableListOf<RouteStep>()
        if (legs.length() > 0) {
            val steps = legs.getJSONObject(0).getJSONArray("steps")
            for (i in 0 until steps.length()) {
                val step = steps.getJSONObject(i)
                val stepDist = step.optDouble("distance", 0.0).roundToInt()
                val maneuver = step.getJSONObject("maneuver")
                val type = maneuver.optString("type")
                val modifier = maneuver.optString("modifier")
                val stepLoc = maneuver.getJSONArray("location")
                val locPoint = RoutePoint(stepLoc.getDouble(1), stepLoc.getDouble(0))
                val stepName = step.optString("name", "road")

                val (icon, instruction) = mapManeuver(type, modifier, stepName)
                stepsList.add(RouteStep(instruction, stepDist, icon, locPoint))
            }
        }

        return NavigationRoute(distance, duration, points, stepsList)
    }

    private fun mapManeuver(type: String, modifier: String, name: String): Pair<TripperIcon, String> {
        val cleanName = if (name.isBlank() || name == "road") "ahead" else name
        return when {
            type == "arrive" -> TripperIcon.DESTINATION to "Arrive at destination"
            type == "roundabout" -> TripperIcon.ROUNDABOUT_CW_BASE to "Enter roundabout"
            modifier.contains("left") && modifier.contains("sharp") -> TripperIcon.SHARP_LEFT to "Sharp left onto $cleanName"
            modifier.contains("right") && modifier.contains("sharp") -> TripperIcon.SHARP_RIGHT to "Sharp right onto $cleanName"
            modifier.contains("left") && modifier.contains("slight") -> TripperIcon.SLIGHT_LEFT to "Slight left onto $cleanName"
            modifier.contains("right") && modifier.contains("slight") -> TripperIcon.SLIGHT_RIGHT to "Slight right onto $cleanName"
            modifier.contains("left") -> TripperIcon.TURN_LEFT to "Turn left onto $cleanName"
            modifier.contains("right") -> TripperIcon.TURN_RIGHT to "Turn right onto $cleanName"
            modifier.contains("u-turn") -> TripperIcon.U_TURN_CW to "Make a U-turn"
            else -> TripperIcon.STRAIGHT to "Continue straight on $cleanName"
        }
    }
}
