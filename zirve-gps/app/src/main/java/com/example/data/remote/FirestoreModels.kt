package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudTrackSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val startedAtMs: Long = 0L,
    val endedAtMs: Long = 0L,
    val distanceMeters: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val avgSpeedKmh: Double = 0.0,
    val minAltitudeM: Double = 0.0,
    val maxAltitudeM: Double = 0.0,
    val elevationGainM: Double = 0.0,
    val pointCount: Long = 0L,
    val encodedPoints: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudWaypoint(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "CUSTOM",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val altitudeM: Double = 0.0,
    val note: String? = null,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
