package com.tripperwipper.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RideDao {
    @Insert
    suspend fun insertRide(ride: RideEntity): Long

    @Update
    suspend fun updateRide(ride: RideEntity)

    @Insert
    suspend fun insertPoint(point: RidePointEntity)

    @Query("DELETE FROM rides WHERE id = :rideId")
    suspend fun deleteRideById(rideId: Long)

    @Query("UPDATE rides SET groupName = :groupName WHERE id IN (:rideIds)")
    suspend fun updateRideGroup(rideIds: List<Long>, groupName: String?)

    @Query("SELECT * FROM rides WHERE isActive = 0 ORDER BY startTimeEpochMs DESC")
    fun observeCompletedRides(): Flow<List<RideEntity>>

    @Transaction
    @Query("SELECT * FROM rides WHERE id = :rideId LIMIT 1")
    fun observeRideWithPoints(rideId: Long): Flow<RideWithPoints?>

    @Transaction
    @Query("SELECT * FROM rides WHERE id = :rideId LIMIT 1")
    suspend fun getRideWithPoints(rideId: Long): RideWithPoints?

    @Query("SELECT * FROM ride_points WHERE rideId = :rideId ORDER BY timestampEpochMs ASC")
    suspend fun getPointsForRide(rideId: Long): List<RidePointEntity>

    @Query("SELECT * FROM rides WHERE isActive = 0 AND syncedToCloud = 0 ORDER BY startTimeEpochMs ASC")
    suspend fun getUnsyncedCompletedRides(): List<RideEntity>

    @Query("UPDATE rides SET syncedToCloud = 1, remoteId = :remoteId, userId = :userId WHERE id = :rideId")
    suspend fun markRideSynced(rideId: Long, remoteId: String, userId: String?)

    @Insert
    suspend fun insertFuelLog(log: FuelLogEntity): Long

    @Query("DELETE FROM fuel_logs WHERE id = :id")
    suspend fun deleteFuelLogById(id: Long)

    @Query("SELECT * FROM fuel_logs ORDER BY timestampEpochMs ASC, id ASC")
    fun observeFuelLogsChronological(): Flow<List<FuelLogEntity>>

    @Query("SELECT * FROM rides ORDER BY startTimeEpochMs ASC")
    suspend fun getAllRidesOnce(): List<RideEntity>

    @Query("SELECT * FROM ride_points ORDER BY timestampEpochMs ASC")
    suspend fun getAllPointsOnce(): List<RidePointEntity>

    @Query("SELECT * FROM fuel_logs ORDER BY timestampEpochMs ASC, id ASC")
    suspend fun getAllFuelLogsOnce(): List<FuelLogEntity>

    @Query("DELETE FROM rides")
    suspend fun clearAllRides()

    @Query("DELETE FROM fuel_logs")
    suspend fun clearAllFuelLogs()

    @Insert
    suspend fun insertPoints(points: List<RidePointEntity>)
}
