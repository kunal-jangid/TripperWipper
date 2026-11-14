package com.tripperwipper.app.data

/**
 * Supabase-ready cloud synchronization contract for offline-first Room ride sessions.
 * Local rides are persisted with `syncedToCloud = false` and can be batch-uploaded
 * to a Supabase Postgres backend (`rides` and `ride_points` tables) when connectivity is available.
 */
interface RideSyncRepository {
    /**
     * Queries all completed local rides where `syncedToCloud == false` and pushes them
     * to the remote cloud store, marking each synced row with its `remoteId` and `userId`.
     *
     * @return Number of rides synced in this batch.
     */
    suspend fun syncPendingRides(userId: String? = null): Result<Int>

    /**
     * Pushes a single completed [RideWithPoints] session to the cloud backend.
     *
     * @return The remote UUID / primary key assigned by Supabase Postgres.
     */
    suspend fun pushRide(rideWithPoints: RideWithPoints, userId: String? = null): Result<String>
}

/**
 * Default offline-first stub implementation of [RideSyncRepository].
 * Keeps all rides safely stored in local Room (`syncedToCloud = false`) until a
 * Supabase client implementation is wired in.
 */
class OfflineFirstRideSyncRepository(
    private val rideDao: RideDao
) : RideSyncRepository {

    override suspend fun syncPendingRides(userId: String?): Result<Int> = runCatching {
        val pending = rideDao.getUnsyncedCompletedRides()
        // Offline-first no-op stub: retains unsynced rides locally until Supabase endpoint is configured.
        0.coerceAtMost(pending.size)
    }

    override suspend fun pushRide(rideWithPoints: RideWithPoints, userId: String?): Result<String> =
        Result.failure(UnsupportedOperationException("Supabase cloud sync is not yet configured"))
}
