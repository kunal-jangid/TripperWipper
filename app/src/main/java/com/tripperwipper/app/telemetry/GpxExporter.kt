package com.tripperwipper.app.telemetry

import com.tripperwipper.app.data.RideWithPoints
import java.time.Instant

object GpxExporter {
    fun toGpxXml(rideWithPoints: RideWithPoints): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<gpx version="1.1" creator="TripperWipper Hunter 350" xmlns="http://www.topografix.com/GPX/1/1">""")
        sb.appendLine("  <trk>")
        sb.appendLine("    <name>Hunter 350 Ride #${rideWithPoints.ride.id}</name>")
        sb.appendLine("    <trkseg>")
        for (pt in rideWithPoints.points.sortedBy { it.timestampEpochMs }) {
            val isoTime = Instant.ofEpochMilli(pt.timestampEpochMs).toString()
            val speedMs = "%.2f".format(pt.speedKmh / 3.6f)
            sb.appendLine("""      <trkpt lat="${pt.lat}" lon="${pt.lng}">""")
            sb.appendLine("        <time>$isoTime</time>")
            sb.appendLine("        <extensions><speed>$speedMs</speed></extensions>")
            sb.appendLine("      </trkpt>")
        }
        sb.appendLine("    </trkseg>")
        sb.appendLine("  </trk>")
        sb.appendLine("</gpx>")
        return sb.toString()
    }
}
