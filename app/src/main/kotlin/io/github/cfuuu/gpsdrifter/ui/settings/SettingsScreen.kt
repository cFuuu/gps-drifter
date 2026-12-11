package io.github.cfuuu.gpsdrifter.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.health.StepSync
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength

@Composable
fun SettingsScreen(settings: SettingsStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val healthAvailable = remember { StepSync.isAvailable(context) }
    var strideText by remember { mutableStateOf("%.2f".format(settings.strideMeters)) }

    val healthPermission = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        settings.updateStepSync(granted.containsAll(StepSync.PERMISSIONS))
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onBack) { Text(stringResource(R.string.map_back)) }
                Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineSmall)
            }

            Text(stringResource(R.string.settings_drift), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((s, label) in listOf(
                    DriftStrength.OFF to R.string.drift_off,
                    DriftStrength.LOW to R.string.drift_low,
                    DriftStrength.NORMAL to R.string.drift_normal,
                    DriftStrength.HIGH to R.string.drift_high,
                )) {
                    FilterChip(
                        selected = settings.driftStrength == s,
                        onClick = { settings.updateDriftStrength(s) },
                        label = { Text(stringResource(label)) },
                    )
                }
            }

            Text(stringResource(R.string.settings_layer), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((l, label) in listOf(
                    MapLayer.GOOGLE_ROAD to R.string.layer_google_road,
                    MapLayer.GOOGLE_HYBRID to R.string.layer_google_hybrid,
                    MapLayer.GOOGLE_SATELLITE to R.string.layer_google_satellite,
                    MapLayer.OPEN_STREET_MAP to R.string.layer_osm,
                )) {
                    FilterChip(
                        selected = settings.mapLayer == l,
                        onClick = { settings.updateMapLayer(l) },
                        label = { Text(stringResource(label)) },
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_steps), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(if (healthAvailable) R.string.settings_steps_desc else R.string.settings_hc_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = settings.stepSyncEnabled,
                    enabled = healthAvailable,
                    onCheckedChange = { on ->
                        if (on) healthPermission.launch(StepSync.PERMISSIONS) else settings.updateStepSync(false)
                    },
                )
            }
            OutlinedTextField(
                value = strideText,
                onValueChange = {
                    strideText = it
                    it.trim().toDoubleOrNull()?.let(settings::updateStride)
                },
                label = { Text(stringResource(R.string.settings_stride)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(stringResource(R.string.settings_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}
