package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.TrackSessionEntity
import com.example.data.local.WaypointEntity
import com.example.data.model.GeoMath
import com.example.data.model.SyncStatus
import com.example.data.model.UnitSystem
import com.example.data.model.WaypointCategory
import com.example.data.sensors.TelemetryReading
import com.example.ui.SyncUiState
import com.example.ui.components.ElevationSparklineCanvas
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CrispSnow
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.GlacierCyan
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.PanelSlate
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SolarAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VaultScreen(
    userEmail: String?,
    tracks: List<TrackSessionEntity>,
    waypoints: List<WaypointEntity>,
    telemetry: TelemetryReading,
    unitSystem: UnitSystem,
    isOnline: Boolean,
    pendingSyncCount: Int,
    syncState: SyncUiState,
    onSyncNow: () -> Unit,
    onDeleteTrack: (String) -> Unit,
    onDeleteWaypoint: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var inspectedTrack by remember { mutableStateOf<TrackSessionEntity?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Offline Room & Cloud Sync Status Card
        item(key = "sync_header_card") {
            SyncVaultStatusCard(
                userEmail = userEmail,
                trackCount = tracks.size,
                waypointCount = waypoints.size,
                isOnline = isOnline,
                pendingSyncCount = pendingSyncCount,
                syncState = syncState,
                onSyncNow = onSyncNow,
                onSignOut = onSignOut,
                modifier = Modifier.widthIn(max = 640.dp)
            )
        }

        // Segmented Switcher: Tracks / Waypoints
        item(key = "vault_segmented") {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
            ) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.testTag("vault_tracks_tab")
                ) {
                    Text("${stringResource(R.string.tab_tracks)} (${tracks.size})")
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.testTag("vault_waypoints_tab")
                ) {
                    Text("${stringResource(R.string.tab_waypoints)} (${waypoints.size})")
                }
            }
        }

        if (selectedTab == 0) {
            if (tracks.isEmpty()) {
                item(key = "empty_tracks") {
                    VaultEmptyState(
                        icon = Icons.Filled.Route,
                        title = stringResource(R.string.empty_tracks_title),
                        description = stringResource(R.string.empty_tracks_desc),
                        modifier = Modifier.widthIn(max = 640.dp)
                    )
                }
            } else {
                items(tracks, key = { it.id }) { track ->
                    TrackCard(
                        track = track,
                        unitSystem = unitSystem,
                        onClick = { inspectedTrack = track },
                        onDelete = { onDeleteTrack(track.id) },
                        modifier = Modifier.widthIn(max = 640.dp)
                    )
                }
            }
        } else {
            if (waypoints.isEmpty()) {
                item(key = "empty_waypoints") {
                    VaultEmptyState(
                        icon = Icons.Filled.Place,
                        title = stringResource(R.string.empty_waypoints_title),
                        description = stringResource(R.string.empty_waypoints_desc),
                        modifier = Modifier.widthIn(max = 640.dp)
                    )
                }
            } else {
                items(waypoints, key = { it.id }) { wp ->
                    WaypointCard(
                        waypoint = wp,
                        telemetry = telemetry,
                        unitSystem = unitSystem,
                        onDelete = { onDeleteWaypoint(wp.id) },
                        modifier = Modifier.widthIn(max = 640.dp)
                    )
                }
            }
        }

        item(key = "vault_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    inspectedTrack?.let { track ->
        TrackDetailDialog(
            track = track,
            unitSystem = unitSystem,
            onDelete = {
                onDeleteTrack(track.id)
                inspectedTrack = null
            },
            onDismiss = { inspectedTrack = null }
        )
    }
}

@Composable
private fun SyncVaultStatusCard(
    userEmail: String?,
    trackCount: Int,
    waypointCount: Int,
    isOnline: Boolean,
    pendingSyncCount: Int,
    syncState: SyncUiState,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSyncing = syncState is SyncUiState.Syncing
    val statusAccent = when {
        !isOnline -> SolarAmber
        pendingSyncCount > 0 -> SolarAmber
        else -> SignalEmerald
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PanelSlate,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, BorderSlate, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(statusAccent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isOnline) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                            contentDescription = null,
                            tint = statusAccent
                        )
                    }
                    Column {
                        Text(
                            text = if (isOnline) "Room + Bulut Eşitleme Aktif" else "Çevrimdışı Room Modu",
                            style = MaterialTheme.typography.titleMedium,
                            color = CrispSnow
                        )
                        Text(
                            text = userEmail ?: "Yerel Oturum",
                            style = MaterialTheme.typography.labelMedium,
                            color = MutedSteel
                        )
                    }
                }

                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = stringResource(R.string.action_sign_out),
                        tint = MutedSteel
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VaultStatChip(
                    label = "YEREL KAYIT",
                    value = "${trackCount + waypointCount}",
                    accent = GlacierCyan,
                    modifier = Modifier.weight(1f)
                )
                VaultStatChip(
                    label = "BEKLEYEN",
                    value = "$pendingSyncCount",
                    accent = if (pendingSyncCount > 0) SolarAmber else SignalEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            if (syncState is SyncUiState.Error) {
                Text(
                    text = syncState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = onSyncNow,
                enabled = !isSyncing,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isOnline) GlacierCyan else ElevatedSlate,
                    contentColor = if (isOnline) MidnightSlate else CrispSnow
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("manual_sync_button")
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MidnightSlate
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.status_syncing), fontWeight = FontWeight.Bold)
                } else {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_sync_now), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun VaultStatChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = DeepSlate,
        modifier = modifier.border(1.dp, BorderSlate, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MutedSteel)
            Text(text = value, style = MaterialTheme.typography.titleMedium, color = accent)
        }
    }
}

@Composable
private fun TrackCard(
    track: TrackSessionEntity,
    unitSystem: UnitSystem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val points = remember(track.encodedPoints) { GeoMath.decodeTrackPoints(track.encodedPoints) }
    val altitudes = remember(points) { points.map { it.altitudeM } }
    val dateLabel = remember(track.startedAtMs) {
        SimpleDateFormat("dd MMM yyyy • HH:mm", Locale("tr", "TR")).format(Date(track.startedAtMs))
    }
    val synced = SyncStatus.fromRaw(track.syncStatus) == SyncStatus.SYNCED

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = PanelSlate,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, BorderSlate, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = CrispSnow
                    )
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel
                    )
                }

                SyncItemBadge(synced = synced)

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MutedSteel
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TrackMetricColumn("MESAFE", GeoMath.formatDistance(track.distanceMeters, unitSystem), SolarAmber)
                TrackMetricColumn("MAKS RAKIM", GeoMath.formatAltitude(track.maxAltitudeM, unitSystem), GlacierCyan)
                TrackMetricColumn(
                    "MAKS HIZ",
                    "${GeoMath.formatSpeedValue(track.maxSpeedKmh.toFloat(), unitSystem)} ${if (unitSystem == UnitSystem.METRIC) "km/s" else "mil/s"}",
                    CrispSnow
                )
                TrackMetricColumn("SÜRE", GeoMath.formatDuration(track.endedAtMs - track.startedAtMs), MutedSteel)
            }

            if (altitudes.size >= 2) {
                ElevationSparklineCanvas(
                    altitudes = altitudes,
                    lineColor = GlacierCyan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                )
            }
        }
    }
}

@Composable
private fun TrackMetricColumn(label: String, value: String, color: Color) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MutedSteel)
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Composable
private fun WaypointCard(
    waypoint: WaypointEntity,
    telemetry: TelemetryReading,
    unitSystem: UnitSystem,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val category = WaypointCategory.fromRaw(waypoint.category)
    val synced = SyncStatus.fromRaw(waypoint.syncStatus) == SyncStatus.SYNCED
    val distanceLabel = if (telemetry.latitude != null && telemetry.longitude != null) {
        val d = GeoMath.distanceMeters(telemetry.latitude, telemetry.longitude, waypoint.latitude, waypoint.longitude)
        " • ${GeoMath.formatDistance(d, unitSystem)} uzakta"
    } else ""

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PanelSlate,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, BorderSlate, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = category.labelTr.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = SolarAmber
                    )
                    Text(
                        text = waypoint.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = CrispSnow
                    )
                }
                SyncItemBadge(synced = synced)
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MutedSteel
                    )
                }
            }

            Text(
                text = "${GeoMath.formatAltitude(waypoint.altitudeM, unitSystem)}$distanceLabel",
                style = MaterialTheme.typography.labelMedium,
                color = GlacierCyan
            )
            Text(
                text = GeoMath.formatDecimalCoords(waypoint.latitude, waypoint.longitude),
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel
            )
            if (!waypoint.note.isNullOrBlank()) {
                Text(
                    text = waypoint.note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CrispSnow.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun SyncItemBadge(synced: Boolean) {
    val color = if (synced) SignalEmerald else SolarAmber
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (synced) Icons.Filled.CloudDone else Icons.Filled.CloudUpload,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = stringResource(if (synced) R.string.badge_cloud_synced else R.string.badge_local_pending),
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}

@Composable
private fun VaultEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = DeepSlate,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, BorderSlate, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(GlacierCyan.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = GlacierCyan,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = CrispSnow)
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSteel
            )
        }
    }
}

@Composable
private fun TrackDetailDialog(
    track: TrackSessionEntity,
    unitSystem: UnitSystem,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val points = remember(track.encodedPoints) { GeoMath.decodeTrackPoints(track.encodedPoints) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelSlate,
        shape = RoundedCornerShape(24.dp),
        title = { Text(track.title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Offline Mini Topo Route Preview Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MidnightSlate)
                        .border(1.dp, BorderSlate, RoundedCornerShape(16.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                        if (points.size >= 2) {
                            val minLat = points.minOf { it.latitude }
                            val maxLat = points.maxOf { it.latitude }
                            val minLon = points.minOf { it.longitude }
                            val maxLon = points.maxOf { it.longitude }
                            val latSpan = (maxLat - minLat).coerceAtLeast(0.0001)
                            val lonSpan = (maxLon - minLon).coerceAtLeast(0.0001)

                            val path = Path()
                            points.forEachIndexed { idx, p ->
                                val x = ((p.longitude - minLon) / lonSpan).toFloat() * size.width
                                val y = (1f - ((p.latitude - minLat) / latSpan).toFloat()) * size.height
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = SolarAmber,
                                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            val first = points.first()
                            val last = points.last()
                            val startOffset = Offset(
                                ((first.longitude - minLon) / lonSpan).toFloat() * size.width,
                                (1f - ((first.latitude - minLat) / latSpan).toFloat()) * size.height
                            )
                            val endOffset = Offset(
                                ((last.longitude - minLon) / lonSpan).toFloat() * size.width,
                                (1f - ((last.latitude - minLat) / latSpan).toFloat()) * size.height
                            )
                            drawCircle(color = SignalEmerald, radius = 5.dp.toPx(), center = startOffset)
                            drawCircle(color = GlacierCyan, radius = 5.dp.toPx(), center = endOffset)
                        }
                    }
                    if (points.size < 2) {
                        Text(
                            text = "Çizim için yeterli GPS noktası yok (${track.pointCount} nokta)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MutedSteel,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                Text(
                    text = "Mesafe: ${GeoMath.formatDistance(track.distanceMeters, unitSystem)}\n" +
                        "Tırmanış: +${GeoMath.formatAltitude(track.elevationGainM, unitSystem)}\n" +
                        "Rakım Aralığı: ${GeoMath.formatAltitude(track.minAltitudeM, unitSystem)} – ${GeoMath.formatAltitude(track.maxAltitudeM, unitSystem)}\n" +
                        "Maks Hız: ${GeoMath.formatSpeedValue(track.maxSpeedKmh.toFloat(), unitSystem)} ${if (unitSystem == UnitSystem.METRIC) "km/s" else "mil/s"}\n" +
                        "Süre: ${GeoMath.formatDuration(track.endedAtMs - track.startedAtMs)} • ${track.pointCount} GPS noktası",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CrispSnow
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDelete,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.action_delete))
            }
        }
    )
}
