package io.github.cfuuu.gpsdrifter.ui.home

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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

@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val status = MockLocationState.status
    val running = status is MockLocationStatus.Running

    var latitude by rememberSaveable { mutableStateOf("25.0330") }
    var longitude by rememberSaveable { mutableStateOf("121.5654") }
    var invalidInput by rememberSaveable { mutableStateOf(false) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        // Notifications are optional; only location gates the foreground service.
        val granted = hasLocationPermission(context)
        permissionDenied = !granted
        if (granted) {
            GeoPoint.parseOrNull(latitude, longitude)?.let { MockLocationService.start(context, it) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)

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
        if (invalidInput) {
            Text(
                stringResource(R.string.error_invalid_coordinates),
                color = MaterialTheme.colorScheme.error,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                enabled = !running,
                modifier = Modifier.weight(1f),
                onClick = {
                    val point = GeoPoint.parseOrNull(latitude, longitude)
                    invalidInput = point == null
                    if (point != null) {
                        if (hasLocationPermission(context)) {
                            permissionDenied = false
                            MockLocationService.start(context, point)
                        } else {
                            permissionLauncher.launch(requiredPermissions())
                        }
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
