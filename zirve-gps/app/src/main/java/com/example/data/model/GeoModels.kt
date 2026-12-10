package com.example.data.model

import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoPointSample(
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double,
    val speedKmh: Float = 0f,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class WaypointCategory(val labelTr: String) {
    SUMMIT("Zirve"),
    CAMP("Kamp"),
    WATER("Su Kaynağı"),
    PARKING("Park / Araç"),
    CUSTOM("Özel Nokta");

    companion object {
        fun fromRaw(raw: String?): WaypointCategory {
            return entries.firstOrNull { it.name == raw } ?: CUSTOM
        }
    }
}

enum class SyncStatus {
    PENDING,
    SYNCED;

    companion object {
        fun fromRaw(raw: String?): SyncStatus {
            return entries.firstOrNull { it.name == raw } ?: PENDING
        }
    }
}

enum class UnitSystem {
    METRIC,
    IMPERIAL
}

object GeoMath {
    private const val EARTH_RADIUS_M = 6371000.0

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_M * c
    }

    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLon)
        val brng = Math.toDegrees(atan2(y, x))
        return ((brng + 360.0) % 360.0).toFloat()
    }

    fun cardinalDirectionTr(degrees: Float): String {
        val normalized = ((degrees % 360f) + 360f) % 360f
        return when {
            normalized >= 337.5f || normalized < 22.5f -> "K"
            normalized < 67.5f -> "KD"
            normalized < 112.5f -> "D"
            normalized < 157.5f -> "GD"
            normalized < 202.5f -> "G"
            normalized < 247.5f -> "GB"
            normalized < 292.5f -> "B"
            else -> "KB"
        }
    }

    fun formatCoordinate(value: Double, isLat: Boolean): String {
        val hemi = if (isLat) {
            if (value >= 0) "K" else "G"
        } else {
            if (value >= 0) "D" else "B"
        }
        val absVal = abs(value)
        val deg = absVal.toInt()
        val minFull = (absVal - deg) * 60.0
        val min = minFull.toInt()
        val sec = (minFull - min) * 60.0
        return String.format(Locale.US, "%d°%02d'%04.1f\" %s", deg, min, sec, hemi)
    }

    fun formatDecimalCoords(lat: Double, lon: Double): String {
        return String.format(Locale.US, "%.5f, %.5f", lat, lon)
    }

    fun formatAltitude(meters: Double, unit: UnitSystem): String {
        return if (unit == UnitSystem.METRIC) {
            String.format(Locale.US, "%.0f m", meters)
        } else {
            String.format(Locale.US, "%.0f ft", meters * 3.28084)
        }
    }

    fun formatAltitudeValue(meters: Double, unit: UnitSystem): String {
        return if (unit == UnitSystem.METRIC) {
            String.format(Locale.US, "%.0f", meters)
        } else {
            String.format(Locale.US, "%.0f", meters * 3.28084)
        }
    }

    fun formatSpeedValue(kmh: Float, unit: UnitSystem): String {
        val value = if (unit == UnitSystem.METRIC) kmh else kmh * 0.621371f
        return if (value < 10f) {
            String.format(Locale.US, "%.1f", value)
        } else {
            String.format(Locale.US, "%.0f", value)
        }
    }

    fun formatDistance(meters: Double, unit: UnitSystem): String {
        return if (unit == UnitSystem.METRIC) {
            if (meters < 1000.0) {
                String.format(Locale.US, "%.0f m", meters)
            } else {
                String.format(Locale.US, "%.2f km", meters / 1000.0)
            }
        } else {
            val miles = meters / 1609.344
            if (miles < 0.2) {
                String.format(Locale.US, "%.0f ft", meters * 3.28084)
            } else {
                String.format(Locale.US, "%.2f mil", miles)
            }
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600
        val minutes = (totalSec % 3600) / 60
        val seconds = totalSec % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /**
     * Compact bounded encoder for GPS track samples: "lat,lon,alt;lat,lon,alt"
     * Downsamples smoothly if needed to stay strictly under Firestore's 50,000 char bound.
     */
    fun encodeTrackPoints(points: List<GeoPointSample>, maxPoints: Int = 800): String {
        if (points.isEmpty()) return ""
        val sampled = if (points.size <= maxPoints) {
            points
        } else {
            val step = (points.size - 1).toDouble() / (maxPoints - 1).toDouble()
            List(maxPoints) { idx ->
                points[(idx * step).toInt().coerceIn(0, points.lastIndex)]
            }
        }
        val sb = StringBuilder(sampled.size * 24)
        for ((index, p) in sampled.withIndex()) {
            val token = String.format(
                Locale.US,
                "%.5f,%.5f,%.1f",
                p.latitude,
                p.longitude,
                p.altitudeM
            )
            if (sb.length + token.length + 1 > 48000) break
            if (index > 0) sb.append(';')
            sb.append(token)
        }
        return sb.toString()
    }

    fun decodeTrackPoints(encoded: String): List<GeoPointSample> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split(';').mapNotNull { entry ->
            val parts = entry.split(',')
            if (parts.size >= 3) {
                val lat = parts[0].toDoubleOrNull()
                val lon = parts[1].toDoubleOrNull()
                val alt = parts[2].toDoubleOrNull()
                if (lat != null && lon != null && alt != null) {
                    GeoPointSample(lat, lon, alt)
                } else {
                    null
                }
            } else {
                null
            }
        }
    }
}
