package com.tripperwipper.app.routing

import com.tripperwipper.app.protocol.NavState
import com.tripperwipper.app.protocol.TripperIcon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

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

object FreeRoutingEngine {

    /**
     * Queries free OpenStreetMap / OSRM public routing API (zero API key required).
     */
    suspend fun calculateRoute(
        startLat: Double,
        startLng: Double,
        destLat: Double,
        destLng: Double
    ): Result<NavigationRoute> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        runCatching {
            val urlString = "https://router.project-osrm.org/route/v1/driving/$startLng,$startLat;$destLng,$destLat?overview=full&geometries=geojson&steps=true"
            val connection = URL(urlString).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 10000
            connection.readTimeout = 10000

            val response = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(response)
            val routes = json.getJSONArray("routes")
            if (routes.length() == 0) throw IllegalStateException("No route found")

            val route = routes.getJSONObject(0)
            val distance = route.getInt("distance")
            val duration = route.getInt("duration")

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
                    val stepDist = step.getInt("distance")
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

            NavigationRoute(distance, duration, points, stepsList)
        }
    }

    private fun mapManeuver(type: String, modifier: String, name: String): Pair<TripperIcon, String> {
        return when {
            type == "arrive" -> TripperIcon.DESTINATION to "Arrive at destination"
            type == "roundabout" -> TripperIcon.ROUNDABOUT_CW_BASE to "Enter roundabout"
            modifier.contains("left") && modifier.contains("sharp") -> TripperIcon.SHARP_LEFT to "Sharp left onto $name"
            modifier.contains("right") && modifier.contains("sharp") -> TripperIcon.SHARP_RIGHT to "Sharp right onto $name"
            modifier.contains("left") && modifier.contains("slight") -> TripperIcon.SLIGHT_LEFT to "Slight left onto $name"
            modifier.contains("right") && modifier.contains("slight") -> TripperIcon.SLIGHT_RIGHT to "Slight right onto $name"
            modifier.contains("left") -> TripperIcon.TURN_LEFT to "Turn left onto $name"
            modifier.contains("right") -> TripperIcon.TURN_RIGHT to "Turn right onto $name"
            modifier.contains("u-turn") -> TripperIcon.U_TURN_CW to "Make a U-turn"
            else -> TripperIcon.STRAIGHT to "Continue straight on $name"
        }
    }
}
