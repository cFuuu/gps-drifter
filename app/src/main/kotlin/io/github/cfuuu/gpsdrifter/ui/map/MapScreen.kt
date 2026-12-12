package io.github.cfuuu.gpsdrifter.ui.map

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TAIPEI = GeoPoint(25.0330, 121.5654)
private const val DEFAULT_ZOOM = 16.0

/** 加點後等一下再規劃道路，連續加點時只會送出最後一次。 */
private const val AUTO_PLAN_DELAY_MS = 800L

/** 模擬剛停止時系統可能還回報模擬位置，等一下再量真實位置。 */
private const val REAL_LOCATION_DELAY_MS = 3_000L
private const val REAL_LOCATION_TIMEOUT_MS = 4_000L

/** The map tab: full-screen map, search, layer and location buttons, and a collapsible control card. */
@Composable
fun MapScreen(vm: DriftViewModel, settings: SettingsStore, library: LibraryStore, darkMap: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status = MockLocationState.status
    val running = status as? MockLocationStatus.Running
    val savedCamera = remember { settings.savedCamera() }
    val cooldownStore = remember { CooldownStore(context) }

    var message by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf<SaveTarget?>(null) }
    var pendingSpec by remember { mutableStateOf<DriftSpec?>(null) }
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    var anchorToRemove by remember { mutableStateOf<Int?>(null) }

    // A road planned in one style is not valid in another.
    LaunchedEffect(settings.routePlanning) { vm.discardRoad() }

    // 路徑點有變動就自動沿道路規劃。
    LaunchedEffect(vm.anchors, vm.mode, settings.routePlanning) {
        val profile = settings.routePlanning.profile
        if (vm.mode.isRoute && profile != null && vm.anchors.size >= 2) {
            delay(AUTO_PLAN_DELAY_MS)
            vm.planRoad(profile)
        }
    }

    // 沒在模擬時記下真實位置，作為冷卻時間的起點，以及停止模擬後位置回到的地方。
    LaunchedEffect(running == null, settings.cooldownEnabled) {
        if (running == null && settings.cooldownEnabled && hasLocationPermission(context)) {
            delay(REAL_LOCATION_DELAY_MS)
            fetchWithTimeout(context) { point -> point?.let { rememberRealLocation(cooldownStore, it) } }
        }
    }

    fun startService(spec: DriftSpec, steps: Boolean) {
        MockLocationService.start(context, spec, stepSync = steps, strideMeters = settings.strideMeters)
    }

    val healthPermission = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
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

    /** 開始前先量一次真實位置（模擬中量到的會是模擬位置），再正式開始。 */
    fun startAfterRealLocation(spec: DriftSpec) {
        if (!settings.cooldownEnabled) {
            beginStart(spec)
            return
        }
        fetchWithTimeout(context) { point ->
            point?.let { rememberRealLocation(cooldownStore, it) }
            beginStart(spec)
        }
    }

    fun onStartClicked() {
        when (val result = vm.buildSpec(settings.driftStrength)) {
            is SpecBuilder.Result.Ok -> {
                message = null
                withLocationPermission {
                    recordRecent(library, vm)
                    startAfterRealLocation(result.spec)
                }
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
            style = MapStyle(settings.mapLayer, darkMap),
            overlays = MapOverlays(
                center = if (vm.mode.isRoute) null else vm.center,
                radiusMeters = if (vm.mode == DriftMode.AROUND && vm.radiusMeters > 0) vm.radiusMeters else null,
                anchors = vm.anchors,
                path = vm.roadPath,
                livePoint = running?.point
            ),
            camera = MapCamera(
                initialCenter = running?.point ?: vm.center ?: vm.anchors.firstOrNull()
                    ?: savedCamera?.first ?: TAIPEI,
                initialZoom = savedCamera?.second ?: DEFAULT_ZOOM,
                jump = vm.jump,
                follow = vm.followLive,
                onChanged = { c, z -> settings.saveCamera(c.latitude, c.longitude, z) }
            ),
            editing = MapEditing(
                enabled = running == null,
                onLongPress = vm::onMapTap,
                onCenterMoved = vm::moveCenter,
                onAnchorMoved = vm::moveAnchor,
                onAnchorClick = { anchorToRemove = it }
            ),
            modifier = Modifier.fillMaxSize()
        )

        TopBar(
            vm = vm,
            settings = settings,
            onRequestPermissions = { locationPermission.launch(requiredPermissions()) },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        Column(
            modifier = Modifier.align(
                Alignment.BottomCenter
            ).fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End
        ) {
            if (running != null) {
                SmallFloatingActionButton(onClick = { vm.followLive = !vm.followLive }) {
                    Icon(
                        if (vm.followLive) Icons.Filled.GpsFixed else Icons.Filled.GpsNotFixed,
                        contentDescription = stringResource(R.string.follow_location)
                    )
                }
            }
            SmallFloatingActionButton(onClick = ::onMyLocationClicked) {
                Icon(Icons.Filled.MyLocation, contentDescription = stringResource(R.string.my_location))
            }
            ControlCard(
                vm = vm,
                settings = settings,
                status = status,
                message = message,
                actions = ControlActions(onStart = ::onStartClicked, onSave = { saving = it })
            )
        }
    }

    anchorToRemove?.let { index ->
        AlertDialog(
            onDismissRequest = { anchorToRemove = null },
            title = { Text(stringResource(R.string.remove_point_title, index + 1)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.removeAnchor(index)
                    anchorToRemove = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { anchorToRemove = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    saving?.let { target ->
        NameDialog(
            title = stringResource(if (target == SaveTarget.PLACE) R.string.save_place else R.string.save_route),
            initial = "",
            onConfirm = { name ->
                when (target) {
                    SaveTarget.PLACE -> vm.center?.let { library.addPlace(name, it) }
                    SaveTarget.ROUTE -> (vm.roadPath ?: vm.anchors).takeIf { it.size >= 2 }?.let {
                        val pattern = if (vm.mode ==
                            DriftMode.ROUTE_PING_PONG
                        ) {
                            PatrolMode.PING_PONG
                        } else {
                            PatrolMode.LOOP
                        }
                        library.addRoute(name, it, pattern)
                    }
                }
                saving = null
            },
            onDismiss = { saving = null }
        )
    }
}

@Composable
private fun TopBar(
    vm: DriftViewModel,
    settings: SettingsStore,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SearchField(vm, Modifier.weight(1f))
            LayerButton(settings)
        }
        SetupChecklist(rememberSetupStatus(), onRequestPermissions)
        SearchResults(vm)
    }
}

@Composable
private fun SearchField(vm: DriftViewModel, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp
    ) {
        TextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            placeholder = { Text(stringResource(R.string.map_search_hint), maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (vm.query.isNotEmpty()) {
                    IconButton(onClick = vm::clearSearch) {
                        Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.clear))
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            )
        )
    }
}

@Composable
private fun LayerButton(settings: SettingsStore) {
    var layerMenu by remember { mutableStateOf(false) }
    Box {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 4.dp,
            modifier = Modifier.clickable { layerMenu = true }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Filled.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                val label = if (settings.mapLayer ==
                    MapLayer.OPEN_STREET_MAP
                ) {
                    R.string.layer_osm
                } else {
                    R.string.layer_google
                }
                Text(
                    stringResource(label),
                    fontWeight = FontWeight.Medium
                )
            }
        }
        DropdownMenu(expanded = layerMenu, onDismissRequest = { layerMenu = false }) {
            for ((layer, label) in listOf(
                MapLayer.GOOGLE_ROAD to R.string.layer_google_road,
                MapLayer.GOOGLE_HYBRID to R.string.layer_google_hybrid,
                MapLayer.GOOGLE_SATELLITE to R.string.layer_google_satellite,
                MapLayer.OPEN_STREET_MAP to R.string.layer_osm_full
            )) {
                DropdownMenuItem(
                    text = { Text((if (settings.mapLayer == layer) "✓ " else "") + stringResource(label)) },
                    onClick = {
                        settings.updateMapLayer(layer)
                        layerMenu = false
                    }
                )
            }
        }
    }
}

/** 搜尋結果：第一行是名稱，第二行是地址。 */
@Composable
private fun SearchResults(vm: DriftViewModel) {
    val found = vm.results ?: return
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp
    ) {
        if (found.isEmpty()) {
            Text(
                stringResource(R.string.map_no_results),
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.error
            )
        } else {
            Column(modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                found.forEach { result ->
                    Column(
                        modifier = Modifier.fillMaxWidth().clickable { vm.pickSearchResult(result) }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(result.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                        if (result.subtitle.isNotEmpty()) {
                            Text(
                                result.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 開始模擬時把這次的地點或路線記到「最近使用」。 */
private fun recordRecent(library: LibraryStore, vm: DriftViewModel) {
    when (vm.mode) {
        DriftMode.AROUND -> vm.center?.let { library.addRecent(listOf(it), null) }
        DriftMode.ROUTE_LOOP -> library.addRecent(vm.anchors, PatrolMode.LOOP)
        DriftMode.ROUTE_PING_PONG -> library.addRecent(vm.anchors, PatrolMode.PING_PONG)
    }
}

/** 記下真實位置；第一次使用還沒有最後位置時，以它當作冷卻時間的起點。 */
private fun rememberRealLocation(store: CooldownStore, point: GeoPoint) {
    store.saveRealOrigin(point)
    if (store.lastFix() == null) store.saveLastFix(point, System.currentTimeMillis())
}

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

/** 同 [fetchCurrentLocation]，但最多等 [REAL_LOCATION_TIMEOUT_MS]，逾時就當作取不到，避免卡住開始流程。 */
private fun fetchWithTimeout(context: Context, onResult: (GeoPoint?) -> Unit) {
    val handler = Handler(Looper.getMainLooper())
    var done = false
    val finish = { point: GeoPoint? ->
        if (!done) {
            done = true
            handler.removeCallbacksAndMessages(null)
            onResult(point)
        }
    }
    handler.postDelayed({ finish(null) }, REAL_LOCATION_TIMEOUT_MS)
    fetchCurrentLocation(context, finish)
}
