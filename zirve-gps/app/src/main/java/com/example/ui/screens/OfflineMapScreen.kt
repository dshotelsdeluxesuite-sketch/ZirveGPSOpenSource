package com.example.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.TrackSessionEntity
import com.example.data.local.WaypointEntity
import com.example.data.map.OfflineTileCache
import com.example.data.model.GeoMath
import com.example.data.model.GeoPointSample
import com.example.data.model.UnitSystem
import com.example.data.model.WaypointCategory
import com.example.data.sensors.TelemetryReading
import com.example.ui.RecordingState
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
import com.example.ui.theme.SummitCoral
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

private const val TILE_SIZE_PX = 256.0
private const val DEFAULT_CENTER_LAT = 39.9334 // Ankara default before GPS lock
private const val DEFAULT_CENTER_LON = 32.8597

@Composable
fun OfflineMapScreen(
    telemetry: TelemetryReading,
    recording: RecordingState,
    savedTracks: List<TrackSessionEntity>,
    waypoints: List<WaypointEntity>,
    unitSystem: UnitSystem,
    isOnline: Boolean,
    useTileLayer: Boolean,
    tileCache: OfflineTileCache,
    onToggleMapLayer: () -> Unit,
    onRequestAddWaypoint: (Double, Double) -> Unit,
    onDeleteWaypoint: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val tileVersion by tileCache.tileVersion.collectAsStateWithLifecycle()

    var centerLat by remember { mutableDoubleStateOf(telemetry.latitude ?: DEFAULT_CENTER_LAT) }
    var centerLon by remember { mutableDoubleStateOf(telemetry.longitude ?: DEFAULT_CENTER_LON) }
    var zoomLevel by remember { mutableFloatStateOf(14.5f) }
    var followUser by remember { mutableStateOf(true) }
    var selectedWaypoint by remember { mutableStateOf<WaypointEntity?>(null) }

    // Keep camera locked to live GPS while followUser is active
    LaunchedEffect(telemetry.latitude, telemetry.longitude, followUser) {
        if (followUser && telemetry.latitude != null && telemetry.longitude != null) {
            centerLat = telemetry.latitude
            centerLon = telemetry.longitude
        }
    }

    val decodedSavedTracks = remember(savedTracks) {
        savedTracks.take(12).map { track -> GeoMath.decodeTrackPoints(track.encodedPoints) }
    }

    // Subtle dark tactical tint for cached OSM tiles so they match our Alpine instrument palette
    val darkTileFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -0.78f, 0f, 0f, 0f, 225f,
                    0f, -0.76f, 0f, 0f, 232f,
                    0f, 0f, -0.70f, 0f, 240f,
                    0f, 0f, 0f, 0.85f, 0f
                )
            )
        )
    }

    val labelPaint = remember {
        Paint().apply {
            color = android.graphics.Color.argb(235, 241, 245, 249)
            textSize = 30f
            isAntiAlias = true
            isFakeBoldText = true
        }
    }

    val gridPaint = remember {
        Paint().apply {
            color = android.graphics.Color.argb(150, 148, 163, 184)
            textSize = 24f
            isAntiAlias = true
        }
    }

    var lastCanvasWidth by remember { mutableFloatStateOf(1f) }
    var lastCanvasHeight by remember { mutableFloatStateOf(1f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MidnightSlate)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (pan != Offset.Zero) {
                            followUser = false
                            val worldSize = TILE_SIZE_PX * 2.0.pow(zoomLevel.toDouble())
                            val curX = lonToWorldX(centerLon, worldSize) - pan.x
                            val curY = latToWorldY(centerLat, worldSize) - pan.y
                            centerLon = worldXToLon(curX, worldSize)
                            centerLat = worldYToLat(curY, worldSize).coerceIn(-85.0, 85.0)
                        }
                        if (zoom != 1f) {
                            val zoomDelta = (ln(zoom.toDouble()) / ln(2.0)).toFloat()
                            zoomLevel = (zoomLevel + zoomDelta).coerceIn(4.0f, 19.0f)
                        }
                    }
                }
                .pointerInput(waypoints, centerLat, centerLon, zoomLevel) {
                    detectTapGestures { tapOffset ->
                        val worldSize = TILE_SIZE_PX * 2.0.pow(zoomLevel.toDouble())
                        val cX = lonToWorldX(centerLon, worldSize)
                        val cY = latToWorldY(centerLat, worldSize)
                        val hit = waypoints.minByOrNull { wp ->
                            val sx = (lonToWorldX(wp.longitude, worldSize) - cX + lastCanvasWidth / 2f).toFloat()
                            val sy = (latToWorldY(wp.latitude, worldSize) - cY + lastCanvasHeight / 2f).toFloat()
                            hypot((tapOffset.x - sx).toDouble(), (tapOffset.y - sy).toDouble())
                        }
                        if (hit != null) {
                            val sx = (lonToWorldX(hit.longitude, worldSize) - cX + lastCanvasWidth / 2f).toFloat()
                            val sy = (latToWorldY(hit.latitude, worldSize) - cY + lastCanvasHeight / 2f).toFloat()
                            val d = hypot((tapOffset.x - sx).toDouble(), (tapOffset.y - sy).toDouble())
                            selectedWaypoint = if (d <= 64.0) hit else null
                        } else {
                            selectedWaypoint = null
                        }
                    }
                }
        ) {
            // Read tileVersion to trigger redraw when offline tiles finish caching
            @Suppress("UNUSED_VARIABLE")
            val redrawTrigger = tileVersion
            lastCanvasWidth = size.width
            lastCanvasHeight = size.height

            val worldSize = TILE_SIZE_PX * 2.0.pow(zoomLevel.toDouble())
            val centerWorldX = lonToWorldX(centerLon, worldSize)
            val centerWorldY = latToWorldY(centerLat, worldSize)

            fun project(lat: Double, lon: Double): Offset {
                val x = (lonToWorldX(lon, worldSize) - centerWorldX + size.width / 2.0).toFloat()
                val y = (latToWorldY(lat, worldSize) - centerWorldY + size.height / 2.0).toFloat()
                return Offset(x, y)
            }

            // 1) Base background fill
            drawRect(color = DeepSlate)

            // 2) Optional Cached Offline Tiles Layer (works offline for cached regions)
            if (useTileLayer) {
                val tileZoom = floor(zoomLevel).toInt().coerceIn(3, 18)
                val tileScale = 2.0.pow((zoomLevel - tileZoom).toDouble())
                val drawnTilePx = (TILE_SIZE_PX * tileScale).toFloat()
                val tileWorldSize = TILE_SIZE_PX * 2.0.pow(tileZoom.toDouble())
                val centerTileX = lonToWorldX(centerLon, tileWorldSize) / TILE_SIZE_PX
                val centerTileY = latToWorldY(centerLat, tileWorldSize) / TILE_SIZE_PX

                val halfTilesX = (size.width / drawnTilePx / 2f).toInt() + 2
                val halfTilesY = (size.height / drawnTilePx / 2f).toInt() + 2
                val baseTileX = floor(centerTileX).toInt()
                val baseTileY = floor(centerTileY).toInt()

                for (tx in (baseTileX - halfTilesX)..(baseTileX + halfTilesX)) {
                    for (ty in (baseTileY - halfTilesY)..(baseTileY + halfTilesY)) {
                        val bmp = tileCache.getCachedTile(
                            zoom = tileZoom,
                            tileX = tx,
                            tileY = ty,
                            allowNetworkDownload = isOnline,
                            scope = scope
                        )
                        if (bmp != null) {
                            val left = (size.width / 2f + (tx - centerTileX) * drawnTilePx).toInt()
                            val top = (size.height / 2f + (ty - centerTileY) * drawnTilePx).toInt()
                            val tileSz = drawnTilePx.toInt() + 1
                            drawImage(
                                image = bmp.asImageBitmap(),
                                dstOffset = IntOffset(left, top),
                                dstSize = IntSize(tileSz, tileSz),
                                colorFilter = darkTileFilter
                            )
                        }
                    }
                }
            }

            // 3) Procedural Tactical Topographic Contour Rings & Lat/Lon Coordinate Grid (100% Offline)
            val gridStepPx = 96.dp.toPx()
            val offsetX = (-(centerWorldX % gridStepPx)).toFloat()
            val offsetY = (-(centerWorldY % gridStepPx)).toFloat()

            var gx = offsetX
            while (gx < size.width + gridStepPx) {
                drawLine(
                    color = BorderSlate.copy(alpha = if (useTileLayer) 0.25f else 0.48f),
                    start = Offset(gx, 0f),
                    end = Offset(gx, size.height),
                    strokeWidth = 1.dp.toPx()
                )
                gx += gridStepPx
            }
            var gy = offsetY
            while (gy < size.height + gridStepPx) {
                drawLine(
                    color = BorderSlate.copy(alpha = if (useTileLayer) 0.25f else 0.48f),
                    start = Offset(0f, gy),
                    end = Offset(size.width, gy),
                    strokeWidth = 1.dp.toPx()
                )
                gy += gridStepPx
            }

            // Subtle offline topo range rings around map center when in Tactical Vector mode
            if (!useTileLayer) {
                val mid = Offset(size.width / 2f, size.height / 2f)
                val ringSteps = listOf(80.dp.toPx(), 160.dp.toPx(), 240.dp.toPx(), 320.dp.toPx())
                ringSteps.forEachIndexed { idx, r ->
                    drawCircle(
                        color = GlacierCyan.copy(alpha = if (idx % 2 == 0) 0.14f else 0.08f),
                        radius = r,
                        center = mid,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
                // Crosshair reticle
                drawLine(
                    color = GlacierCyan.copy(alpha = 0.22f),
                    start = Offset(mid.x - 14.dp.toPx(), mid.y),
                    end = Offset(mid.x + 14.dp.toPx(), mid.y),
                    strokeWidth = 1.2.dp.toPx()
                )
                drawLine(
                    color = GlacierCyan.copy(alpha = 0.22f),
                    start = Offset(mid.x, mid.y - 14.dp.toPx()),
                    end = Offset(mid.x, mid.y + 14.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx()
                )
            }

            // 4) Draw Saved Offline Tracks
            decodedSavedTracks.forEach { pts ->
                if (pts.size >= 2) {
                    val path = Path()
                    pts.forEachIndexed { idx, pt ->
                        val p = project(pt.latitude, pt.longitude)
                        if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                    }
                    drawPath(
                        path = path,
                        color = GlacierCyan.copy(alpha = 0.55f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 5) Draw Active Live Recording Track (Altitude Color-Coded Polyline)
            if (recording.points.size >= 2) {
                val minAlt = recording.minAltitudeM ?: 0.0
                val maxAlt = recording.maxAltitudeM ?: (minAlt + 1.0)
                val altSpan = (maxAlt - minAlt).coerceAtLeast(1.0)

                for (i in 0 until recording.points.lastIndex) {
                    val p1 = recording.points[i]
                    val p2 = recording.points[i + 1]
                    val o1 = project(p1.latitude, p1.longitude)
                    val o2 = project(p2.latitude, p2.longitude)
                    val ratio = ((p2.altitudeM - minAlt) / altSpan).toFloat().coerceIn(0f, 1f)
                    val segColor = lerpColor(GlacierCyan, SolarAmber, ratio)
                    drawLine(
                        color = segColor,
                        start = o1,
                        end = o2,
                        strokeWidth = 5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // 6) Draw Saved Offline Waypoints
            waypoints.forEach { wp ->
                val pos = project(wp.latitude, wp.longitude)
                val cat = WaypointCategory.fromRaw(wp.category)
                val pinColor = waypointColor(cat)
                val isSelected = selectedWaypoint?.id == wp.id

                if (isSelected) {
                    drawCircle(
                        color = pinColor.copy(alpha = 0.28f),
                        radius = 20.dp.toPx(),
                        center = pos
                    )
                }
                drawCircle(
                    color = MidnightSlate,
                    radius = 10.dp.toPx(),
                    center = pos
                )
                drawCircle(
                    color = pinColor,
                    radius = 7.dp.toPx(),
                    center = pos
                )
                drawContext.canvas.nativeCanvas.drawText(
                    wp.name.take(18),
                    pos.x + 14.dp.toPx(),
                    pos.y + 5.dp.toPx(),
                    labelPaint
                )
            }

            // 7) Draw Current GPS User Position + Heading Cone + Accuracy Ring
            if (telemetry.latitude != null && telemetry.longitude != null) {
                val userPos = project(telemetry.latitude, telemetry.longitude)
                val metersPerPixel = metersPerPixelAt(telemetry.latitude, zoomLevel)
                val accRadiusPx = ((telemetry.accuracyM ?: 10f) / metersPerPixel)
                    .toFloat()
                    .coerceIn(14.dp.toPx(), 120.dp.toPx())

                // Accuracy halo
                drawCircle(
                    color = GlacierCyan.copy(alpha = 0.14f),
                    radius = accRadiusPx,
                    center = userPos
                )
                drawCircle(
                    color = GlacierCyan.copy(alpha = 0.45f),
                    radius = accRadiusPx,
                    center = userPos,
                    style = Stroke(width = 1.dp.toPx())
                )

                // Directional compass cone
                rotate(degrees = telemetry.compassDegrees, pivot = userPos) {
                    val cone = Path().apply {
                        moveTo(userPos.x, userPos.y)
                        lineTo(userPos.x - 18.dp.toPx(), userPos.y - 44.dp.toPx())
                        lineTo(userPos.x + 18.dp.toPx(), userPos.y - 44.dp.toPx())
                        close()
                    }
                    drawPath(path = cone, color = SolarAmber.copy(alpha = 0.30f))
                }

                // Live user beacon dot
                drawCircle(color = CrispSnow, radius = 9.dp.toPx(), center = userPos)
                drawCircle(color = SolarAmber, radius = 6.dp.toPx(), center = userPos)
            }

            // 8) Coordinate watermark bottom-left inside canvas
            drawContext.canvas.nativeCanvas.drawText(
                GeoMath.formatDecimalCoords(centerLat, centerLon),
                18.dp.toPx(),
                size.height - 22.dp.toPx(),
                gridPaint
            )
        }

        // Top Floating Telemetry Mini-HUD
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = PanelSlate.copy(alpha = 0.92f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth()
                .border(1.dp, BorderSlate, RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HudMiniItem(
                    label = stringResource(R.string.label_altitude),
                    value = telemetry.effectiveAltitudeM?.let { GeoMath.formatAltitude(it, unitSystem) } ?: "---",
                    color = GlacierCyan
                )
                HudMiniItem(
                    label = stringResource(R.string.label_speed),
                    value = "${GeoMath.formatSpeedValue(telemetry.speedKmh, unitSystem)} ${if (unitSystem == UnitSystem.METRIC) "km/s" else "mil/s"}",
                    color = SolarAmber
                )
                HudMiniItem(
                    label = stringResource(R.string.label_compass),
                    value = "${telemetry.compassDegrees.toInt()}° ${GeoMath.cardinalDirectionTr(telemetry.compassDegrees)}",
                    color = CrispSnow
                )
                HudMiniItem(
                    label = "ÖLÇEK",
                    value = formatScaleBar(centerLat, zoomLevel, unitSystem),
                    color = SignalEmerald
                )
            }
        }

        // Right-Side Floating Map Controls
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.End
        ) {
            SmallFloatingActionButton(
                onClick = onToggleMapLayer,
                containerColor = if (useTileLayer) GlacierCyan else PanelSlate,
                contentColor = if (useTileLayer) MidnightSlate else CrispSnow,
                modifier = Modifier.testTag("map_layer_toggle_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Layers,
                    contentDescription = stringResource(
                        if (useTileLayer) R.string.map_layer_tiles else R.string.map_layer_vector
                    )
                )
            }
            SmallFloatingActionButton(
                onClick = { zoomLevel = (zoomLevel + 1f).coerceAtMost(19f) },
                containerColor = PanelSlate,
                contentColor = CrispSnow,
                modifier = Modifier.testTag("map_zoom_in_button")
            ) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = stringResource(R.string.map_zoom_in_cd))
            }
            SmallFloatingActionButton(
                onClick = { zoomLevel = (zoomLevel - 1f).coerceAtLeast(4f) },
                containerColor = PanelSlate,
                contentColor = CrispSnow,
                modifier = Modifier.testTag("map_zoom_out_button")
            ) {
                Icon(imageVector = Icons.Filled.Remove, contentDescription = stringResource(R.string.map_zoom_out_cd))
            }
            SmallFloatingActionButton(
                onClick = {
                    followUser = true
                    if (telemetry.latitude != null && telemetry.longitude != null) {
                        centerLat = telemetry.latitude
                        centerLon = telemetry.longitude
                    }
                },
                containerColor = if (followUser) SolarAmber else PanelSlate,
                contentColor = if (followUser) MidnightSlate else CrispSnow,
                modifier = Modifier.testTag("map_recenter_button")
            ) {
                Icon(imageVector = Icons.Filled.MyLocation, contentDescription = stringResource(R.string.map_recenter_cd))
            }
        }

        // Layer Mode Pill Bottom-Left (above coordinate watermark)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = PanelSlate.copy(alpha = 0.88f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 44.dp)
                .border(1.dp, BorderSlate, RoundedCornerShape(12.dp))
        ) {
            Text(
                text = if (useTileLayer) {
                    "${stringResource(R.string.map_layer_tiles)} • Z${zoomLevel.toInt()}"
                } else {
                    "${stringResource(R.string.map_layer_vector)} • Z${zoomLevel.toInt()}"
                },
                style = MaterialTheme.typography.labelMedium,
                color = GlacierCyan,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        // Add Waypoint FAB at Bottom-Right (when no waypoint sheet is open)
        if (selectedWaypoint == null) {
            FloatingActionButton(
                onClick = { onRequestAddWaypoint(centerLat, centerLon) },
                containerColor = SolarAmber,
                contentColor = MidnightSlate,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("map_add_waypoint_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.AddLocationAlt,
                    contentDescription = stringResource(R.string.map_add_waypoint_cd)
                )
            }
        }

        // Selected Waypoint Inspector Bottom Card
        selectedWaypoint?.let { wp ->
            val cat = WaypointCategory.fromRaw(wp.category)
            val distText = if (telemetry.latitude != null && telemetry.longitude != null) {
                val d = GeoMath.distanceMeters(telemetry.latitude, telemetry.longitude, wp.latitude, wp.longitude)
                val b = GeoMath.bearingDegrees(telemetry.latitude, telemetry.longitude, wp.latitude, wp.longitude)
                "${GeoMath.formatDistance(d, unitSystem)} • ${b.toInt()}° ${GeoMath.cardinalDirectionTr(b)}"
            } else {
                GeoMath.formatDecimalCoords(wp.latitude, wp.longitude)
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = PanelSlate,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
                    .fillMaxWidth()
                    .border(1.dp, waypointColor(cat).copy(alpha = 0.6f), RoundedCornerShape(22.dp))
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
                                text = cat.labelTr.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = waypointColor(cat)
                            )
                            Text(
                                text = wp.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = CrispSnow
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    onDeleteWaypoint(wp.id)
                                    selectedWaypoint = null
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                            IconButton(onClick = { selectedWaypoint = null }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = MutedSteel
                                )
                            }
                        }
                    }

                    Text(
                        text = "$distText  •  ${GeoMath.formatAltitude(wp.altitudeM, unitSystem)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = GlacierCyan
                    )

                    if (!wp.note.isNullOrBlank()) {
                        Text(
                            text = wp.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSteel
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HudMiniItem(
    label: String,
    value: String,
    color: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MutedSteel)
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

private fun waypointColor(cat: WaypointCategory): Color = when (cat) {
    WaypointCategory.SUMMIT -> SolarAmber
    WaypointCategory.CAMP -> SignalEmerald
    WaypointCategory.WATER -> GlacierCyan
    WaypointCategory.PARKING -> ElevatedSlate
    WaypointCategory.CUSTOM -> SummitCoral
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * f,
        green = start.green + (end.green - start.green) * f,
        blue = start.blue + (end.blue - start.blue) * f,
        alpha = 1f
    )
}

private fun lonToWorldX(lon: Double, worldSize: Double): Double {
    return ((lon + 180.0) / 360.0) * worldSize
}

private fun latToWorldY(lat: Double, worldSize: Double): Double {
    val clamped = lat.coerceIn(-85.0511, 85.0511)
    val rad = Math.toRadians(clamped)
    val mercN = ln(tan(PI / 4.0 + rad / 2.0))
    return (worldSize / 2.0) - (worldSize * mercN / (2.0 * PI))
}

private fun worldXToLon(x: Double, worldSize: Double): Double {
    val lon = (x / worldSize) * 360.0 - 180.0
    return ((lon + 540.0) % 360.0) - 180.0
}

private fun worldYToLat(y: Double, worldSize: Double): Double {
    val n = PI - 2.0 * PI * (y / worldSize)
    return Math.toDegrees(atan(sinh(n)))
}

private fun metersPerPixelAt(lat: Double, zoom: Float): Double {
    return (156543.03392 * cos(Math.toRadians(lat))) / 2.0.pow(zoom.toDouble())
}

private fun formatScaleBar(lat: Double, zoom: Float, unit: UnitSystem): String {
    val metersFor100Px = metersPerPixelAt(lat, zoom) * 100.0
    return GeoMath.formatDistance(metersFor100Px, unit)
}
