package io.github.cfuuu.gpsdrifter.ui.map

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.Tasks
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
import io.github.cfuuu.gpsdrifter.data.health.StepSync
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.addMushroom
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.data.settings.RoutePlanning
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.MockLocationService
import io.github.cfuuu.gpsdrifter.service.MockLocationState
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.ui.NameDialog
import io.github.cfuuu.gpsdrifter.ui.library.TAB_MUSHROOMS
import io.github.cfuuu.gpsdrifter.ui.library.TAB_PLACES
import io.github.cfuuu.gpsdrifter.ui.library.TAB_ROUTES
import io.github.cfuuu.gpsdrifter.ui.library.formatTime
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import io.github.cfuuu.gpsdrifter.ui.state.SpecBuilder
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private val TAIPEI = GeoPoint(25.0330, 121.5654)
private const val DEFAULT_ZOOM = 16.0

/** 加點後等一下再規劃道路，連續加點時只會送出最後一次。 */
private const val AUTO_PLAN_DELAY_MS = 800L
private const val SPEED_SEND_DELAY_MS = 300L
private const val KMH_PER_MPS = 3.6

/** 模擬剛停止時系統可能還回報模擬位置，等一下再量真實位置。 */
private const val REAL_LOCATION_DELAY_MS = 3_000L
private const val REAL_LOCATION_TIMEOUT_MS = 4_000L

/** 回到真實位置按鈕的紅色（深淺色主題共用，配白色圖示）；不用主題的 error 色，避免和錯誤訊息混在一起。 */
private const val REAL_LOCATION_RED = 0xFFD93025

/** The map tab: full-screen map, search, layer and location buttons, and a collapsible control card. */
@Composable
fun MapScreen(vm: DriftViewModel, settings: SettingsStore, library: LibraryStore, darkMap: Boolean) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val status = MockLocationState.status
    val running = status as? MockLocationStatus.Running
    // 停止模擬後位置仍停在最後的模擬點（定位模擬尚未解除）。
    val holding = status as? MockLocationStatus.Holding
    val savedCamera = remember { settings.savedCamera() }
    val cooldownStore = remember { CooldownStore(context) }
    val coverage = rememberFlowerCoverage(settings.flowerHeatmap, settings.squadSize, running != null)

    var message by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf<SaveTarget?>(null) }
    var pendingSpec by remember { mutableStateOf<DriftSpec?>(null) }
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    var anchorToRemove by remember { mutableStateOf<Int?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val clearPoints = rememberClearPointsWithUndo(vm, snackbar)
    val showSaved = rememberSavedNotice(snackbar)

    // 停留中按「目前位置」：先確認，解除模擬後再定位真實位置。
    var confirmRelease by remember { mutableStateOf(false) }
    var locateAfterRelease by remember { mutableStateOf(false) }

    // 按開始時道路還在規劃中，規劃好後要自動開始。
    var startWhenPlanned by remember { mutableStateOf(false) }

    // A road planned in one style is not valid in another.
    LaunchedEffect(settings.routePlanning) { vm.discardRoad() }

    // 設定頁改回「自動」時，依目前速度選規劃方式；略過啟動時的現值，模擬中不換以免畫面上的路線被重算。
    LaunchedEffect(Unit) {
        snapshotFlow { settings.routePlanningAuto && settings.routePlanning != RoutePlanning.STRAIGHT }
            .drop(1)
            .collect { auto ->
                if (auto && MockLocationState.status !is MockLocationStatus.Running) {
                    settings.updateRoutePlanning(planningForSpeed(vm.speedKmh))
                }
            }
    }

    // 路徑點有變動就自動沿道路規劃。
    LaunchedEffect(vm.anchors, vm.mode, settings.routePlanning) {
        val profile = settings.routePlanning.profile
        if (vm.mode.isRoute && profile != null && vm.anchors.size >= 2) {
            delay(AUTO_PLAN_DELAY_MS)
            vm.planRoad(profile)
        }
    }

    // 模擬中以服務的設定為準：App 畫面重建後（切到其他 App 再回來）或在懸浮窗調過速度時，畫面跟上服務的值。
    LaunchedEffect(running?.speedKmh, running?.routeOptions) {
        running?.let { vm.syncFromService(it.speedKmh, it.routeOptions) }
    }

    // 模擬中使用者調整速度：只看使用者的編輯（同步與畫面重建不算），停手 [SPEED_SEND_DELAY_MS] 後才送給服務。
    LaunchedEffect(running != null) {
        if (running == null) return@LaunchedEffect
        snapshotFlow { vm.speedEdits }.drop(1).collectLatest {
            delay(SPEED_SEND_DELAY_MS)
            val current = (MockLocationState.status as? MockLocationStatus.Running)?.speedKmh
            if (vm.speedKmh != current) MockLocationService.setSpeed(context, vm.speedKmh / KMH_PER_MPS)
        }
    }

    // 模擬中使用者調整路線選項（速度浮動、停留、圈數）：同樣只看使用者的編輯，停手後才送出。
    LaunchedEffect(running != null) {
        if (running == null) return@LaunchedEffect
        snapshotFlow { vm.optionEdits }.drop(1).collectLatest {
            delay(SPEED_SEND_DELAY_MS)
            val options = vm.routeOptions()
            val current = (MockLocationState.status as? MockLocationStatus.Running)?.routeOptions
            if (options != current) MockLocationService.setRouteOptions(context, options)
        }
    }

    SyncLiveRoute(vm, running)

    // 沒在模擬（也沒停留）時記下真實位置，作為冷卻時間的起點，以及回到真實位置後的地方。
    val mockActive = running != null || holding != null
    LaunchedEffect(mockActive, settings.cooldownEnabled) {
        if (!mockActive && settings.cooldownEnabled && hasLocationPermission(context)) {
            delay(REAL_LOCATION_DELAY_MS)
            fetchWithTimeout(context) { point -> point?.let { rememberRealLocation(cooldownStore, it) } }
        }
    }

    fun startService(spec: DriftSpec, steps: Boolean) {
        MockLocationService.start(
            context,
            spec,
            stepSync = steps,
            strideMeters = settings.strideMeters,
            overlay = settings.floatingControls
        )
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
        // 停留中量到的會是模擬位置，沿用之前記下的真實位置。
        if (!settings.cooldownEnabled || MockLocationState.status is MockLocationStatus.Holding) {
            beginStart(spec)
            return
        }
        fetchWithTimeout(context) { point ->
            point?.let { rememberRealLocation(cooldownStore, it) }
            beginStart(spec)
        }
    }

    fun onStartClicked() {
        if (vm.mode == DriftMode.JOYSTICK && !Settings.canDrawOverlays(context)) {
            message = R.string.joystick_need_overlay
            return
        }
        val profile = settings.routePlanning.profile
        when (val result = vm.buildSpec(settings.driftStrength, roadRequired = profile != null)) {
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
            // 道路還沒規劃好：失敗就請使用者處理；規劃中（或還在等自動規劃）就等它完成後自動開始。
            SpecBuilder.NeedsRoad -> if (vm.planFailed) {
                message = R.string.route_plan_failed_start
            } else {
                message = R.string.start_after_planning
                startWhenPlanned = true
                profile?.let(vm::planRoad)
            }
        }
    }

    // 等道路規劃完成後自動開始；失敗時提示。路線被清掉、換成非路線模式或改成直線就取消等待。
    LaunchedEffect(startWhenPlanned, vm.roadPath, vm.planFailed, vm.mode, vm.anchors.size, settings.routePlanning) {
        if (!startWhenPlanned) return@LaunchedEffect
        when {
            !vm.mode.isRoute || vm.anchors.size < 2 || settings.routePlanning.profile == null -> {
                startWhenPlanned = false
                message = null
            }
            vm.roadPath != null -> {
                startWhenPlanned = false
                onStartClicked()
            }
            vm.planFailed -> {
                startWhenPlanned = false
                message = R.string.route_plan_failed_start
            }
        }
    }

    /** 移到真實位置，沒在模擬時依模式設點；回傳是否放了路線起點（見 [DriftViewModel.placeMyLocation]）。 */
    fun showMyLocation(point: GeoPoint, startPlaced: Boolean): Boolean {
        message = null
        vm.jumpTo(point)
        return running == null && vm.placeMyLocation(point, startPlaced)
    }

    /**
     * 移動模擬中只能看開始模擬前的真實位置：gps、network、fused 都被模擬取代，重新定位只會拿到模擬點。
     * 只移動鏡頭並關掉跟隨，不影響進行中的模擬。
     */
    fun showRealWhileMoving() {
        val point = lastRealLocation(context) ?: cooldownStore.realOrigin()
        if (point == null) {
            message = R.string.location_unavailable
            return
        }
        message = null
        vm.followLive = false
        vm.jumpTo(point)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(
                message = resources.getString(R.string.real_location_while_moving),
                duration = SnackbarDuration.Long
            )
        }
    }

    // 室內常常要等很久才定位得到（最長約 30 秒），先用系統記得的上一個真實位置立刻移過去，再用新定位修正。
    fun locateReal() {
        val last = lastRealLocation(context)
        val startPlaced = last?.let { showMyLocation(it, startPlaced = false) } ?: false
        fetchCurrentLocation(context) { point ->
            when {
                point != null -> showMyLocation(point, startPlaced)
                last == null -> message = R.string.location_unavailable
            }
        }
    }

    fun onMyLocationClicked() {
        when (MockLocationState.status) {
            is MockLocationStatus.Holding -> confirmRelease = true
            is MockLocationStatus.Running -> withLocationPermission(::showRealWhileMoving)
            else -> withLocationPermission(::locateReal)
        }
    }

    // 確認回到真實位置後，等服務結束（模擬解除）再定位。
    LaunchedEffect(status, locateAfterRelease) {
        if (locateAfterRelease && status !is MockLocationStatus.Holding) {
            locateAfterRelease = false
            if (status == MockLocationStatus.Stopped) onMyLocationClicked()
        }
    }

    val sheet = rememberSheetState(SheetLevel.PEEK)

    // 暫停中的路線可以編輯路徑點，按「套用路線」後才生效。
    val pointsEditable = vm.mode.isRoute && (running == null || running.paused)

    Box(modifier = Modifier.fillMaxSize()) {
        OsmMap(
            style = MapStyle(settings.mapLayer, darkMap),
            overlays = MapOverlays(
                center = if (vm.mode.isRoute) null else vm.center,
                radiusMeters = if (vm.mode == DriftMode.AROUND && vm.radiusMeters > 0) vm.radiusMeters else null,
                anchors = vm.anchors,
                path = vm.roadPath,
                livePoint = running?.point ?: holding?.point,
                closedRoute = vm.mode == DriftMode.ROUTE_LOOP,
                coverage = coverage?.visits,
                mushrooms = mushroomMarkers(library, settings.mushroomRespawnMinutes),
                mushroomRadiusMeters = settings.mushroomRadiusMeters.toDouble()
            ),
            camera = MapCamera(
                initialCenter = running?.point ?: holding?.point ?: vm.center ?: vm.anchors.firstOrNull()
                    ?: savedCamera?.first ?: TAIPEI,
                initialZoom = savedCamera?.second ?: DEFAULT_ZOOM,
                jump = vm.jump,
                follow = vm.followLive,
                onChanged = { c, z -> settings.saveCamera(c.latitude, c.longitude, z) }
            ),
            editing = MapEditing(
                input = when {
                    pointsEditable -> EditInput.TAP
                    running != null -> EditInput.NONE
                    else -> EditInput.LONG_PRESS
                },
                onLongPress = vm::onMapTap,
                onInsert = vm::insertAnchor,
                onCenterMoved = vm::moveCenter,
                onAnchorMoved = vm::moveAnchor,
                onAnchorClick = { anchorToRemove = it }
            ),
            modifier = Modifier.fillMaxSize()
        )

        ControlCard(
            vm = vm,
            settings = settings,
            status = status,
            message = message,
            actions = ControlActions(
                onStart = ::onStartClicked,
                onRemovePoint = { anchorToRemove = it },
                onApplyRoute = { running?.let { message = applyRouteEdit(context, scope, vm, settings, it) } },
                sheet = sheet,
                // Snackbar 放在浮動按鈕上方，跟著面板上緣移動，不會被面板蓋住。
                overlay = SheetOverlay(
                    notice = { SnackbarHost(snackbar) },
                    start = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (running == null) SaveButton(vm) { saving = it }
                            if (pointsEditable) PointButtons(vm, clearPoints)
                        }
                    },
                    end = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End) {
                            if (running != null) FollowButton(vm)
                            // 真實位置用紅底白圖示，與藍色系的「跟隨模擬位置」區分。
                            SmallFloatingActionButton(
                                onClick = ::onMyLocationClicked,
                                containerColor = Color(REAL_LOCATION_RED),
                                contentColor = Color.White
                            ) {
                                Icon(Icons.Filled.MyLocation, contentDescription = stringResource(R.string.my_location))
                            }
                        }
                    }
                )
            )
        )

        TopBar(
            vm = vm,
            settings = settings,
            onRequestPermissions = { locationPermission.launch(requiredPermissions()) },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (confirmRelease && holding != null) {
        val jump = if (settings.cooldownEnabled) stopJump(cooldownStore, holding.point) else null
        ReleaseDialog(
            jump = jump,
            onConfirm = {
                confirmRelease = false
                locateAfterRelease = true
                MockLocationService.release(context)
            },
            onDismiss = { confirmRelease = false }
        )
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

    saving?.let { target -> SaveDialog(target, vm, library, showSaved) { saving = null } }
}

/** 儲存地點或路線的命名對話框；儲存地點時可勾選改存成蘑菇點。存好後以名稱與收藏頁分頁呼叫 [onSaved]。 */
@Composable
private fun SaveDialog(
    target: SaveTarget,
    vm: DriftViewModel,
    library: LibraryStore,
    onSaved: (String, Int) -> Unit,
    onClose: () -> Unit
) {
    var asMushroom by rememberSaveable { mutableStateOf(false) }
    NameDialog(
        title = stringResource(if (target == SaveTarget.PLACE) R.string.save_place else R.string.save_route),
        // 預設名稱「地點／路線 MM/dd HH:mm」，可直接確定或改掉。
        initial = stringResource(
            if (target == SaveTarget.PLACE) R.string.promoted_place_name else R.string.saved_route_name,
            remember { formatTime(System.currentTimeMillis()) }
        ),
        onConfirm = { name ->
            // 沒有中心點或路徑點不足時沒有存到任何東西，也就不顯示提示。
            val page = when (target) {
                SaveTarget.PLACE -> vm.center?.let {
                    if (asMushroom) {
                        library.addMushroom(name, it)
                        TAB_MUSHROOMS
                    } else {
                        library.addPlace(name, it)
                        TAB_PLACES
                    }
                }
                // 只存標記的路徑點；載入時會再依目前的規劃方式沿道路重新規劃。
                SaveTarget.ROUTE -> vm.anchors.takeIf { it.size >= 2 }?.let {
                    val pattern = if (vm.mode ==
                        DriftMode.ROUTE_PING_PONG
                    ) {
                        PatrolMode.PING_PONG
                    } else {
                        PatrolMode.LOOP
                    }
                    library.addRoute(name, it, pattern)
                    TAB_ROUTES
                }
            }
            page?.let { onSaved(name, it) }
            onClose()
        },
        onDismiss = onClose,
        extra = if (target == SaveTarget.PLACE) {
            {
                Row(
                    modifier = Modifier.padding(top = 8.dp).toggleable(
                        value = asMushroom,
                        role = Role.Checkbox,
                        onValueChange = { asMushroom = it }
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = asMushroom, onCheckedChange = null)
                    Text(stringResource(R.string.save_as_mushroom))
                }
            }
        } else {
            null
        }
    )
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
private fun LayerButton(settings: SettingsStore) {
    var layerMenu by remember { mutableStateOf(false) }
    Box {
        Hint(stringResource(R.string.layer_switch)) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 4.dp,
                modifier = Modifier.clickable { layerMenu = true }
            ) {
                Icon(
                    Icons.Filled.Layers,
                    contentDescription = stringResource(R.string.layer_switch),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(14.dp)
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

/** 開始模擬時把這次的地點或路線記到「最近使用」。 */
private fun recordRecent(library: LibraryStore, vm: DriftViewModel) {
    when (vm.mode) {
        DriftMode.AROUND, DriftMode.JOYSTICK -> vm.center?.let { library.addRecent(listOf(it), null) }
        DriftMode.ROUTE_LOOP -> library.addRecent(vm.anchors, PatrolMode.LOOP)
        DriftMode.ROUTE_PING_PONG -> library.addRecent(vm.anchors, PatrolMode.PING_PONG)
    }
}

/** 記下真實位置；第一次使用還沒有最後位置時，以它當作冷卻時間的起點。 */
private fun rememberRealLocation(store: CooldownStore, point: GeoPoint) {
    store.saveRealOrigin(point)
    if (store.lastFix() == null) store.saveLastFix(point, System.currentTimeMillis())
}

/**
 * 這個程序是否已清過前一個程序留下的 fused 模擬模式。
 *
 * 模擬中途程序被終止（重裝、當機、系統回收）時 stop() 不會執行，fused 會一直停在模擬模式，
 * 只回傳舊的模擬位置，真實位置永遠取不到。Play services 只認開啟模擬模式的那個 client，
 * 新 client 直接 setMockMode(false) 不會生效，必須先 setMockMode(true) 接手再關掉。
 * 同一個程序內的模擬由 MockLocationController.stop() 正常收尾，所以每個程序只需清一次。
 */
private val staleMockCleared = AtomicBoolean(false)

/** Reads the phone's current position once. Note: while a simulation runs this returns the simulated position. */
@SuppressLint("MissingPermission") // Callers check hasLocationPermission() first.
private fun fetchCurrentLocation(context: Context, onResult: (GeoPoint?) -> Unit) {
    try {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        // 不是被選定的模擬位置 App 時 setMockMode 會失敗；continueWithTask 不論成敗都會接著定位。
        val ready = if (staleMockCleared.getAndSet(true)) {
            Tasks.forResult<Void>(null)
        } else {
            fused.setMockMode(true).continueWithTask { fused.setMockMode(false) }
        }
        ready.continueWithTask { fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null) }
            .addOnSuccessListener { location -> onResult(location?.let { GeoPoint(it.latitude, it.longitude) }) }
            .addOnFailureListener { onResult(null) }
    } catch (_: SecurityException) {
        onResult(null)
    }
}

/** 各定位來源記得的最新一筆真實位置；略過模擬位置（模擬中或剛停止時，最後一筆可能是假的）。 */
private fun lastRealLocation(context: Context): GeoPoint? = try {
    val manager = context.getSystemService(LocationManager::class.java)
    manager.getProviders(true)
        .mapNotNull { manager.getLastKnownLocation(it) }
        .filterNot { it.isMockLocation() }
        .maxByOrNull { it.elapsedRealtimeNanos }
        ?.let { GeoPoint(it.latitude, it.longitude) }
} catch (_: SecurityException) {
    null
}

@Suppress("DEPRECATION") // isMock 要 API 31 才有，舊版本只能用 isFromMockProvider。
private fun Location.isMockLocation() =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) isMock else isFromMockProvider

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

/** 路線模式有路徑點時，地圖左下的復原一點與全部清除。 */
@Composable
private fun PointButtons(vm: DriftViewModel, onClear: () -> Unit) {
    if (vm.anchors.isEmpty()) return
    MapButton(R.string.route_undo, Icons.AutoMirrored.Filled.Undo, vm::undoPoint)
    MapButton(R.string.route_clear, Icons.Filled.DeleteSweep, onClear)
}

/** 把目前的路線或地點存到喜好點；還沒有可以存的內容時不顯示。 */
@Composable
private fun SaveButton(vm: DriftViewModel, onSave: (SaveTarget) -> Unit) {
    if (vm.mode.isRoute) {
        if (vm.anchors.size >= 2) MapButton(R.string.save_route, Icons.Filled.BookmarkAdd) { onSave(SaveTarget.ROUTE) }
    } else if (vm.center != null) {
        MapButton(R.string.save_place, Icons.Filled.BookmarkAdd) { onSave(SaveTarget.PLACE) }
    }
}

@Composable
private fun MapButton(label: Int, icon: ImageVector, onClick: () -> Unit) {
    val text = stringResource(label)
    Hint(text) {
        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary
        ) { Icon(icon, contentDescription = text) }
    }
}

@Composable
private fun FollowButton(vm: DriftViewModel) {
    // 跟隨模擬位置用藍色系（對應地圖上的藍色模擬點）：跟隨中填滿主色，未跟隨時用淡藍。
    val scheme = MaterialTheme.colorScheme
    SmallFloatingActionButton(
        onClick = { vm.followLive = !vm.followLive },
        containerColor = if (vm.followLive) scheme.primary else scheme.primaryContainer,
        contentColor = if (vm.followLive) scheme.onPrimary else scheme.onPrimaryContainer
    ) {
        Icon(
            if (vm.followLive) Icons.Filled.GpsFixed else Icons.Filled.GpsNotFixed,
            contentDescription = stringResource(R.string.follow_location)
        )
    }
}
