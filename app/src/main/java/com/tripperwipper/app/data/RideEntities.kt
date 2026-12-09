package com.tripperwipper.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.tripperwipper.app.telemetry.SpeedBracket

@Entity(tableName = "rides")
data class RideEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTimeEpochMs: Long,
    val endTimeEpochMs: Long?,
    val totalDistanceMeters: Double,
    val totalElapsedMs: Long,
    val totalMovingMs: Long,
    val avgMovingSpeedKmh: Float,
    val topSpeedKmh: Float,
    val startLat: Double,
    val startLng: Double,
    val endLat: Double,
    val endLng: Double,
    val isActive: Boolean,
    val groupName: String? = null,
    val syncedToCloud: Boolean = false,
    val remoteId: String? = null,
    val userId: String? = null
)

typealias RideSession = RideEntity

@Entity(
    tableName = "ride_points",
    foreignKeys = [
        ForeignKey(
            entity = RideEntity::class,
            parentColumns = ["id"],
            childColumns = ["rideId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("rideId"), Index("timestampEpochMs")]
)
data class RidePointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rideId: Long,
    val timestampEpochMs: Long,
    val lat: Double,
    val lng: Double,
    val speedKmh: Float,
    val bearingDeg: Float,
    val accuracyMeters: Float,
    val speedBracket: SpeedBracket
)

data class RideWithPoints(
    @Embedded val ride: RideEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "rideId"
    )
    val points: List<RidePointEntity>
)

@Entity(tableName = "fuel_logs")
data class FuelLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampEpochMs: Long,
    val timeZoneId: String,
    val odometerKm: Double,
    val fuelLiters: Double,
    val pricePerLiter: Double,
    val totalCost: Double,
    val syncedToCloud: Boolean = false,
    val remoteId: String? = null,
    val userId: String? = null
)
