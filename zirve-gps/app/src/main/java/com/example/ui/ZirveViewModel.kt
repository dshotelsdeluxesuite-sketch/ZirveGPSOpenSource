package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SettingsStore
import com.example.data.local.TrackSessionEntity
import com.example.data.local.WaypointEntity
import com.example.data.map.OfflineTileCache
import com.example.data.model.GeoMath
import com.example.data.model.GeoPointSample
import com.example.data.model.UnitSystem
import com.example.data.model.WaypointCategory
import com.example.data.repository.SyncSummary
import com.example.data.repository.ZirveRepository
import com.example.data.sensors.TelemetryEngine
import com.example.data.sensors.TelemetryReading
import com.example.data.sync.NetworkMonitor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface SyncUiState {
    data object Idle : SyncUiState
    data object Syncing : SyncUiState
    data class Synced(val summary: SyncSummary) : SyncUiState
    data class Error(val message: String) : SyncUiState
}

data class RecordingState(
    val isRecording: Boolean = false,
    val startedAtMs: Long = 0L,
    val elapsedMs: Long = 0L,
    val points: List<GeoPointSample> = emptyList(),
    val distanceMeters: Double = 0.0,
    val maxSpeedKmh: Float = 0f,
    val minAltitudeM: Double? = null,
    val maxAltitudeM: Double? = null,
    val elevationGainM: Double = 0.0
)

class ZirveViewModel(
    private val currentUserId: String,
    private val repository: ZirveRepository,
    private val telemetryEngine: TelemetryEngine,
    private val networkMonitor: NetworkMonitor,
    private val settingsStore: SettingsStore,
    val tileCache: OfflineTileCache
) : ViewModel() {

    val telemetry: StateFlow<TelemetryReading> = telemetryEngine.reading

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = networkMonitor.isCurrentlyOnline()
        )

    val tracks: StateFlow<List<TrackSessionEntity>> = repository.observeTracks(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val waypoints: StateFlow<List<WaypointEntity>> = repository.observeWaypoints(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val pendingSyncCount: StateFlow<Int> = repository.observePendingSyncCount(currentUserId)
        .catch { emit(0) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = 0
        )

    val unitSystem: StateFlow<UnitSystem> = settingsStore.unitSystemFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UnitSystem.METRIC)

    val qnhHpa: StateFlow<Float> = settingsStore.qnhHpaFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 1013.25f)

    val useTileLayer: StateFlow<Boolean> = settingsStore.useTileLayerFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    private val _recordingState = MutableStateFlow(RecordingState())
    val recordingState: StateFlow<RecordingState> = _recordingState.asStateFlow()

    private val _altitudeHistory = MutableStateFlow<List<Double>>(emptyList())
    val altitudeHistory: StateFlow<List<Double>> = _altitudeHistory.asStateFlow()

    private val _syncState = MutableStateFlow<SyncUiState>(SyncUiState.Idle)
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private var timerJob: Job? = null

    init {
        telemetryEngine.startSensors()

        // Keep QNH synced into TelemetryEngine
        viewModelScope.launch {
            settingsStore.qnhHpaFlow.collect { savedQnh ->
                telemetryEngine.setQnhPressure(savedQnh)
            }
        }

        // Observe live telemetry to populate altitude sparkline & active GPS track recording
        viewModelScope.launch {
            telemetryEngine.reading.collect { reading ->
                val alt = reading.effectiveAltitudeM
                if (alt != null) {
                    _altitudeHistory.update { list ->
                        if (list.lastOrNull() == alt) list else (list + alt).takeLast(48)
                    }
                }
                if (_recordingState.value.isRecording && reading.latitude != null && reading.longitude != null) {
                    appendRecordingPoint(
                        GeoPointSample(
                            latitude = reading.latitude,
                            longitude = reading.longitude,
                            altitudeM = alt ?: 0.0,
                            speedKmh = reading.speedKmh,
                            timestampMs = reading.lastFixEpochMs ?: System.currentTimeMillis()
                        )
                    )
                }
            }
        }

        // Automatic background synchronization whenever network connection becomes available
        viewModelScope.launch {
            networkMonitor.isOnlineFlow.collect { online ->
                if (online) {
                    syncNow(silent = true)
                }
            }
        }
    }

    fun onLocationPermissionGranted() {
        telemetryEngine.startLocationUpdates()
    }

    fun onLocationPermissionDenied() {
        telemetryEngine.onPermissionDenied()
    }

    fun toggleUnitSystem() {
        viewModelScope.launch {
            val next = if (unitSystem.value == UnitSystem.METRIC) UnitSystem.IMPERIAL else UnitSystem.METRIC
            settingsStore.setUnitSystem(next)
        }
    }

    fun toggleMapLayer() {
        viewModelScope.launch {
            settingsStore.setUseTileLayer(!useTileLayer.value)
        }
    }

    fun updateQnhPressure(hpa: Float) {
        viewModelScope.launch {
            settingsStore.setQnhHpa(hpa)
            telemetryEngine.setQnhPressure(hpa)
            _snackbarMessage.tryEmit("Barometre QNH ${String.format("%.1f", hpa)} hPa olarak ayarlandı.")
        }
    }

    fun calibrateBarometerFromGps() {
        val computed = telemetryEngine.calibrateQnhFromCurrentGps()
        if (computed != null) {
            viewModelScope.launch {
                settingsStore.setQnhHpa(computed)
                _snackbarMessage.tryEmit("GPS rakımı ile kalibre edildi (${String.format("%.1f", computed)} hPa).")
            }
        } else {
            _snackbarMessage.tryEmit("Kalibrasyon için GPS kilidi ve barometre sensörü gerekir.")
        }
    }

    fun startRecording() {
        if (_recordingState.value.isRecording) return
        val now = System.currentTimeMillis()
        val current = telemetry.value
        val initialPoints = if (current.latitude != null && current.longitude != null) {
            listOf(
                GeoPointSample(
                    latitude = current.latitude,
                    longitude = current.longitude,
                    altitudeM = current.effectiveAltitudeM ?: 0.0,
                    speedKmh = current.speedKmh,
                    timestampMs = now
                )
            )
        } else {
            emptyList()
        }
        val initialAlt = current.effectiveAltitudeM
        _recordingState.value = RecordingState(
            isRecording = true,
            startedAtMs = now,
            elapsedMs = 0L,
            points = initialPoints,
            distanceMeters = 0.0,
            maxSpeedKmh = current.speedKmh,
            minAltitudeM = initialAlt,
            maxAltitudeM = initialAlt,
            elevationGainM = 0.0
        )
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && _recordingState.value.isRecording) {
                delay(1000L)
                _recordingState.update { state ->
                    if (!state.isRecording) state
                    else state.copy(elapsedMs = System.currentTimeMillis() - state.startedAtMs)
                }
            }
        }
    }

    private fun appendRecordingPoint(sample: GeoPointSample) {
        _recordingState.update { state ->
            if (!state.isRecording) return@update state
            val last = state.points.lastOrNull()
            if (last != null) {
                val dist = GeoMath.distanceMeters(
                    last.latitude, last.longitude,
                    sample.latitude, sample.longitude
                )
                // Ignore GPS jitter under 2.5m unless it's been >15s
                val dt = sample.timestampMs - last.timestampMs
                if (dist < 2.5 && dt < 15000L) {
                    return@update state.copy(
                        maxSpeedKmh = maxOf(state.maxSpeedKmh, sample.speedKmh),
                        minAltitudeM = minOf(state.minAltitudeM ?: sample.altitudeM, sample.altitudeM),
                        maxAltitudeM = maxOf(state.maxAltitudeM ?: sample.altitudeM, sample.altitudeM)
                    )
                }
                val altDelta = sample.altitudeM - last.altitudeM
                val gain = if (altDelta > 1.5 && altDelta < 150.0) altDelta else 0.0
                state.copy(
                    points = state.points + sample,
                    distanceMeters = state.distanceMeters + dist,
                    maxSpeedKmh = maxOf(state.maxSpeedKmh, sample.speedKmh),
                    minAltitudeM = minOf(state.minAltitudeM ?: sample.altitudeM, sample.altitudeM),
                    maxAltitudeM = maxOf(state.maxAltitudeM ?: sample.altitudeM, sample.altitudeM),
                    elevationGainM = state.elevationGainM + gain
                )
            } else {
                state.copy(
                    points = listOf(sample),
                    maxSpeedKmh = maxOf(state.maxSpeedKmh, sample.speedKmh),
                    minAltitudeM = sample.altitudeM,
                    maxAltitudeM = sample.altitudeM
                )
            }
        }
    }

    fun stopAndSaveTrack(title: String) {
        val snapshot = _recordingState.value
        timerJob?.cancel()
        _recordingState.value = RecordingState()

        val endedAt = System.currentTimeMillis()
        val durationHours = ((endedAt - snapshot.startedAtMs).coerceAtLeast(1000L)) / 3600000.0
        val avgSpeedKmh = if (snapshot.distanceMeters > 0.0) {
            ((snapshot.distanceMeters / 1000.0) / durationHours).coerceIn(0.0, 1500.0)
        } else {
            0.0
        }
        val minAlt = snapshot.minAltitudeM ?: telemetry.value.effectiveAltitudeM ?: 0.0
        val maxAlt = snapshot.maxAltitudeM ?: telemetry.value.effectiveAltitudeM ?: minAlt
        val encoded = GeoMath.encodeTrackPoints(snapshot.points)

        viewModelScope.launch {
            repository.saveTrackOffline(
                userId = currentUserId,
                title = title,
                startedAtMs = snapshot.startedAtMs,
                endedAtMs = endedAt,
                distanceMeters = snapshot.distanceMeters,
                maxSpeedKmh = snapshot.maxSpeedKmh.toDouble(),
                avgSpeedKmh = avgSpeedKmh,
                minAltitudeM = minAlt,
                maxAltitudeM = maxOf(maxAlt, minAlt),
                elevationGainM = snapshot.elevationGainM,
                pointCount = snapshot.points.size,
                encodedPoints = encoded
            )
            if (isOnline.value) {
                _snackbarMessage.tryEmit("Rota yerel Room'a kaydedildi, bulutla eşitleniyor…")
                syncNow(silent = true)
            } else {
                _snackbarMessage.tryEmit("Rota çevrimdışı kaydedildi. İnternet gelince otomatik eşitlenecek.")
            }
        }
    }

    fun discardRecording() {
        timerJob?.cancel()
        _recordingState.value = RecordingState()
    }

    fun addWaypoint(
        name: String,
        category: WaypointCategory,
        note: String?,
        overrideLat: Double? = null,
        overrideLon: Double? = null
    ) {
        val t = telemetry.value
        val lat = overrideLat ?: t.latitude
        val lon = overrideLon ?: t.longitude
        if (lat == null || lon == null) {
            _snackbarMessage.tryEmit("Konum henüz alınamadı; GPS kilidi bekleniyor.")
            return
        }
        val alt = t.effectiveAltitudeM ?: 0.0
        viewModelScope.launch {
            repository.saveWaypointOffline(
                userId = currentUserId,
                name = name,
                category = category,
                latitude = lat,
                longitude = lon,
                altitudeM = alt,
                note = note
            )
            if (isOnline.value) {
                _snackbarMessage.tryEmit("İşaret noktası kaydedildi, bulutla eşitleniyor…")
                syncNow(silent = true)
            } else {
                _snackbarMessage.tryEmit("İşaret noktası çevrimdışı Room'a kaydedildi.")
            }
        }
    }

    fun deleteTrack(trackId: String) {
        viewModelScope.launch {
            repository.deleteTrackOffline(currentUserId, trackId)
            if (isOnline.value) {
                syncNow(silent = true)
            } else {
                _snackbarMessage.tryEmit("Rota yerelde silindi; çevrimiçi olunca buluttan da kaldırılacak.")
            }
        }
    }

    fun deleteWaypoint(waypointId: String) {
        viewModelScope.launch {
            repository.deleteWaypointOffline(currentUserId, waypointId)
            if (isOnline.value) {
                syncNow(silent = true)
            } else {
                _snackbarMessage.tryEmit("İşaret noktası yerelde silindi; çevrimiçi olunca buluttan da kaldırılacak.")
            }
        }
    }

    fun syncNow(silent: Boolean = false) {
        if (!isOnline.value) {
            if (!silent) {
                _snackbarMessage.tryEmit("İnternet yok — veriler yerel Room veritabanında güvende.")
            }
            return
        }
        if (_syncState.value is SyncUiState.Syncing) return

        viewModelScope.launch {
            _syncState.value = SyncUiState.Syncing
            val result = repository.syncWithCloud(currentUserId)
            result.onSuccess { summary ->
                _syncState.value = SyncUiState.Synced(summary)
                if (!silent) {
                    val total = summary.uploadedCount + summary.pulledCount + summary.deletedCount
                    val msg = if (total > 0) {
                        "Eşitleme tamamlandı (${summary.uploadedCount} gönderildi, ${summary.pulledCount} alındı)."
                    } else {
                        "Tüm veriler bulutla güncel."
                    }
                    _snackbarMessage.tryEmit(msg)
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Eşitleme sırasında hata oluştu."
                _syncState.value = SyncUiState.Error(msg)
                if (!silent) {
                    _snackbarMessage.tryEmit("Eşitleme hatası: $msg")
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        telemetryEngine.stopAll()
    }
}
