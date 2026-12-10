package com.example.data.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.math.pow

data class TelemetryReading(
    val hasPermission: Boolean = false,
    val hasGpsLock: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val gpsAltitudeM: Double? = null,
    val barometricAltitudeM: Double? = null,
    val effectiveAltitudeM: Double? = null,
    val pressureHpa: Float? = null,
    val hasBarometer: Boolean = false,
    val speedKmh: Float = 0f,
    val verticalSpeedMps: Float = 0f,
    val accuracyM: Float? = null,
    val gpsBearingDegrees: Float? = null,
    val compassDegrees: Float = 0f,
    val lastFixEpochMs: Long? = null,
    val providerName: String = ""
)

class TelemetryEngine(context: Context) {
    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)

    private val _reading = MutableStateFlow(
        TelemetryReading(
            hasBarometer = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE) != null
        )
    )
    val reading: StateFlow<TelemetryReading> = _reading.asStateFlow()

    private var qnhPressureHpa: Float = SensorManager.PRESSURE_STANDARD_ATMOSPHERE
    private var isLocationStarted = false
    private var isSensorsStarted = false

    private var prevAltForClimb: Double? = null
    private var prevAltTimeMs: Long? = null

    private val gravity = FloatArray(3)
    private val geomagnetic = FloatArray(3)
    private var hasGravity = false
    private var hasGeomagnetic = false
    private var smoothedCompassDeg = 0f

    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_PRESSURE -> {
                    val pressure = event.values[0]
                    if (pressure in 250f..1150f) {
                        val baroAlt = SensorManager.getAltitude(qnhPressureHpa, pressure).toDouble()
                        updateVerticalSpeed(baroAlt, System.currentTimeMillis())
                        _reading.update { current ->
                            current.copy(
                                pressureHpa = pressure,
                                barometricAltitudeM = baroAlt,
                                effectiveAltitudeM = baroAlt
                            )
                        }
                    }
                }
                Sensor.TYPE_ROTATION_VECTOR -> {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)
                    val rawDeg = ((Math.toDegrees(orientationAngles[0].toDouble()) + 360.0) % 360.0).toFloat()
                    updateCompass(rawDeg)
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    System.arraycopy(event.values, 0, gravity, 0, 3)
                    hasGravity = true
                    computeFallbackCompass()
                }
                Sensor.TYPE_MAGNETIC_FIELD -> {
                    System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                    hasGeomagnetic = true
                    computeFallbackCompass()
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun computeFallbackCompass() {
        if (!hasGravity || !hasGeomagnetic) return
        if (SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)) {
            SensorManager.getOrientation(rotationMatrix, orientationAngles)
            val rawDeg = ((Math.toDegrees(orientationAngles[0].toDouble()) + 360.0) % 360.0).toFloat()
            updateCompass(rawDeg)
        }
    }

    private fun updateCompass(rawDeg: Float) {
        var delta = rawDeg - smoothedCompassDeg
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        smoothedCompassDeg = (smoothedCompassDeg + delta * 0.18f + 360f) % 360f
        _reading.update { it.copy(compassDegrees = smoothedCompassDeg) }
    }

    private fun updateVerticalSpeed(newAltM: Double, nowMs: Long) {
        val lastAlt = prevAltForClimb
        val lastTime = prevAltTimeMs
        if (lastAlt != null && lastTime != null) {
            val dtSec = (nowMs - lastTime) / 1000.0
            if (dtSec >= 1.2) {
                val vs = ((newAltM - lastAlt) / dtSec).toFloat().coerceIn(-60f, 60f)
                val dampedVs = if (abs(vs) < 0.08f) 0f else vs
                prevAltForClimb = newAltM
                prevAltTimeMs = nowMs
                _reading.update { it.copy(verticalSpeedMps = dampedVs) }
            }
        } else {
            prevAltForClimb = newAltM
            prevAltTimeMs = nowMs
        }
    }

    private val fusedLocationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            handleLocation(location)
        }
    }

    private val directGpsListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleLocation(location)
        }

        @Deprecated("Deprecated in Android API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    private fun handleLocation(location: Location) {
        val nowMs = System.currentTimeMillis()
        val speedKmh = if (location.hasSpeed()) {
            val kmh = location.speed * 3.6f
            if (kmh < 0.6f) 0f else kmh
        } else {
            0f
        }
        val gpsAlt = if (location.hasAltitude()) location.altitude else null
        val currentState = _reading.value
        val effectiveAlt = currentState.barometricAltitudeM ?: gpsAlt
        if (currentState.barometricAltitudeM == null && gpsAlt != null) {
            updateVerticalSpeed(gpsAlt, nowMs)
        }
        _reading.update { current ->
            current.copy(
                hasPermission = true,
                hasGpsLock = true,
                latitude = location.latitude,
                longitude = location.longitude,
                gpsAltitudeM = gpsAlt ?: current.gpsAltitudeM,
                effectiveAltitudeM = current.barometricAltitudeM ?: gpsAlt ?: current.effectiveAltitudeM,
                speedKmh = speedKmh,
                accuracyM = if (location.hasAccuracy()) location.accuracy else current.accuracyM,
                gpsBearingDegrees = if (location.hasBearing() && speedKmh > 2f) location.bearing else current.gpsBearingDegrees,
                lastFixEpochMs = nowMs,
                providerName = location.provider ?: "gps"
            )
        }
    }

    fun setQnhPressure(hpa: Float) {
        qnhPressureHpa = hpa.coerceIn(900f, 1080f)
        val currentPressure = _reading.value.pressureHpa ?: return
        val baroAlt = SensorManager.getAltitude(qnhPressureHpa, currentPressure).toDouble()
        _reading.update { it.copy(barometricAltitudeM = baroAlt, effectiveAltitudeM = baroAlt) }
    }

    fun calibrateQnhFromCurrentGps(): Float? {
        val current = _reading.value
        val pressure = current.pressureHpa ?: return null
        val gpsAlt = current.gpsAltitudeM ?: return null
        val factor = (1.0 - gpsAlt / 44330.0).coerceIn(0.2, 1.5)
        val computedQnh = (pressure / factor.pow(5.255)).toFloat().coerceIn(900f, 1080f)
        setQnhPressure(computedQnh)
        return computedQnh
    }

    fun startSensors() {
        if (isSensorsStarted) return
        isSensorsStarted = true

        sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)?.let {
            sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
        }

        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotationSensor != null) {
            sensorManager.registerListener(sensorListener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
            }
            sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let {
                sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startLocationUpdates() {
        _reading.update { it.copy(hasPermission = true) }
        if (isLocationStarted) return
        isLocationStarted = true

        try {
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
                .setMinUpdateIntervalMillis(500L)
                .setWaitForAccurateLocation(false)
                .build()
            fusedClient.requestLocationUpdates(request, fusedLocationCallback, Looper.getMainLooper())
            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null && !_reading.value.hasGpsLock) {
                    handleLocation(loc)
                }
            }
        } catch (_: Exception) {
            // Fall through to direct hardware GPS provider
        }

        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    0f,
                    directGpsListener,
                    Looper.getMainLooper()
                )
                locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { last ->
                    if (!_reading.value.hasGpsLock) handleLocation(last)
                }
            }
        } catch (_: Exception) {
            // Ignore if GPS hardware unavailable
        }
    }

    fun onPermissionDenied() {
        _reading.update { it.copy(hasPermission = false) }
    }

    fun stopAll() {
        if (isSensorsStarted) {
            sensorManager.unregisterListener(sensorListener)
            isSensorsStarted = false
        }
        if (isLocationStarted) {
            try {
                fusedClient.removeLocationUpdates(fusedLocationCallback)
            } catch (_: Exception) {
            }
            try {
                locationManager.removeUpdates(directGpsListener)
            } catch (_: Exception) {
            }
            isLocationStarted = false
        }
    }
}
