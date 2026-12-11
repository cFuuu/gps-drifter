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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.health.StepSync
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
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

/** The map tab: full-screen map, search, layer and location buttons, and a collapsible control card. */
@Composable
fun MapScreen(vm: DriftViewModel, settings: SettingsStore, library: LibraryStore, darkMap: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status = MockLocationState.status
    val running = status as? MockLocationStatus.Running
    val savedCamera = remember { settings.savedCamera() }

    var message by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf<SaveTarget?>(null) }
    var pendingSpec by remember { mutableStateOf<DriftSpec?>(null) }
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }

    // A road planned in one style is not valid in another.
    LaunchedEffect(settings.routePlanning) { vm.discardRoad() }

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
                    if (running == null) vm.onMapTap(point)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        OsmMap(
            layer = settings.mapLayer,
            dark = darkMap,
            center = if (vm.mode.isRoute) null else vm.center,
            radiusMeters = if (vm.mode == DriftMode.AROUND && vm.radiusMeters > 0) vm.radiusMeters else null,
            anchors = vm.anchors,
            path = vm.roadPath,
            livePoint = running?.point,
            initialCamera = running?.point ?: vm.center ?: vm.anchors.firstOrNull() ?: savedCamera?.first ?: TAIPEI,
            initialZoom = savedCamera?.second ?: 16.0,
            onCameraChanged = { c, z -> settings.saveCamera(c.latitude, c.longitude, z) },
            jump = vm.jump,
            onTap = { if (running == null) vm.onMapTap(it) },
            modifier = Modifier.fillMaxSize(),
        )

        TopBar(vm = vm, settings = settings, modifier = Modifier.align(Alignment.TopCenter))

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            SmallFloatingActionButton(onClick = ::onMyLocationClicked) {
                Icon(Icons.Filled.MyLocation, contentDescription = stringResource(R.string.my_location))
            }
            ControlCard(
                vm = vm,
                settings = settings,
                status = status,
                message = message,
                onStart = ::onStartClicked,
                onSave = { saving = it },
            )
        }
    }

    saving?.let { target ->
        NameDialog(
            title = stringResource(if (target == SaveTarget.PLACE) R.string.save_place else R.string.save_route),
            initial = "",
            onConfirm = { name ->
                when (target) {
                    SaveTarget.PLACE -> vm.center?.let { library.addPlace(name, it) }
                    SaveTarget.ROUTE -> (vm.roadPath ?: vm.anchors).takeIf { it.size >= 2 }?.let {
                        val pattern = if (vm.mode == DriftMode.ROUTE_PING_PONG) PatrolMode.PING_PONG else PatrolMode.LOOP
                        library.addRoute(name, it, pattern)
                    }
                }
                saving = null
            },
            onDismiss = { saving = null },
        )
    }
}

@Composable
private fun TopBar(vm: DriftViewModel, settings: SettingsStore, modifier: Modifier = Modifier) {
    var layerMenu by remember { mutableStateOf(false) }
    Column(
        modifier = modifier.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 4.dp,
            ) {
                TextField(
                    value = vm.query,
                    onValueChange = { vm.query = it },
                    placeholder = { Text(stringResource(R.string.map_search_hint), maxLines = 1) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.search() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
            }
            Box {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 4.dp,
                    modifier = Modifier.clickable { layerMenu = true },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            stringResource(if (settings.mapLayer == MapLayer.OPEN_STREET_MAP) R.string.layer_osm else R.string.layer_google),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                DropdownMenu(expanded = layerMenu, onDismissRequest = { layerMenu = false }) {
                    for ((l, label) in listOf(
                        MapLayer.GOOGLE_ROAD to R.string.layer_google_road,
                        MapLayer.GOOGLE_HYBRID to R.string.layer_google_hybrid,
                        MapLayer.GOOGLE_SATELLITE to R.string.layer_google_satellite,
                        MapLayer.OPEN_STREET_MAP to R.string.layer_osm_full,
                    )) {
                        DropdownMenuItem(
                            text = { Text((if (settings.mapLayer == l) "✓ " else "") + stringResource(label)) },
                            onClick = { settings.updateMapLayer(l); layerMenu = false },
                        )
                    }
                }
            }
        }
        vm.results?.let { found ->
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 4.dp) {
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
}

@Composable
private fun ControlCard(
    vm: DriftViewModel,
    settings: SettingsStore,
    status: MockLocationStatus,
    message: Int?,
    onStart: () -> Unit,
    onSave: (SaveTarget) -> Unit,
) {
    val context = LocalContext.current
    val running = status as? MockLocationStatus.Running
    var expanded by rememberSaveable { mutableStateOf(true) }
    val editable = running == null
    val modeLabel = stringResource(
        when (vm.mode) {
            DriftMode.AROUND -> R.string.mode_around
            DriftMode.ROUTE_LOOP -> R.string.mode_loop
            DriftMode.ROUTE_PING_PONG -> R.string.mode_ping_pong
        },
    )
    val showSpeed = vm.mode.isRoute || vm.radiusMeters > 0

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 12.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    buildString {
                        append(stringResource(R.string.panel_title)).append(" · ").append(modeLabel)
                        if (showSpeed) append(" · ").append(stringResource(R.string.speed_value, vm.speedKmh))
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Icon(if (expanded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp, contentDescription = null)
            }

            if (expanded) {
                Column(
                    modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        for ((m, label) in listOf(
                            DriftMode.AROUND to R.string.mode_around,
                            DriftMode.ROUTE_LOOP to R.string.mode_loop,
                            DriftMode.ROUTE_PING_PONG to R.string.mode_ping_pong,
                        )) {
                            FilterChip(selected = vm.mode == m, enabled = editable, onClick = { vm.mode = m }, label = { Text(stringResource(label)) })
                        }
                    }

                    if (vm.mode == DriftMode.AROUND) {
                        val center = vm.center
                        Text(
                            if (center == null) stringResource(R.string.hint_around)
                            else stringResource(R.string.center_label, center.latitude, center.longitude),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        ValueRow(R.string.radius_label, stringResource(R.string.radius_value, vm.radiusMeters.toInt()))
                        LabeledSlider(vm.radiusMeters, 0.0..1000.0, editable) { vm.radiusMeters = it }
                        Presets(
                            listOf(R.string.preset_stay to 0.0, null to 50.0, null to 200.0, null to 500.0),
                            editable,
                        ) { vm.radiusMeters = it }
                    } else {
                        Text(
                            if (vm.anchors.isEmpty()) stringResource(R.string.hint_route)
                            else stringResource(R.string.points_count, (vm.roadPath ?: vm.anchors).size),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            OutlinedButton(enabled = editable && vm.anchors.isNotEmpty(), onClick = vm::undoPoint) { Text(stringResource(R.string.route_undo)) }
                            OutlinedButton(enabled = editable && vm.anchors.isNotEmpty(), onClick = vm::clearPoints) { Text(stringResource(R.string.route_clear)) }
                            settings.routePlanning.profile?.let { profile ->
                                OutlinedButton(enabled = editable && vm.anchors.size >= 2 && !vm.planning, onClick = { vm.planRoad(profile) }) {
                                    Text(stringResource(if (vm.planning) R.string.route_planning else R.string.route_plan_road))
                                }
                            }
                        }
                        if (vm.planFailed) Text(stringResource(R.string.route_plan_failed), color = MaterialTheme.colorScheme.error)
                    }

                    if (showSpeed) {
                        ValueRow(R.string.speed_label, stringResource(R.string.speed_value, vm.speedKmh))
                        LabeledSlider(vm.speedKmh, 1.0..80.0, editable) { vm.speedKmh = it }
                        Presets(
                            listOf(R.string.preset_walk to 5.0, R.string.preset_jog to 10.0, R.string.preset_bike to 18.0, R.string.preset_drive to 40.0),
                            editable,
                        ) { vm.speedKmh = it }
                    }
                }
            }

            StatusArea(status = status, message = message)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                if (running == null) {
                    Button(onClick = onStart, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Text(stringResource(R.string.start_simulation), maxLines = 1)
                    }
                    val isRoute = vm.mode.isRoute
                    OutlinedButton(
                        enabled = if (isRoute) vm.anchors.size >= 2 else vm.center != null,
                        onClick = { onSave(if (isRoute) SaveTarget.ROUTE else SaveTarget.PLACE) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.BookmarkAdd, contentDescription = null)
                        Text(stringResource(if (isRoute) R.string.save_route else R.string.save_place), maxLines = 1)
                    }
                } else {
                    OutlinedButton(onClick = { MockLocationService.togglePause(context) }, modifier = Modifier.weight(1f)) {
                        Icon(if (running.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, contentDescription = null)
                        Text(stringResource(if (running.paused) R.string.resume else R.string.pause), maxLines = 1)
                    }
                    Button(onClick = { MockLocationService.stop(context) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Stop, contentDescription = null)
                        Text(stringResource(R.string.stop_simulation), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ValueRow(label: Int, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

@Suppress("DEPRECATION") // The replacement overload needs SliderState plumbing that adds nothing here.
@Composable
private fun LabeledSlider(value: Double, range: ClosedFloatingPointRange<Double>, enabled: Boolean, onChange: (Double) -> Unit) {
    Slider(
        value = value.toFloat().coerceIn(range.start.toFloat(), range.endInclusive.toFloat()),
        onValueChange = { onChange(it.toDouble()) },
        valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
        enabled = enabled,
    )
}

/** Quick-pick chips. A null label means "show the number itself". */
@Composable
private fun Presets(options: List<Pair<Int?, Double>>, enabled: Boolean, onPick: (Double) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        options.forEach { (label, value) ->
            AssistChip(
                enabled = enabled,
                onClick = { onPick(value) },
                label = { Text(if (label != null) stringResource(label) else "${value.toInt()}m") },
            )
        }
    }
}

@Composable
private fun StatusArea(status: MockLocationStatus, message: Int?) {
    val context = LocalContext.current
    message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    when (status) {
        is MockLocationStatus.Running -> {
            val p = status.point
            Text(
                if (status.paused) stringResource(R.string.status_paused, p.latitude, p.longitude)
                else stringResource(R.string.status_running, p.latitude, p.longitude),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (status.stepsWritten > 0) Text(stringResource(R.string.steps_written, status.stepsWritten.toInt()), style = MaterialTheme.typography.bodySmall)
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
