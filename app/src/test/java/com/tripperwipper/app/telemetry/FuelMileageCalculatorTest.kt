package com.tripperwipper.app.telemetry

import com.tripperwipper.app.data.FuelLogEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuelMileageCalculatorTest {

    @Test
    fun `first refuel is baseline setup with no mileage and subsequent refuels compute km per L and green or red status`() {
        val logs = listOf(
            // 1st entry: Initial Odometer & Refuel Setup at 1000.0 km
            FuelLogEntity(
                id = 1L,
                timestampEpochMs = 1_700_000_000_000L,
                timeZoneId = "Asia/Kolkata",
                odometerKm = 1000.0,
                fuelLiters = 10.0,
                pricePerLiter = 102.50,
                totalCost = 1025.0
            ),
            // 2nd entry: 1360.0 km (+360 km) with 10.0 L -> 36.0 km/L (Over Avg)
            FuelLogEntity(
                id = 2L,
                timestampEpochMs = 1_700_500_000_000L,
                timeZoneId = "Asia/Kolkata",
                odometerKm = 1360.0,
                fuelLiters = 10.0,
                pricePerLiter = 102.50,
                totalCost = 1025.0
            ),
            // 3rd entry: 1660.0 km (+300 km) with 10.0 L -> 30.0 km/L (Under Avg)
            FuelLogEntity(
                id = 3L,
                timestampEpochMs = 1_701_000_000_000L,
                timeZoneId = "Asia/Kolkata",
                odometerKm = 1660.0,
                fuelLiters = 10.0,
                pricePerLiter = 103.00,
                totalCost = 1030.0
            )
        )

        val summary = FuelMileageCalculator.compute(logs)

        assertEquals(3, summary.entriesNewestFirst.size)
        // Average of 36.0 and 30.0 is 33.0 km/L
        assertNotNull(summary.averageKmPerLiter)
        assertEquals(33.0, summary.averageKmPerLiter!!, 0.01)
        assertEquals(30.0, summary.lastKmPerLiter!!, 0.01)
        assertFalse(summary.lastIsAboveOrEqualAverage!!)
        assertEquals(30.0, summary.totalFuelLiters, 0.01)
        assertEquals(3080.0, summary.totalCost, 0.01)
        assertEquals(1660.0, summary.latestOdometerKm!!, 0.01)

        // Check chronological entries (reversed from newestFirst)
        val chronological = summary.entriesNewestFirst.reversed()

        // 1st entry: Baseline
        val first = chronological[0]
        assertTrue(first.isBaseline)
        assertNull(first.mileageKmPerLiter)
        assertNull(first.isAboveOrEqualAverage)

        // 2nd entry: 36.0 km/L >= 33.0 avg -> Green (true)
        val second = chronological[1]
        assertFalse(second.isBaseline)
        assertEquals(360.0, second.distanceDeltaKm!!, 0.01)
        assertEquals(36.0, second.mileageKmPerLiter!!, 0.01)
        assertEquals(true, second.isAboveOrEqualAverage)

        // 3rd entry: 30.0 km/L < 33.0 avg -> Red (false)
        val third = chronological[2]
        assertFalse(third.isBaseline)
        assertEquals(300.0, third.distanceDeltaKm!!, 0.01)
        assertEquals(30.0, third.mileageKmPerLiter!!, 0.01)
        assertEquals(false, third.isAboveOrEqualAverage)

        // Check CSV export
        val csv = FuelMileageCalculator.toCsv(summary)
        assertTrue(csv.contains("Entry_No,Date,Time,TimeZone,Odometer_km,Distance_Delta_km,Fuel_L,Price_Per_L,Total_Cost,Mileage_km_per_L,Status_Vs_Average"))
        assertTrue(csv.contains("1000.0,0.0,10.00,102.50,1025.00,BASELINE,INITIAL_SETUP"))
        assertTrue(csv.contains("1360.0,360.0,10.00,102.50,1025.00,36.00,OVER_AVERAGE"))
        assertTrue(csv.contains("1660.0,300.0,10.00,103.00,1030.00,30.00,UNDER_AVERAGE"))
    }
}
