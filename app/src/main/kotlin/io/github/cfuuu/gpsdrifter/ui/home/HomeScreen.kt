package io.github.cfuuu.gpsdrifter.ui.home

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.service.MockLocationService
import io.github.cfuuu.gpsdrifter.service.MockLocationState
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.simulation.parseWaypointsOrNull
import io.github.cfuuu.gpsdrifter.ui.map.MapPickerScreen
import java.util.Locale

@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val status = MockLocationState.status
    val running = status is MockLocationStatus.Running

    val defaults = remember { DriftForm() }
    var mode by rememberSaveable { mutableStateOf(defaults.mode) }
    var latitude by rememberSaveable { mutableStateOf(defaults.latitude) }
    var longitude by rememberSaveable { mutableStateOf(defaults.longitude) }
    var radius by rememberSaveable { mutableStateOf(defaults.radius) }
    var speed by rememberSaveable { mutableStateOf(defaults.speed) }
    var waypoints by rememberSaveable { mutableStateOf(defaults.waypoints) }
    var patrol by rememberSaveable { mutableStateOf(defaults.patrol) }
    var showMap by rememberSaveable { mutableStateOf(false) }
    var formError by rememberSaveable { mutableStateOf<Int?>(null) }
    fun form() = DriftForm(mode, latitude, longitude, radius, speed, waypoints, patrol)
    var permissionDenied by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        // Notifications are optional; only location gates the foreground service.
        val granted = hasLocationPermission(context)
        permissionDenied = !granted
        if (granted) {
            (form().toSpec() as? DriftForm.Result.Ok)?.let { MockLocationService.start(context, it.spec) }
        }
    }

    if (showMap) {
        BackHandler { showMap = false }
        MapPickerScreen(
            mode = mode,
            initialCenter = GeoPoint.parseOrNull(latitude, longitude),
            initialWaypoints = parseWaypointsOrNull(waypoints).orEmpty(),
            radiusMeters = radius.trim().toDoubleOrNull()?.takeIf { it > 0 },
            readOnly = running,
            onConfirm = { picked, points ->
                if (mode == DriftMode.ROUTE) {
                    waypoints = points.joinToString("\n") { String.format(Locale.US, "%.6f,%.6f", it.latitude, it.longitude) }
                } else if (picked != null) {
                    latitude = String.format(Locale.US, "%.6f", picked.latitude)
                    longitude = String.format(Locale.US, "%.6f", picked.longitude)
                }
                formError = null
                showMap = false
            },
            onBack = { showMap = false },
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            for ((m, label) in listOf(
                DriftMode.STATIONARY to R.string.mode_stationary,
                DriftMode.WANDER to R.string.mode_wander,
                DriftMode.ROUTE to R.string.mode_route,
            )) {
                FilterChip(
                    selected = mode == m,
                    enabled = !running,
                    onClick = { mode = m; formError = null },
                    label = { Text(stringResource(label)) },
                )
            }
        }

        OutlinedButton(onClick = { showMap = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.pick_on_map))
        }

        if (mode != DriftMode.ROUTE) {
            OutlinedTextField(
                value = latitude,
                onValueChange = { latitude = it },
                label = { Text(stringResource(R.string.latitude)) },
                singleLine = true,
                enabled = !running,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = longitude,
                onValueChange = { longitude = it },
                label = { Text(stringResource(R.string.longitude)) },
                singleLine = true,
                enabled = !running,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (mode == DriftMode.WANDER) {
            OutlinedTextField(
                value = radius,
                onValueChange = { radius = it },
                label = { Text(stringResource(R.string.radius_meters)) },
                singleLine = true,
                enabled = !running,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (mode == DriftMode.ROUTE) {
            OutlinedTextField(
                value = waypoints,
                onValueChange = { waypoints = it },
                label = { Text(stringResource(R.string.waypoints)) },
                minLines = 4,
                enabled = !running,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                for ((p, label) in listOf(
                    PatrolMode.LOOP to R.string.patrol_loop,
                    PatrolMode.PING_PONG to R.string.patrol_ping_pong,
                )) {
                    FilterChip(
                        selected = patrol == p,
                        enabled = !running,
                        onClick = { patrol = p },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
        }
        if (mode != DriftMode.STATIONARY) {
            OutlinedTextField(
                value = speed,
                onValueChange = { speed = it },
                label = { Text(stringResource(R.string.speed_mps)) },
                singleLine = true,
                enabled = !running,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        formError?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                enabled = !running,
                modifier = Modifier.weight(1f),
                onClick = {
                    when (val result = form().toSpec()) {
                        is DriftForm.Result.Ok -> {
                            formError = null
                            if (hasLocationPermission(context)) {
                                permissionDenied = false
                                MockLocationService.start(context, result.spec)
                            } else {
                                permissionLauncher.launch(requiredPermissions())
                            }
                        }
                        DriftForm.Result.BadCoordinates -> formError = R.string.error_invalid_coordinates
                        DriftForm.Result.BadWaypoints -> formError = R.string.error_invalid_waypoints
                        DriftForm.Result.BadNumber -> formError = R.string.error_invalid_number
                    }
                },
            ) { Text(stringResource(R.string.start)) }

            OutlinedButton(
                enabled = running,
                modifier = Modifier.weight(1f),
                onClick = { MockLocationService.stop(context) },
            ) { Text(stringResource(R.string.stop)) }
        }

        StatusCard(status = status, permissionDenied = permissionDenied)
    }
}

@Composable
private fun StatusCard(status: MockLocationStatus, permissionDenied: Boolean) {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                permissionDenied -> Text(
                    stringResource(R.string.error_location_permission),
                    color = MaterialTheme.colorScheme.error,
                )
                status is MockLocationStatus.Running -> Text(
                    stringResource(R.string.status_running, status.point.latitude, status.point.longitude),
                )
                status is MockLocationStatus.NeedsMockApp -> {
                    Text(
                        stringResource(R.string.error_need_mock_app),
                        color = MaterialTheme.colorScheme.error,
                    )
                    OutlinedButton(onClick = { openDeveloperOptions(context) }) {
                        Text(stringResource(R.string.open_developer_options))
                    }
                }
                status is MockLocationStatus.Failed -> Text(
                    stringResource(R.string.error_generic, status.message ?: "-"),
                    color = MaterialTheme.colorScheme.error,
                )
                else -> Text(stringResource(R.string.status_stopped))
            }
        }
    }
}

private fun requiredPermissions(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

private fun hasLocationPermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun openDeveloperOptions(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        // Developer options not enabled on this device; the status text already explains the steps.
    }
}
