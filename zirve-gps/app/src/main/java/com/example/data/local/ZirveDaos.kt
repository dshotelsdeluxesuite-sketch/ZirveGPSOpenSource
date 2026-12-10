package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackSessionDao {
    @Query("SELECT * FROM track_sessions WHERE userId = :userId AND deleted = 0 ORDER BY startedAtMs DESC")
    fun observeTracks(userId: String): Flow<List<TrackSessionEntity>>

    @Query("SELECT * FROM track_sessions WHERE userId = :userId AND syncStatus = 'PENDING'")
    suspend fun getPendingTracks(userId: String): List<TrackSessionEntity>

    @Query("SELECT COUNT(*) FROM track_sessions WHERE userId = :userId AND syncStatus = 'PENDING'")
    fun observePendingTrackCount(userId: String): Flow<Int>

    @Query("SELECT * FROM track_sessions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TrackSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: TrackSessionEntity)

    @Query("UPDATE track_sessions SET syncStatus = 'SYNCED', syncedOnce = 1 WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("UPDATE track_sessions SET deleted = 1, syncStatus = 'PENDING', updatedAtMs = :nowMs WHERE id = :id AND userId = :userId")
    suspend fun markDeleted(id: String, userId: String, nowMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM track_sessions WHERE id = :id")
    suspend fun hardDelete(id: String)
}

@Dao
interface WaypointDao {
    @Query("SELECT * FROM waypoints WHERE userId = :userId AND deleted = 0 ORDER BY createdAtMs DESC")
    fun observeWaypoints(userId: String): Flow<List<WaypointEntity>>

    @Query("SELECT * FROM waypoints WHERE userId = :userId AND syncStatus = 'PENDING'")
    suspend fun getPendingWaypoints(userId: String): List<WaypointEntity>

    @Query("SELECT COUNT(*) FROM waypoints WHERE userId = :userId AND syncStatus = 'PENDING'")
    fun observePendingWaypointCount(userId: String): Flow<Int>

    @Query("SELECT * FROM waypoints WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WaypointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(waypoint: WaypointEntity)

    @Query("UPDATE waypoints SET syncStatus = 'SYNCED', syncedOnce = 1 WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("UPDATE waypoints SET deleted = 1, syncStatus = 'PENDING', updatedAtMs = :nowMs WHERE id = :id AND userId = :userId")
    suspend fun markDeleted(id: String, userId: String, nowMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM waypoints WHERE id = :id")
    suspend fun hardDelete(id: String)
}
