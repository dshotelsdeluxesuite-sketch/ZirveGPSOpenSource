package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GeoMath
import com.example.data.model.UnitSystem
import com.example.data.model.WaypointCategory
import com.example.ui.RecordingState
import com.example.ui.theme.GlacierCyan
import com.example.ui.theme.PanelSlate
import com.example.ui.theme.SolarAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SaveTrackDialog(
    recording: RecordingState,
    unitSystem: UnitSystem,
    onSave: (String) -> Unit,
    onDiscard: () -> Unit,
    onDismiss: () -> Unit
) {
    val defaultTitle = remember {
        val fmt = SimpleDateFormat("dd MMM HH:mm", Locale("tr", "TR"))
        "Rota • ${fmt.format(Date())}"
    }
    var title by remember { mutableStateOf(defaultTitle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelSlate,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.dialog_save_track_title),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "${GeoMath.formatDistance(recording.distanceMeters, unitSystem)} • ${GeoMath.formatDuration(recording.elapsedMs)} • ${recording.points.size} nokta",
                    style = MaterialTheme.typography.labelMedium,
                    color = GlacierCyan
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text(stringResource(R.string.dialog_track_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_track_title_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title) },
                modifier = Modifier.testTag("confirm_save_track_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = onDiscard,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddWaypointDialog(
    latitude: Double?,
    longitude: Double?,
    altitudeM: Double?,
    unitSystem: UnitSystem,
    onSave: (String, WaypointCategory, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(WaypointCategory.SUMMIT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelSlate,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.dialog_add_waypoint_title),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (latitude != null && longitude != null) {
                    Text(
                        text = "${GeoMath.formatDecimalCoords(latitude, longitude)}  •  ${GeoMath.formatAltitude(altitudeM ?: 0.0, unitSystem)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = GlacierCyan
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text(stringResource(R.string.dialog_waypoint_name_label)) },
                    placeholder = { Text(selectedCategory.labelTr) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("waypoint_name_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WaypointCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.labelTr) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SolarAmber.copy(alpha = 0.22f),
                                selectedLabelColor = SolarAmber
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    label = { Text(stringResource(R.string.dialog_waypoint_note_label)) },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("waypoint_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalName = name.trim().ifBlank { selectedCategory.labelTr }
                    onSave(finalName, selectedCategory, note.trim().ifBlank { null })
                },
                modifier = Modifier.testTag("confirm_add_waypoint_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun BarometerCalibrateDialog(
    currentQnhHpa: Float,
    canCalibrateFromGps: Boolean,
    onApplyQnh: (Float) -> Unit,
    onCalibrateFromGps: () -> Unit,
    onDismiss: () -> Unit
) {
    var sliderVal by remember(currentQnhHpa) { mutableFloatStateOf(currentQnhHpa.coerceIn(950f, 1050f)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelSlate,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.dialog_calibrate_title),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.dialog_calibrate_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = String.format(Locale.US, "QNH: %.2f hPa", sliderVal),
                    style = MaterialTheme.typography.headlineSmall,
                    color = GlacierCyan
                )

                Slider(
                    value = sliderVal,
                    onValueChange = { sliderVal = it },
                    valueRange = 950f..1050f,
                    colors = SliderDefaults.colors(
                        thumbColor = SolarAmber,
                        activeTrackColor = SolarAmber
                    )
                )

                if (canCalibrateFromGps) {
                    OutlinedButton(
                        onClick = {
                            onCalibrateFromGps()
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calibrate_gps_qnh_button")
                    ) {
                        Text(stringResource(R.string.action_sync_gps_qnh))
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                TextButton(
                    onClick = { sliderVal = 1013.25f },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Standart 1013.25 hPa Sıfırla")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApplyQnh(sliderVal)
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_qnh_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
