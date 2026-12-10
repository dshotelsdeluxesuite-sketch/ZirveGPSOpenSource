package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.GeoMath
import com.example.data.model.UnitSystem
import com.example.ui.SyncUiState
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CrispSnow
import com.example.ui.theme.DimSteel
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.GlacierCyan
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.PanelSlate
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SummitCoral
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun SyncStatusPill(
    isOnline: Boolean,
    pendingCount: Int,
    syncState: SyncUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSyncing = syncState is SyncUiState.Syncing
    val accent = when {
        !isOnline -> SolarAmber
        isSyncing -> GlacierCyan
        pendingCount > 0 -> SolarAmber
        else -> SignalEmerald
    }
    val label = when {
        !isOnline && pendingCount > 0 -> "${stringResource(R.string.status_offline)} • $pendingCount"
        !isOnline -> stringResource(R.string.status_offline)
        isSyncing -> stringResource(R.string.status_syncing)
        pendingCount > 0 -> stringResource(R.string.status_pending_format, pendingCount)
        else -> stringResource(R.string.status_synced)
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag("sync_status_pill"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (isSyncing) {
            CircularProgressIndicator(
                modifier = Modifier.size(13.dp),
                color = accent,
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                imageVector = when {
                    !isOnline -> Icons.Filled.CloudOff
                    pendingCount > 0 -> Icons.Filled.Sync
                    else -> Icons.Filled.CloudDone
                },
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = accent
        )
    }
}

@Composable
fun SpeedometerArcGauge(
    speedKmh: Float,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier
) {
    val maxScale = if (unitSystem == UnitSystem.METRIC) 160f else 100f
    val displayValue = if (unitSystem == UnitSystem.METRIC) speedKmh else speedKmh * 0.621371f
    val targetFraction = (displayValue / maxScale).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "speed_arc"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 11.dp.toPx()
            val inset = strokePx + 8.dp.toPx()
            val diameter = min(size.width, size.height) - inset * 2f
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)
            val startAngle = 140f
            val sweepTotal = 260f

            // Background track arc
            drawArc(
                color = ElevatedSlate,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Tick marks around outer perimeter
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = diameter / 2f + 10.dp.toPx()
            val innerR = diameter / 2f + 4.dp.toPx()
            for (i in 0..16) {
                val deg = startAngle + (sweepTotal / 16f) * i
                val rad = deg * PI / 180.0
                val isMajor = i % 4 == 0
                val r1 = if (isMajor) innerR - 2.dp.toPx() else innerR
                drawLine(
                    color = if (isMajor) MutedSteel.copy(alpha = 0.65f) else DimSteel.copy(alpha = 0.35f),
                    start = Offset(center.x + (r1 * cos(rad)).toFloat(), center.y + (r1 * sin(rad)).toFloat()),
                    end = Offset(center.x + (outerR * cos(rad)).toFloat(), center.y + (outerR * sin(rad)).toFloat()),
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Active speed gradient sweep
            if (animatedFraction > 0.005f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to GlacierCyan,
                        0.45f to SolarAmber,
                        0.85f to SummitCoral,
                        1.0f to SummitCoral
                    ),
                    startAngle = startAngle,
                    sweepAngle = sweepTotal * animatedFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // Active indicator dot
            val tipAngle = (startAngle + sweepTotal * animatedFraction) * PI / 180.0
            val tipR = diameter / 2f
            val tipOffset = Offset(
                center.x + (tipR * cos(tipAngle)).toFloat(),
                center.y + (tipR * sin(tipAngle)).toFloat()
            )
            drawCircle(
                color = CrispSnow,
                radius = 5.dp.toPx(),
                center = tipOffset
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.label_speed),
                style = MaterialTheme.typography.labelMedium,
                color = MutedSteel
            )
            Text(
                text = GeoMath.formatSpeedValue(speedKmh, unitSystem),
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 34.sp),
                color = CrispSnow
            )
            Text(
                text = if (unitSystem == UnitSystem.METRIC) "km/s" else "mil/s",
                style = MaterialTheme.typography.labelMedium,
                color = SolarAmber
            )
        }
    }
}

@Composable
fun CompassDialCanvas(
    azimuthDegrees: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = min(size.width, size.height) / 2f - 10.dp.toPx()

            // Outer tactical bezel ring
            drawCircle(
                color = ElevatedSlate,
                radius = radius,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = PanelSlate.copy(alpha = 0.7f),
                radius = radius - 3.dp.toPx(),
                center = center
            )

            // Rotating compass rose ticks (rotate opposite of heading so North points to true North)
            rotate(degrees = -azimuthDegrees, pivot = center) {
                for (deg in 0 until 360 step 15) {
                    val rad = (deg - 90) * PI / 180.0
                    val isCardinal = deg % 90 == 0
                    val isMajor = deg % 45 == 0
                    val tickLen = when {
                        isCardinal -> 11.dp.toPx()
                        isMajor -> 7.dp.toPx()
                        else -> 4.dp.toPx()
                    }
                    val startR = radius - tickLen
                    val endR = radius - 2.dp.toPx()
                    val color = when {
                        deg == 0 -> SolarAmber
                        isCardinal -> GlacierCyan
                        else -> DimSteel.copy(alpha = 0.6f)
                    }
                    drawLine(
                        color = color,
                        start = Offset(center.x + (startR * cos(rad)).toFloat(), center.y + (startR * sin(rad)).toFloat()),
                        end = Offset(center.x + (endR * cos(rad)).toFloat(), center.y + (endR * sin(rad)).toFloat()),
                        strokeWidth = if (isCardinal) 2.5.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // North pointer chevron
                val northPath = Path().apply {
                    moveTo(center.x, center.y - radius + 14.dp.toPx())
                    lineTo(center.x - 6.dp.toPx(), center.y - radius + 25.dp.toPx())
                    lineTo(center.x + 6.dp.toPx(), center.y - radius + 25.dp.toPx())
                    close()
                }
                drawPath(path = northPath, color = SolarAmber)
            }

            // Fixed lubber line at top
            drawLine(
                color = CrispSnow,
                start = Offset(center.x, center.y - radius - 5.dp.toPx()),
                end = Offset(center.x, center.y - radius + 4.dp.toPx()),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = GeoMath.cardinalDirectionTr(azimuthDegrees),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = SolarAmber
            )
            Text(
                text = "${azimuthDegrees.toInt()}°",
                style = MaterialTheme.typography.headlineSmall,
                color = CrispSnow
            )
            Text(
                text = stringResource(R.string.label_compass),
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel
            )
        }
    }
}

@Composable
fun ElevationSparklineCanvas(
    altitudes: List<Double>,
    lineColor: Color = GlacierCyan,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(54.dp)
) {
    Canvas(modifier = modifier) {
        if (altitudes.size < 2) {
            val midY = size.height * 0.6f
            drawLine(
                color = BorderSlate.copy(alpha = 0.6f),
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            return@Canvas
        }

        val minVal = altitudes.minOrNull() ?: 0.0
        val maxVal = altitudes.maxOrNull() ?: (minVal + 1.0)
        val range = (maxVal - minVal).coerceAtLeast(2.0)
        val padY = 6.dp.toPx()
        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
        val stepX = size.width / (altitudes.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()

        altitudes.forEachIndexed { idx, alt ->
            val x = idx * stepX
            val norm = ((alt - minVal) / range).toFloat().coerceIn(0f, 1f)
            val y = size.height - padY - norm * usableH
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    lineColor.copy(alpha = 0.30f),
                    lineColor.copy(alpha = 0.02f)
                )
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )

        val lastNorm = ((altitudes.last() - minVal) / range).toFloat().coerceIn(0f, 1f)
        val lastY = size.height - padY - lastNorm * usableH
        drawCircle(
            color = CrispSnow,
            radius = 3.5.dp.toPx(),
            center = Offset(size.width - 2.dp.toPx(), lastY)
        )
    }
}
