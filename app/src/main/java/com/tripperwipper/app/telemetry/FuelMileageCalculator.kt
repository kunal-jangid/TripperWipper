package com.tripperwipper.app.telemetry

import com.tripperwipper.app.data.FuelLogEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ComputedFuelEntry(
    val entity: FuelLogEntity,
    val chronologicalIndex: Int,
    val isBaseline: Boolean,
    val distanceDeltaKm: Double?,
    val mileageKmPerLiter: Double?,
    val isAboveOrEqualAverage: Boolean?
)

data class FuelTrackerSummary(
    val entriesNewestFirst: List<ComputedFuelEntry> = emptyList(),
    val averageKmPerLiter: Double? = null,
    val lastKmPerLiter: Double? = null,
    val lastIsAboveOrEqualAverage: Boolean? = null,
    val totalFuelLiters: Double = 0.0,
    val totalCost: Double = 0.0,
    val latestOdometerKm: Double? = null
)

object FuelMileageCalculator {

    fun calculateTotalCost(fuelLiters: Double, pricePerLiter: Double): Double {
        if (fuelLiters <= 0.0 || pricePerLiter < 0.0) return 0.0
        return fuelLiters * pricePerLiter
    }

    /**
     * Evaluates a list of [FuelLogEntity] records in chronological order:
     * - The first entry (`index == 0`) is the initial baseline setup (`isBaseline = true`, `mileageKmPerLiter = null`).
     * - Subsequent entries (`index >= 1`) compute `distanceDeltaKm = currentOdo - prevOdo` and
     *   `mileageKmPerLiter = distanceDeltaKm / currentFuelLiters`.
     * - Each subsequent entry is marked `isAboveOrEqualAverage = true` (Green) if its mileage is `>= averageKmPerLiter`,
     *   or `false` (Red) if `< averageKmPerLiter`.
     */
    fun compute(logs: List<FuelLogEntity>): FuelTrackerSummary {
        if (logs.isEmpty()) return FuelTrackerSummary()

        val sortedAsc = logs.sortedWith(
            compareBy<FuelLogEntity> { it.timestampEpochMs }.thenBy { it.id }
        )

        data class RawStep(
            val entity: FuelLogEntity,
            val index: Int,
            val isBaseline: Boolean,
            val distanceDeltaKm: Double?,
            val mileageKmPerLiter: Double?
        )

        val rawSteps = sortedAsc.mapIndexed { index, current ->
            if (index == 0) {
                RawStep(
                    entity = current,
                    index = 0,
                    isBaseline = true,
                    distanceDeltaKm = null,
                    mileageKmPerLiter = null
                )
            } else {
                val prev = sortedAsc[index - 1]
                val deltaKm = (current.odometerKm - prev.odometerKm).coerceAtLeast(0.0)
                val kmPerL = if (deltaKm > 0.0 && current.fuelLiters > 0.0) {
                    deltaKm / current.fuelLiters
                } else {
                    null
                }
                RawStep(
                    entity = current,
                    index = index,
                    isBaseline = false,
                    distanceDeltaKm = deltaKm,
                    mileageKmPerLiter = kmPerL
                )
            }
        }

        val validMileages = rawSteps.mapNotNull { it.mileageKmPerLiter }
        val avgKmPerL = if (validMileages.isNotEmpty()) {
            validMileages.average()
        } else {
            null
        }

        val computedAsc = rawSteps.map { step ->
            val isOverAvg = if (step.mileageKmPerLiter != null && avgKmPerL != null) {
                step.mileageKmPerLiter >= avgKmPerL
            } else {
                null
            }
            ComputedFuelEntry(
                entity = step.entity,
                chronologicalIndex = step.index,
                isBaseline = step.isBaseline,
                distanceDeltaKm = step.distanceDeltaKm,
                mileageKmPerLiter = step.mileageKmPerLiter,
                isAboveOrEqualAverage = isOverAvg
            )
        }

        val lastWithMileage = computedAsc.lastOrNull { !it.isBaseline && it.mileageKmPerLiter != null }

        return FuelTrackerSummary(
            entriesNewestFirst = computedAsc.reversed(),
            averageKmPerLiter = avgKmPerL,
            lastKmPerLiter = lastWithMileage?.mileageKmPerLiter,
            lastIsAboveOrEqualAverage = lastWithMileage?.isAboveOrEqualAverage,
            totalFuelLiters = sortedAsc.sumOf { it.fuelLiters },
            totalCost = sortedAsc.sumOf { it.totalCost },
            latestOdometerKm = sortedAsc.last().odometerKm
        )
    }

    fun toCsv(summary: FuelTrackerSummary): String {
        val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
        val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)

        val sb = StringBuilder()
        sb.appendLine(
            "Entry_No,Date,Time,TimeZone,Odometer_km,Distance_Delta_km,Fuel_L,Price_Per_L,Total_Cost,Mileage_km_per_L,Status_Vs_Average"
        )

        val chronological = summary.entriesNewestFirst.sortedBy { it.chronologicalIndex }
        for (item in chronological) {
            val zone = runCatching { ZoneId.of(item.entity.timeZoneId) }.getOrDefault(ZoneId.systemDefault())
            val zdt = Instant.ofEpochMilli(item.entity.timestampEpochMs).atZone(zone)
            val dateStr = dateFormatter.format(zdt)
            val timeStr = timeFormatter.format(zdt)
            val odoStr = String.format(Locale.US, "%.1f", item.entity.odometerKm)
            val deltaStr = item.distanceDeltaKm?.let { String.format(Locale.US, "%.1f", it) } ?: "0.0"
            val fuelStr = String.format(Locale.US, "%.2f", item.entity.fuelLiters)
            val priceStr = String.format(Locale.US, "%.2f", item.entity.pricePerLiter)
            val costStr = String.format(Locale.US, "%.2f", item.entity.totalCost)
            val mileageStr = if (item.isBaseline || item.mileageKmPerLiter == null) {
                "BASELINE"
            } else {
                String.format(Locale.US, "%.2f", item.mileageKmPerLiter)
            }
            val statusStr = when {
                item.isBaseline -> "INITIAL_SETUP"
                item.isAboveOrEqualAverage == true -> "OVER_AVERAGE"
                item.isAboveOrEqualAverage == false -> "UNDER_AVERAGE"
                else -> "N/A"
            }

            sb.appendLine(
                "${item.chronologicalIndex + 1},$dateStr,$timeStr,${zone.id},$odoStr,$deltaStr,$fuelStr,$priceStr,$costStr,$mileageStr,$statusStr"
            )
        }
        return sb.toString()
    }
}
