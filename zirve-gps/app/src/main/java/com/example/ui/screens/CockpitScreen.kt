package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.GeoMath
import com.example.data.model.UnitSystem
import com.example.data.sensors.TelemetryReading
import com.example.ui.RecordingState
import com.example.ui.components.CompassDialCanvas
import com.example.ui.components.ElevationSparklineCanvas
import com.example.ui.components.SpeedometerArcGauge
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CrimsonBeacon
import com.example.ui.theme.CrispSnow
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.GlacierCyan
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.PanelSlate
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SolarAmber
import java.util.Locale

@Composable
fun CockpitScreen(
    telemetry: TelemetryReading,
    recording: RecordingState,
    altitudeHistory: List<Double>,
    unitSystem: UnitSystem,
    onRequestLocationPermission: () -> Unit,
    onStartRecording: () -> Unit,
    onStopRecordingRequested: () -> Unit,
    onOpenWaypointDialog: () -> Unit,
    onToggleUnitSystem: () -> Unit,
    onOpenCalibrateDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Location permission banner if not granted
        if (!telemetry.hasPermission) {
            item(key = "permission_banner") {
                PermissionCard(
                    onRequestPermission = onRequestLocationPermission,
                    modifier = Modifier.widthIn(max = 640.dp)
                )
            }
        }

        // Active Recording Banner
        item(key = "recording_banner") {
            AnimatedVisibility(visible = recording.isRecording) {
                ActiveRecordingBanner(
                    recording = recording,
                    unitSystem = unitSystem,
                    modifier = Modifier.widthIn(max = 640.dp)
                )
            }
        }

        // Altitude Hero Instrument Card
        item(key = "altitude_hero") {
            AltitudeHeroCard(
                telemetry = telemetry,
                altitudeHistory = altitudeHistory,
                unitSystem = unitSystem,
                onToggleUnitSystem = onToggleUnitSystem,
                onOpenCalibrateDialog = onOpenCalibrateDialog,
                modifier = Modifier.widthIn(max = 640.dp)
            )
        }

        // Speedometer & Compass Dual Instrument Row
        item(key = "speed_compass_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InstrumentPanelCard(
                    modifier = Modifier.weight(1f)
                ) {
                    SpeedometerArcGauge(
                        speedKmh = telemetry.speedKmh,
                        unitSystem = unitSystem,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .padding(6.dp)
                    )
                }

                InstrumentPanelCard(
                    modifier = Modifier.weight(1f)
                ) {
                    CompassDialCanvas(
                        azimuthDegrees = telemetry.compassDegrees,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .padding(6.dp)
                    )
                }
            }
        }

        // Telemetry Detail Grid (Coords, Accuracy, Barometer, Climb)
        item(key = "telemetry_grid") {
            TelemetryMetricsGrid(
                telemetry = telemetry,
                recording = recording,
                unitSystem = unitSystem,
                modifier = Modifier.widthIn(max = 640.dp)
            )
        }

        // Primary Recording & Quick Waypoint Controls
        item(key = "controls") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (recording.isRecording) onStopRecordingRequested() else onStartRecording()
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (recording.isRecording) CrimsonBeacon else SolarAmber,
                        contentColor = if (recording.isRecording) CrispSnow else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag(if (recording.isRecording) "stop_recording_button" else "start_recording_button")
                ) {
                    Icon(
                        imageVector = if (recording.isRecording) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (recording.isRecording) R.string.action_stop_save_track
                            else R.string.action_start_track
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onOpenWaypointDialog,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("quick_waypoint_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddLocationAlt,
                        contentDescription = null,
                        tint = GlacierCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_mark_waypoint),
                        style = MaterialTheme.typography.titleSmall,
                        color = CrispSnow
                    )
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PermissionCard(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SolarAmber.copy(alpha = 0.12f),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, SolarAmber.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.GpsNotFixed,
                    contentDescription = null,
                    tint = SolarAmber
                )
                Text(
                    text = stringResource(R.string.permission_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = SolarAmber
                )
            }
            Text(
                text = stringResource(R.string.permission_body),
                style = MaterialTheme.typography.bodyMedium,
                color = CrispSnow
            )
            Button(
                onClick = onRequestPermission,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("grant_location_permission_button")
            ) {
                Text(
                    text = stringResource(R.string.permission_grant_btn),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ActiveRecordingBanner(
    recording: RecordingState,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CrimsonBeacon.copy(alpha = 0.14f),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CrimsonBeacon.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.FiberManualRecord,
                    contentDescription = null,
                    tint = CrimsonBeacon,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "KAYIT • ${GeoMath.formatDuration(recording.elapsedMs)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = CrispSnow
                )
            }
            Text(
                text = "${GeoMath.formatDistance(recording.distanceMeters, unitSystem)} • +${GeoMath.formatAltitude(recording.elevationGainM, unitSystem)}",
                style = MaterialTheme.typography.labelMedium,
                color = SolarAmber
            )
        }
    }
}

@Composable
private fun AltitudeHeroCard(
    telemetry: TelemetryReading,
    altitudeHistory: List<Double>,
    unitSystem: UnitSystem,
    onToggleUnitSystem: () -> Unit,
    onOpenCalibrateDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = PanelSlate,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, BorderSlate, RoundedCornerShape(24.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            GlacierCyan.copy(alpha = 0.10f),
                            Color.Transparent
                        )
                    )
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(GlacierCyan.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Terrain,
                            contentDescription = null,
                            tint = GlacierCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.label_altitude),
                            style = MaterialTheme.typography.labelMedium,
                            color = GlacierCyan
                        )
                        Text(
                            text = when {
                                telemetry.barometricAltitudeM != null -> stringResource(R.string.label_baro_sensor)
                                telemetry.hasGpsLock -> stringResource(R.string.label_gps_only)
                                else -> stringResource(R.string.label_gps_searching)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSteel
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        onClick = onToggleUnitSystem,
                        shape = RoundedCornerShape(10.dp),
                        color = ElevatedSlate,
                        modifier = Modifier.testTag("toggle_unit_button")
                    ) {
                        Text(
                            text = if (unitSystem == UnitSystem.METRIC) "m / km" else "ft / mil",
                            style = MaterialTheme.typography.labelMedium,
                            color = SolarAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }

                    IconButton(
                        onClick = onOpenCalibrateDialog,
                        modifier = Modifier.testTag("calibrate_barometer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = stringResource(R.string.action_calibrate_baro),
                            tint = GlacierCyan
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val altText = telemetry.effectiveAltitudeM?.let {
                        GeoMath.formatAltitudeValue(it, unitSystem)
                    } ?: "---"
                    Text(
                        text = altText,
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 52.sp),
                        color = CrispSnow
                    )
                    Text(
                        text = if (unitSystem == UnitSystem.METRIC) "m" else "ft",
                        style = MaterialTheme.typography.headlineSmall,
                        color = GlacierCyan,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = stringResource(R.string.label_vertical_speed),
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel
                    )
                    val vs = telemetry.verticalSpeedMps
                    val vsSign = if (vs > 0f) "+" else ""
                    Text(
                        text = String.format(Locale.US, "%s%.1f m/s", vsSign, vs),
                        style = MaterialTheme.typography.titleMedium,
                        color = when {
                            vs > 0.1f -> SignalEmerald
                            vs < -0.1f -> SolarAmber
                            else -> MutedSteel
                        }
                    )
                }
            }

            ElevationSparklineCanvas(
                altitudes = altitudeHistory,
                lineColor = GlacierCyan,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            )
        }
    }
}

@Composable
private fun TelemetryMetricsGrid(
    telemetry: TelemetryReading,
    recording: RecordingState,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Coordinates Strip
        InstrumentPanelCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(R.string.label_coordinates),
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel
                    )
                    val coordDisplay = if (telemetry.latitude != null && telemetry.longitude != null) {
                        "${GeoMath.formatCoordinate(telemetry.latitude, true)}  •  ${GeoMath.formatCoordinate(telemetry.longitude, false)}"
                    } else {
                        "Uydu konumu bekleniyor…"
                    }
                    Text(
                        text = coordDisplay,
                        style = MaterialTheme.typography.labelLarge,
                        color = CrispSnow
                    )
                    if (telemetry.latitude != null && telemetry.longitude != null) {
                        Text(
                            text = GeoMath.formatDecimalCoords(telemetry.latitude, telemetry.longitude),
                            style = MaterialTheme.typography.labelMedium,
                            color = GlacierCyan
                        )
                    }
                }
                Icon(
                    imageVector = if (telemetry.hasGpsLock) Icons.Filled.GpsFixed else Icons.Filled.GpsNotFixed,
                    contentDescription = null,
                    tint = if (telemetry.hasGpsLock) SignalEmerald else SolarAmber,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // 2x2 Secondary Telemetry Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricMiniTile(
                label = stringResource(R.string.label_accuracy),
                value = telemetry.accuracyM?.let { String.format(Locale.US, "±%.0f m", it) } ?: "--",
                accent = SignalEmerald,
                modifier = Modifier.weight(1f)
            )
            MetricMiniTile(
                label = stringResource(R.string.label_barometer),
                value = telemetry.pressureHpa?.let { String.format(Locale.US, "%.1f hPa", it) } ?: "Sensör Yok",
                accent = GlacierCyan,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricMiniTile(
                label = stringResource(R.string.label_max_speed),
                value = if (recording.isRecording) {
                    "${GeoMath.formatSpeedValue(recording.maxSpeedKmh, unitSystem)} ${if (unitSystem == UnitSystem.METRIC) "km/s" else "mil/s"}"
                } else {
                    "${GeoMath.formatSpeedValue(telemetry.speedKmh, unitSystem)} ${if (unitSystem == UnitSystem.METRIC) "km/s" else "mil/s"}"
                },
                accent = SolarAmber,
                modifier = Modifier.weight(1f)
            )
            MetricMiniTile(
                label = stringResource(R.string.label_elevation_gain),
                value = "+${GeoMath.formatAltitude(recording.elevationGainM, unitSystem)}",
                accent = GlacierCyan,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MetricMiniTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DeepSlate,
        modifier = modifier.border(1.dp, BorderSlate, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent
            )
        }
    }
}

@Composable
private fun InstrumentPanelCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PanelSlate,
        modifier = modifier.border(1.dp, BorderSlate, RoundedCornerShape(22.dp)),
        content = content
    )
}
