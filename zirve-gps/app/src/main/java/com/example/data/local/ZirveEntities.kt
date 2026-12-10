package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.SyncStatus
import com.example.data.model.WaypointCategory

@Entity(
    tableName = "track_sessions",
    indices = [Index(value = ["userId", "startedAtMs"])]
)
data class TrackSessionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val distanceMeters: Double,
    val maxSpeedKmh: Double,
    val avgSpeedKmh: Double,
    val minAltitudeM: Double,
    val maxAltitudeM: Double,
    val elevationGainM: Double,
    val pointCount: Int,
    val encodedPoints: String,
    val syncStatus: String = SyncStatus.PENDING.name,
    val syncedOnce: Boolean = false,
    val deleted: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "waypoints",
    indices = [Index(value = ["userId", "createdAtMs"])]
)
data class WaypointEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val category: String = WaypointCategory.CUSTOM.name,
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double,
    val note: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING.name,
    val syncedOnce: Boolean = false,
    val deleted: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)
