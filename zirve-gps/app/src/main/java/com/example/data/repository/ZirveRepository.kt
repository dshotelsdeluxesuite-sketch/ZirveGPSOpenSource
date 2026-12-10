package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.local.TrackSessionDao
import com.example.data.local.TrackSessionEntity
import com.example.data.local.WaypointDao
import com.example.data.local.WaypointEntity
import com.example.data.local.ZirveDatabase
import com.example.data.model.SyncStatus
import com.example.data.model.WaypointCategory
import com.example.data.remote.CloudTrackSession
import com.example.data.remote.CloudWaypoint
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class SyncSummary(
    val uploadedCount: Int = 0,
    val pulledCount: Int = 0,
    val deletedCount: Int = 0,
    val lastSyncedAtMs: Long = System.currentTimeMillis()
)

class ZirveRepository(
    private val trackDao: TrackSessionDao,
    private val waypointDao: WaypointDao,
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        trackDao = ZirveDatabase.getInstance(context.applicationContext).trackSessionDao(),
        waypointDao = ZirveDatabase.getInstance(context.applicationContext).waypointDao(),
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val syncMutex = Mutex()

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Google hesabı ile giriş yapılmadan bulut eşitlemesi yapılamaz.")
    }

    fun observeTracks(userId: String): Flow<List<TrackSessionEntity>> =
        trackDao.observeTracks(userId)

    fun observeWaypoints(userId: String): Flow<List<WaypointEntity>> =
        waypointDao.observeWaypoints(userId)

    fun observePendingSyncCount(userId: String): Flow<Int> =
        combine(
            trackDao.observePendingTrackCount(userId),
            waypointDao.observePendingWaypointCount(userId)
        ) { tracks, waypoints -> tracks + waypoints }

    suspend fun saveTrackOffline(
        userId: String,
        title: String,
        startedAtMs: Long,
        endedAtMs: Long,
        distanceMeters: Double,
        maxSpeedKmh: Double,
        avgSpeedKmh: Double,
        minAltitudeM: Double,
        maxAltitudeM: Double,
        elevationGainM: Double,
        pointCount: Int,
        encodedPoints: String
    ): TrackSessionEntity {
        val cleanTitle = title.trim().ifBlank { "Rota" }.take(80)
        val safeEnded = maxOf(endedAtMs, startedAtMs)
        val safeMinAlt = minAltitudeM.coerceIn(-1000.0, 20000.0)
        val safeMaxAlt = maxOf(maxAltitudeM.coerceIn(-1000.0, 20000.0), safeMinAlt)
        val entity = TrackSessionEntity(
            id = "trk_${UUID.randomUUID().toString().replace("-", "")}",
            userId = userId,
            title = cleanTitle,
            startedAtMs = startedAtMs.coerceAtLeast(0L),
            endedAtMs = safeEnded,
            distanceMeters = distanceMeters.coerceIn(0.0, 10000000.0),
            maxSpeedKmh = maxSpeedKmh.coerceIn(0.0, 1500.0),
            avgSpeedKmh = avgSpeedKmh.coerceIn(0.0, 1500.0),
            minAltitudeM = safeMinAlt,
            maxAltitudeM = safeMaxAlt,
            elevationGainM = elevationGainM.coerceIn(0.0, 200000.0),
            pointCount = pointCount.coerceIn(0, 100000),
            encodedPoints = encodedPoints.take(50000),
            syncStatus = SyncStatus.PENDING.name,
            syncedOnce = false,
            deleted = false,
            updatedAtMs = System.currentTimeMillis()
        )
        trackDao.upsert(entity)
        return entity
    }

    suspend fun saveWaypointOffline(
        userId: String,
        name: String,
        category: WaypointCategory,
        latitude: Double,
        longitude: Double,
        altitudeM: Double,
        note: String?
    ): WaypointEntity {
        val cleanName = name.trim().ifBlank { category.labelTr }.take(80)
        val cleanNote = note?.trim()?.take(300)?.ifBlank { null }
        val now = System.currentTimeMillis()
        val entity = WaypointEntity(
            id = "wpt_${UUID.randomUUID().toString().replace("-", "")}",
            userId = userId,
            name = cleanName,
            category = category.name,
            latitude = latitude.coerceIn(-90.0, 90.0),
            longitude = longitude.coerceIn(-180.0, 180.0),
            altitudeM = altitudeM.coerceIn(-1000.0, 20000.0),
            note = cleanNote,
            createdAtMs = now,
            syncStatus = SyncStatus.PENDING.name,
            syncedOnce = false,
            deleted = false,
            updatedAtMs = now
        )
        waypointDao.upsert(entity)
        return entity
    }

    suspend fun deleteTrackOffline(userId: String, trackId: String) {
        val existing = trackDao.getById(trackId) ?: return
        if (!existing.syncedOnce) {
            trackDao.hardDelete(trackId)
        } else {
            trackDao.markDeleted(trackId, userId)
        }
    }

    suspend fun deleteWaypointOffline(userId: String, waypointId: String) {
        val existing = waypointDao.getById(waypointId) ?: return
        if (!existing.syncedOnce) {
            waypointDao.hardDelete(waypointId)
        } else {
            waypointDao.markDeleted(waypointId, userId)
        }
    }

    /**
     * Bidirectional offline-first sync:
     * 1. Push all local PENDING tracks & waypoints (create, partial update, or delete) to Firestore.
     * 2. Pull remote tracks & waypoints into local Room database without overwriting local PENDING edits.
     */
    suspend fun syncWithCloud(expectedUserId: String): Result<SyncSummary> = syncMutex.withLock {
        var activePath = "users/$expectedUserId"
        return try {
            val uid = requireUserId()
            check(uid == expectedUserId) { "Oturum değişti; eşitleme iptal edildi." }

            var uploaded = 0
            var deleted = 0

            // 1) Push pending tracks
            val pendingTracks = trackDao.getPendingTracks(uid)
            for (track in pendingTracks) {
                val docRef = db.collection("users").document(uid)
                    .collection("tracks").document(track.id)
                activePath = docRef.path
                if (track.deleted) {
                    if (track.syncedOnce) {
                        docRef.delete().await()
                    }
                    trackDao.hardDelete(track.id)
                    deleted++
                } else if (!track.syncedOnce) {
                    val createPayload = mapOf(
                        "userId" to uid,
                        "title" to track.title.take(80).ifBlank { "Rota" },
                        "startedAtMs" to track.startedAtMs.coerceAtLeast(0L),
                        "endedAtMs" to maxOf(track.endedAtMs, track.startedAtMs),
                        "distanceMeters" to track.distanceMeters.coerceIn(0.0, 10000000.0),
                        "maxSpeedKmh" to track.maxSpeedKmh.coerceIn(0.0, 1500.0),
                        "avgSpeedKmh" to track.avgSpeedKmh.coerceIn(0.0, 1500.0),
                        "minAltitudeM" to track.minAltitudeM.coerceIn(-1000.0, 20000.0),
                        "maxAltitudeM" to maxOf(track.maxAltitudeM.coerceIn(-1000.0, 20000.0), track.minAltitudeM.coerceIn(-1000.0, 20000.0)),
                        "elevationGainM" to track.elevationGainM.coerceIn(0.0, 200000.0),
                        "pointCount" to track.pointCount.coerceIn(0, 100000),
                        "encodedPoints" to track.encodedPoints.take(50000),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.set(createPayload).await()
                    trackDao.markSynced(track.id)
                    uploaded++
                } else {
                    val updatePayload = mapOf(
                        "title" to track.title.take(80).ifBlank { "Rota" },
                        "endedAtMs" to maxOf(track.endedAtMs, track.startedAtMs),
                        "distanceMeters" to track.distanceMeters.coerceIn(0.0, 10000000.0),
                        "maxSpeedKmh" to track.maxSpeedKmh.coerceIn(0.0, 1500.0),
                        "avgSpeedKmh" to track.avgSpeedKmh.coerceIn(0.0, 1500.0),
                        "minAltitudeM" to track.minAltitudeM.coerceIn(-1000.0, 20000.0),
                        "maxAltitudeM" to maxOf(track.maxAltitudeM.coerceIn(-1000.0, 20000.0), track.minAltitudeM.coerceIn(-1000.0, 20000.0)),
                        "elevationGainM" to track.elevationGainM.coerceIn(0.0, 200000.0),
                        "pointCount" to track.pointCount.coerceIn(0, 100000),
                        "encodedPoints" to track.encodedPoints.take(50000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updatePayload).await()
                    trackDao.markSynced(track.id)
                    uploaded++
                }
            }

            // 2) Push pending waypoints
            val pendingWaypoints = waypointDao.getPendingWaypoints(uid)
            for (wp in pendingWaypoints) {
                val docRef = db.collection("users").document(uid)
                    .collection("waypoints").document(wp.id)
                activePath = docRef.path
                if (wp.deleted) {
                    if (wp.syncedOnce) {
                        docRef.delete().await()
                    }
                    waypointDao.hardDelete(wp.id)
                    deleted++
                } else if (!wp.syncedOnce) {
                    val rawCreate: Map<String, Any?> = mapOf(
                        "userId" to uid,
                        "name" to wp.name.take(80).ifBlank { "Nokta" },
                        "category" to WaypointCategory.fromRaw(wp.category).name,
                        "latitude" to wp.latitude.coerceIn(-90.0, 90.0),
                        "longitude" to wp.longitude.coerceIn(-180.0, 180.0),
                        "altitudeM" to wp.altitudeM.coerceIn(-1000.0, 20000.0),
                        "note" to wp.note?.take(300)?.ifBlank { null },
                        "createdAtMs" to wp.createdAtMs.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    val createPayload = rawCreate.filterValues { it != null }
                    docRef.set(createPayload).await()
                    waypointDao.markSynced(wp.id)
                    uploaded++
                } else {
                    val rawUpdate: Map<String, Any?> = mapOf(
                        "name" to wp.name.take(80).ifBlank { "Nokta" },
                        "category" to WaypointCategory.fromRaw(wp.category).name,
                        "latitude" to wp.latitude.coerceIn(-90.0, 90.0),
                        "longitude" to wp.longitude.coerceIn(-180.0, 180.0),
                        "altitudeM" to wp.altitudeM.coerceIn(-1000.0, 20000.0),
                        "note" to wp.note?.take(300)?.ifBlank { null },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    val updatePayload = rawUpdate.filterValues { it != null }
                    docRef.update(updatePayload).await()
                    waypointDao.markSynced(wp.id)
                    uploaded++
                }
            }

            // 3) Pull remote tracks and waypoints into local Room cache
            var pulled = 0
            activePath = "users/$uid/tracks"
            val remoteTracksSnap = db.collection("users").document(uid)
                .collection("tracks")
                .get()
                .await()
            val remoteTracks = remoteTracksSnap.toObjects(
                CloudTrackSession::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            for (cloud in remoteTracks) {
                if (cloud.id.isBlank()) continue
                val local = trackDao.getById(cloud.id)
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name) {
                    val merged = TrackSessionEntity(
                        id = cloud.id,
                        userId = uid,
                        title = cloud.title.ifBlank { "Rota" },
                        startedAtMs = cloud.startedAtMs,
                        endedAtMs = cloud.endedAtMs,
                        distanceMeters = cloud.distanceMeters,
                        maxSpeedKmh = cloud.maxSpeedKmh,
                        avgSpeedKmh = cloud.avgSpeedKmh,
                        minAltitudeM = cloud.minAltitudeM,
                        maxAltitudeM = cloud.maxAltitudeM,
                        elevationGainM = cloud.elevationGainM,
                        pointCount = cloud.pointCount.toInt(),
                        encodedPoints = cloud.encodedPoints,
                        syncStatus = SyncStatus.SYNCED.name,
                        syncedOnce = true,
                        deleted = false,
                        updatedAtMs = cloud.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                    )
                    trackDao.upsert(merged)
                    if (local == null) pulled++
                }
            }

            activePath = "users/$uid/waypoints"
            val remoteWaypointsSnap = db.collection("users").document(uid)
                .collection("waypoints")
                .get()
                .await()
            val remoteWaypoints = remoteWaypointsSnap.toObjects(
                CloudWaypoint::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            for (cloud in remoteWaypoints) {
                if (cloud.id.isBlank()) continue
                val local = waypointDao.getById(cloud.id)
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name) {
                    val merged = WaypointEntity(
                        id = cloud.id,
                        userId = uid,
                        name = cloud.name.ifBlank { "Nokta" },
                        category = WaypointCategory.fromRaw(cloud.category).name,
                        latitude = cloud.latitude,
                        longitude = cloud.longitude,
                        altitudeM = cloud.altitudeM,
                        note = cloud.note,
                        createdAtMs = cloud.createdAtMs,
                        syncStatus = SyncStatus.SYNCED.name,
                        syncedOnce = true,
                        deleted = false,
                        updatedAtMs = cloud.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                    )
                    waypointDao.upsert(merged)
                    if (local == null) pulled++
                }
            }

            Result.success(
                SyncSummary(
                    uploadedCount = uploaded,
                    pulledCount = pulled,
                    deletedCount = deleted,
                    lastSyncedAtMs = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, activePath)
            Result.failure(e)
        }
    }
}
