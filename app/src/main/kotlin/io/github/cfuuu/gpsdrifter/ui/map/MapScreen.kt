package io.github.cfuuu.gpsdrifter.ui.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.health.StepSync
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.data.net.RoutingProfile
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.MockLocationService
import io.github.cfuuu.gpsdrifter.service.MockLocationState
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.ui.NameDialog
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import io.github.cfuuu.gpsdrifter.ui.state.SpecBuilder
import kotlinx.coroutines.launch

private val TAIPEI = GeoPoint(25.0330, 121.5654)

private enum class SaveTarget { PLACE, ROUTE }

/** The main screen: a full-screen map with search, layer/location buttons and a control panel. */
@Composable
fun MapScreen(
    vm: DriftViewModel,
    settings: SettingsStore,
    library: LibraryStore,
    onOpenFavorites: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status = MockLocationState.status
    val running = status as? MockLocationStatus.Running

    var message by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf<SaveTarget?>(null) }
    var layerMenu by remember { mutableStateOf(false) }
    var pendingSpec by remember { mutableStateOf<DriftSpec?>(null) }
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun startService(spec: DriftSpec, steps: Boolean) {
        MockLocationService.start(context, spec, stepSync = steps, strideMeters = settings.strideMeters)
    }

    val healthPermission = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        pendingSpec?.let { startService(it, granted.containsAll(StepSync.PERMISSIONS)) }
        pendingSpec = null
    }

    fun beginStart(spec: DriftSpec) {
        val wantsSteps = settings.stepSyncEnabled && spec !is DriftSpec.Stationary && StepSync.isAvailable(context)
        if (!wantsSteps) {
            startService(spec, false)
            return
        }
        scope.launch {
            if (StepSync(context).hasPermission()) {
                startService(spec, true)
            } else {
                pendingSpec = spec
                healthPermission.launch(StepSync.PERMISSIONS)
            }
        }
    }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasLocationPermission(context)) afterPermission?.invoke() else message = R.string.error_location_permission
        afterPermission = null
    }

    fun withLocationPermission(action: () -> Unit) {
        if (hasLocationPermission(context)) {
            action()
        } else {
            afterPermission = action
            locationPermission.launch(requiredPermissions())
        }
    }

    fun onStartClicked() {
        when (val result = vm.buildSpec(settings.driftStrength)) {
            is SpecBuilder.Result.Ok -> {
                message = null
                withLocationPermission { beginStart(result.spec) }
            }
            SpecBuilder.Result.NeedsCenter -> message = R.string.needs_center
            SpecBuilder.Result.NeedsTwoPoints -> message = R.string.needs_two_points
            SpecBuilder.Result.BadSpeed -> message = R.string.bad_speed
        }
    }

    fun onMyLocationClicked() {
        withLocationPermission {
            fetchCurrentLocation(context) { point ->
                if (point == null) {
                    message = R.string.location_unavailable
                } else {
                    message = null
                    vm.jumpTo(point)
                    vm.onMapTap(point)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        OsmMap(
            layer = settings.mapLayer,
            center = if (vm.mode == DriftMode.ROUTE) null else vm.center,
            radiusMeters = if (vm.mode == DriftMode.WANDER) vm.radiusMeters else null,
            anchors = vm.anchors,
            path = vm.roadPath,
            livePoint = running?.point,
            initialCamera = running?.point ?: vm.center ?: vm.anchors.firstOrNull() ?: TAIPEI,
            jump = vm.jump,
            onTap = { if (running == null) vm.onMapTap(it) },
            modifier = Modifier.fillMaxSize(),
        )

        // Search and results
        Column(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .padding(end = 88.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(shape = RoundedCornerShape(28.dp), tonalElevation = 6.dp, shadowElevation = 4.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp)) {
                    TextField(
                        value = vm.query,
                        onValueChange = { vm.query = it },
                        placeholder = { Text(stringResource(R.string.map_search_hint)) },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = vm::search) { Text(stringResource(R.string.map_search)) }
                }
            }
            vm.results?.let { found ->
                Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, shadowElevation = 4.dp) {
                    if (found.isEmpty()) {
                        Text(stringResource(R.string.map_no_results), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                    } else {
                        Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                            found.forEach { r ->
                                TextButton(onClick = { vm.pickSearchResult(r) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(r.name, maxLines = 2, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }
            }
        }

        // Side buttons
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Box {
                SideButton(stringResource(R.string.layers)) { layerMenu = true }
                DropdownMenu(expanded = layerMenu, onDismissRequest = { layerMenu = false }) {
                    for ((l, label) in listOf(
                        MapLayer.GOOGLE_ROAD to R.string.layer_google_road,
                        MapLayer.GOOGLE_HYBRID to R.string.layer_google_hybrid,
                        MapLayer.GOOGLE_SATELLITE to R.string.layer_google_satellite,
                        MapLayer.OPEN_STREET_MAP to R.string.layer_osm,
                    )) {
                        DropdownMenuItem(
                            text = { Text((if (settings.mapLayer == l) "✓ " else "") + stringResource(label)) },
                            onClick = { settings.updateMapLayer(l); layerMenu = false },
                        )
                    }
                }
            }
            SideButton(stringResource(R.string.my_location), onClick = ::onMyLocationClicked)
            SideButton(stringResource(R.string.favorites), onClick = onOpenFavorites)
            SideButton(stringResource(R.string.settings), onClick = onOpenSettings)
        }

        // Control panel
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ControlPanel(
                    vm = vm,
                    editable = running == null,
                    onSave = { saving = it },
                )

                StatusArea(status = status, message = message)

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    if (running == null) {
                        Button(onClick = ::onStartClicked, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.start)) }
                    } else {
                        OutlinedButton(onClick = { MockLocationService.togglePause(context) }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(if (running.paused) R.string.resume else R.string.pause))
                        }
                        Button(onClick = { MockLocationService.stop(context) }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.stop))
                        }
                    }
                }
            }
        }
    }

    saving?.let { target ->
        NameDialog(
            title = stringResource(if (target == SaveTarget.PLACE) R.string.save_place else R.string.save_route),
            initial = "",
            onConfirm = { name ->
                when (target) {
                    SaveTarget.PLACE -> vm.center?.let { library.addPlace(name, it) }
                    SaveTarget.ROUTE -> (vm.roadPath ?: vm.anchors).takeIf { it.size >= 2 }?.let { library.addRoute(name, it, vm.patrol) }
                }
                saving = null
            },
            onDismiss = { saving = null },
        )
    }
}

@Composable
private fun SideButton(label: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.width(80.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 8.dp),
    ) { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
}

@Composable
private fun ControlPanel(vm: DriftViewModel, editable: Boolean, onSave: (SaveTarget) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((m, label) in listOf(
            DriftMode.STATIONARY to R.string.mode_stationary,
            DriftMode.WANDER to R.string.mode_wander,
            DriftMode.ROUTE to R.string.mode_route,
        )) {
            FilterChip(selected = vm.mode == m, enabled = editable, onClick = { vm.mode = m }, label = { Text(stringResource(label)) })
        }
    }

    if (vm.mode != DriftMode.STATIONARY) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((p, label) in listOf(
                RoutingProfile.FOOT to R.string.profile_foot,
                RoutingProfile.BIKE to R.string.profile_bike,
                RoutingProfile.CAR to R.string.profile_car,
            )) {
                FilterChip(selected = vm.transport == p, enabled = editable, onClick = { vm.selectTransport(p) }, label = { Text(stringResource(label)) })
            }
        }
        SpeedField(vm = vm, enabled = editable)
    }

    if (vm.mode != DriftMode.ROUTE) {
        val center = vm.center
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (center == null) stringResource(R.string.map_hint_center)
                else stringResource(R.string.center_label, center.latitude, center.longitude),
                modifier = Modifier.weight(1f),
            )
            TextButton(enabled = center != null, onClick = { onSave(SaveTarget.PLACE) }) { Text(stringResource(R.string.save_place)) }
        }
    }
    if (vm.mode == DriftMode.WANDER) {
        Text(stringResource(R.string.radius_value, vm.radiusMeters.toInt()))
        @Suppress("DEPRECATION") // the replacement overload needs SliderState plumbing that adds nothing here
        Slider(
            value = vm.radiusMeters.toFloat(),
            onValueChange = { vm.radiusMeters = it.toDouble().coerceIn(10.0, 500.0) },
            valueRange = 10f..500f,
            enabled = editable,
        )
    }
    if (vm.mode == DriftMode.ROUTE) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((p, label) in listOf(PatrolMode.LOOP to R.string.patrol_loop, PatrolMode.PING_PONG to R.string.patrol_ping_pong)) {
                FilterChip(selected = vm.patrol == p, enabled = editable, onClick = { vm.patrol = p }, label = { Text(stringResource(label)) })
            }
        }
        Text(
            if (vm.anchors.isEmpty()) stringResource(R.string.map_hint_route)
            else stringResource(R.string.points_count, (vm.roadPath ?: vm.anchors).size),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = editable && vm.anchors.isNotEmpty(), onClick = vm::undoPoint) { Text(stringResource(R.string.map_undo)) }
            OutlinedButton(enabled = editable && vm.anchors.isNotEmpty(), onClick = vm::clearPoints) { Text(stringResource(R.string.map_clear)) }
            OutlinedButton(enabled = editable && vm.anchors.size >= 2 && !vm.planning, onClick = vm::planRoad) {
                Text(stringResource(if (vm.planning) R.string.map_planning else R.string.map_plan_road))
            }
        }
        if (vm.planFailed) Text(stringResource(R.string.map_plan_failed), color = MaterialTheme.colorScheme.error)
        TextButton(enabled = vm.anchors.size >= 2, onClick = { onSave(SaveTarget.ROUTE) }) { Text(stringResource(R.string.save_route)) }
    }
}

@Composable
private fun SpeedField(vm: DriftViewModel, enabled: Boolean) {
    // Reset the text whenever the speed is changed elsewhere (e.g. by picking another transport).
    var text by remember(vm.transport) { mutableStateOf("%.1f".format(java.util.Locale.US, vm.speed)) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            it.trim().toDoubleOrNull()?.takeIf { v -> v > 0 && v.isFinite() }?.let { v -> vm.speed = v }
        },
        label = { Text(stringResource(R.string.speed_mps)) },
        singleLine = true,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun StatusArea(status: MockLocationStatus, message: Int?) {
    val context = LocalContext.current
    message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    when (status) {
        is MockLocationStatus.Running -> Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                val p = status.point
                Text(
                    if (status.paused) stringResource(R.string.status_paused, p.latitude, p.longitude)
                    else stringResource(R.string.status_running, p.latitude, p.longitude),
                )
                if (status.stepsWritten > 0) Text(stringResource(R.string.steps_written, status.stepsWritten.toInt()))
            }
        }
        MockLocationStatus.NeedsMockApp -> Column {
            Text(stringResource(R.string.error_need_mock_app), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { openDeveloperOptions(context) }) { Text(stringResource(R.string.open_developer_options)) }
        }
        is MockLocationStatus.Failed -> Text(stringResource(R.string.error_generic, status.message ?: "-"), color = MaterialTheme.colorScheme.error)
        MockLocationStatus.Stopped -> Unit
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

/** Reads the phone's current position once. Note: while a simulation runs this returns the simulated position. */
@SuppressLint("MissingPermission") // Callers check hasLocationPermission() first.
private fun fetchCurrentLocation(context: Context, onResult: (GeoPoint?) -> Unit) {
    try {
        LocationServices.getFusedLocationProviderClient(context)
            .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { location -> onResult(location?.let { GeoPoint(it.latitude, it.longitude) }) }
            .addOnFailureListener { onResult(null) }
    } catch (_: SecurityException) {
        onResult(null)
    }
}

private fun openDeveloperOptions(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        // Developer options not enabled on this device; the status text already explains the steps.
    }
}
