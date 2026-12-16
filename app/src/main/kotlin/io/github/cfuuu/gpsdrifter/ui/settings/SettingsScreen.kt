package io.github.cfuuu.gpsdrifter.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.health.StepSync
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.data.settings.RoutePlanning
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.data.settings.ThemeMode
import io.github.cfuuu.gpsdrifter.data.track.TrackLog
import io.github.cfuuu.gpsdrifter.service.MockLocationState
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.service.MushroomAlarms
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength
import io.github.cfuuu.gpsdrifter.ui.map.openDeveloperOptions
import io.github.cfuuu.gpsdrifter.ui.map.openOverlaySettings
import io.github.cfuuu.gpsdrifter.ui.map.rememberCanDrawOverlays
import io.github.cfuuu.gpsdrifter.ui.map.rememberFlowerCoverage
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(settings: SettingsStore) {
    val context = LocalContext.current
    val healthAvailable = remember { StepSync.isAvailable(context) }
    var strideText by remember { mutableStateOf("%.2f".format(settings.strideMeters)) }

    val healthPermission =
        rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
            settings.updateStepSync(granted.containsAll(StepSync.PERMISSIONS))
        }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SettingsCard(Icons.Filled.Palette, R.string.settings_theme) {
                Radio(R.string.theme_system, settings.themeMode == ThemeMode.SYSTEM) {
                    settings.updateThemeMode(ThemeMode.SYSTEM)
                }
                Radio(R.string.theme_light, settings.themeMode == ThemeMode.LIGHT) {
                    settings.updateThemeMode(ThemeMode.LIGHT)
                }
                Radio(R.string.theme_dark, settings.themeMode == ThemeMode.DARK) {
                    settings.updateThemeMode(ThemeMode.DARK)
                }
            }

            SettingsCard(Icons.Filled.Layers, R.string.settings_map_source) {
                Radio(R.string.layer_google_road, settings.mapLayer == MapLayer.GOOGLE_ROAD) {
                    settings.updateMapLayer(MapLayer.GOOGLE_ROAD)
                }
                Radio(R.string.layer_google_hybrid, settings.mapLayer == MapLayer.GOOGLE_HYBRID) {
                    settings.updateMapLayer(MapLayer.GOOGLE_HYBRID)
                }
                Radio(R.string.layer_google_satellite, settings.mapLayer == MapLayer.GOOGLE_SATELLITE) {
                    settings.updateMapLayer(MapLayer.GOOGLE_SATELLITE)
                }
                Radio(R.string.layer_osm_full, settings.mapLayer == MapLayer.OPEN_STREET_MAP) {
                    settings.updateMapLayer(MapLayer.OPEN_STREET_MAP)
                }
            }

            RoutePlanningCard(settings)
            FloatingControlsCard(settings)

            SettingsCard(Icons.Filled.Timer, R.string.settings_cooldown) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.settings_cooldown_desc),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = settings.cooldownEnabled, onCheckedChange = settings::updateCooldownEnabled)
                }
            }

            FlowerCoverageCard(settings)
            MushroomCard(settings)

            SettingsCard(Icons.Filled.Tune, R.string.settings_drift) {
                // 說明漂移強度只影響位置晃動，並與路線面板的速度浮動區分。
                Text(stringResource(R.string.settings_drift_desc), style = MaterialTheme.typography.bodySmall)
                for ((value, label) in listOf(
                    DriftStrength.OFF to R.string.drift_off,
                    DriftStrength.LOW to R.string.drift_low,
                    DriftStrength.NORMAL to R.string.drift_normal,
                    DriftStrength.HIGH to R.string.drift_high
                )) {
                    Radio(label, settings.driftStrength == value) { settings.updateDriftStrength(value) }
                }
            }

            SettingsCard(Icons.Filled.MonitorHeart, R.string.settings_steps) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(
                            if (healthAvailable) R.string.settings_steps_desc else R.string.settings_hc_unavailable
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = settings.stepSyncEnabled,
                        enabled = healthAvailable,
                        onCheckedChange = { on ->
                            if (on) healthPermission.launch(StepSync.PERMISSIONS) else settings.updateStepSync(false)
                        }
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
                    modifier = Modifier.fillMaxWidth()
                )
                ManualStepsButton(settings)
            }

            DeveloperOptionsCard()
            IconLegendCard()
            Text(stringResource(R.string.settings_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/**
 * 多點路線的規劃方式：自動（依交通方式）或固定一種；與路線面板的直線開關共用同一個設定值。
 * 模擬中停用，避免正在走的路線在地圖上被丟棄重算。
 */
@Composable
private fun RoutePlanningCard(settings: SettingsStore) {
    val enabled = MockLocationState.status !is MockLocationStatus.Running
    val planning = settings.routePlanning
    val auto = settings.routePlanningAuto && planning != RoutePlanning.STRAIGHT
    SettingsCard(Icons.Filled.Route, R.string.settings_route_planning) {
        Text(stringResource(R.string.settings_route_planning_desc), style = MaterialTheme.typography.bodySmall)
        Radio(R.string.route_planning_auto, auto, enabled) {
            settings.routePlanningAuto = true
            // 從直線改回自動：先放一個道路規劃方式，地圖頁會再依目前速度修正。
            if (planning == RoutePlanning.STRAIGHT) settings.updateRoutePlanning(RoutePlanning.FOOT)
        }
        for ((value, label) in listOf(
            RoutePlanning.FOOT to R.string.route_planning_foot,
            RoutePlanning.BIKE to R.string.route_planning_bike,
            RoutePlanning.CAR to R.string.route_planning_car,
            RoutePlanning.STRAIGHT to R.string.route_planning_straight
        )) {
            Radio(label, !auto && planning == value, enabled) {
                settings.routePlanningAuto = false
                settings.updateRoutePlanning(value)
            }
        }
    }
}

/** 開發人員選項入口：設定都完成後地圖上的準備狀態列會隱藏，這裡常駐一顆按鈕，方便之後切換模擬位置應用程式。 */
@Composable
private fun DeveloperOptionsCard() {
    val context = LocalContext.current
    SettingsCard(Icons.Filled.DeveloperMode, R.string.settings_developer) {
        Text(stringResource(R.string.settings_developer_desc), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { openDeveloperOptions(context) }) {
            Text(stringResource(R.string.open_developer_options))
        }
    }
}

/** 懸浮控制窗開關；開啟但還沒有權限時提供前往授權的按鈕。 */
@Composable
private fun FloatingControlsCard(settings: SettingsStore) {
    val context = LocalContext.current
    val allowed = rememberCanDrawOverlays()
    SettingsCard(Icons.Filled.PictureInPicture, R.string.settings_floating) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.settings_floating_desc),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            Switch(checked = settings.floatingControls, onCheckedChange = { settings.floatingControls = it })
        }
        if (settings.floatingControls && !allowed) {
            TextButton(onClick = { openOverlaySettings(context) }) {
                Text(stringResource(R.string.settings_floating_grant))
            }
        }
    }
}

private const val PERCENT = 100

/** 種花覆蓋熱區：地圖顯示開關、隊伍隻數、近 7 天統計與清除軌跡。 */
@Composable
private fun FlowerCoverageCard(settings: SettingsStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var squadText by remember { mutableStateOf(settings.squadSize.toString()) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val running = MockLocationState.status is MockLocationStatus.Running
    val coverage = rememberFlowerCoverage(enabled = true, settings.squadSize, running, refreshKey)
    SettingsCard(Icons.Filled.LocalFlorist, R.string.settings_flower) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.settings_flower_desc),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            Switch(checked = settings.flowerHeatmap, onCheckedChange = { settings.flowerHeatmap = it })
        }
        OutlinedTextField(
            value = squadText,
            onValueChange = {
                squadText = it
                it.trim().toIntOrNull()?.let { size -> settings.squadSize = size }
            },
            label = { Text(stringResource(R.string.settings_flower_squad)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        coverage?.let { result ->
            val repeatPercent = (result.repeatRatio * PERCENT).roundToInt()
            Text(
                pluralStringResource(
                    R.plurals.settings_flower_summary,
                    result.coveredCells,
                    result.coveredCells,
                    repeatPercent
                ),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        TextButton(
            onClick = {
                scope.launch {
                    withContext(Dispatchers.IO) { TrackLog(context.applicationContext).clear() }
                    refreshKey++
                }
            }
        ) {
            Text(stringResource(R.string.settings_flower_clear))
        }
    }
}

/** 蘑菇點：靠近提醒的半徑、重生時間與到期前提醒；改後兩者時重新排定還在倒數的提醒。 */
@Composable
private fun MushroomCard(settings: SettingsStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var radiusText by remember { mutableStateOf(settings.mushroomRadiusMeters.toString()) }
    var respawnText by remember { mutableStateOf(settings.mushroomRespawnMinutes.toString()) }
    var leadText by remember { mutableStateOf(settings.mushroomLeadMinutes.toString()) }
    SettingsCard(Icons.Filled.NotificationsActive, R.string.settings_mushroom) {
        Text(stringResource(R.string.settings_mushroom_desc), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = radiusText,
            onValueChange = {
                radiusText = it
                it.trim().toIntOrNull()?.let { meters -> settings.mushroomRadiusMeters = meters }
            },
            label = { Text(stringResource(R.string.settings_mushroom_radius)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = respawnText,
            onValueChange = {
                respawnText = it
                val minutes = it.trim().toIntOrNull() ?: return@OutlinedTextField
                settings.mushroomRespawnMinutes = minutes
                scope.launch(Dispatchers.IO) { MushroomAlarms.rescheduleAll(context.applicationContext) }
            },
            label = { Text(stringResource(R.string.settings_mushroom_respawn)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = leadText,
            onValueChange = {
                leadText = it
                val minutes = it.trim().toIntOrNull() ?: return@OutlinedTextField
                settings.mushroomLeadMinutes = minutes
                scope.launch(Dispatchers.IO) { MushroomAlarms.rescheduleAll(context.applicationContext) }
            },
            label = { Text(stringResource(R.string.settings_mushroom_lead)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        MushroomAutoCaptureRow(settings)
    }
}

/** 自動記錄蘑菇：懸浮窗的記錄按鈕改成持續辨識遊戲的蘑菇詳細頁。 */
@Composable
private fun MushroomAutoCaptureRow(settings: SettingsStore) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.settings_mushroom_auto))
            Text(stringResource(R.string.settings_mushroom_auto_desc), style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = settings.mushroomAutoCapture, onCheckedChange = { settings.mushroomAutoCapture = it })
    }
}

@Composable
private fun SettingsCard(icon: ImageVector, title: Int, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            }
            Column(modifier = Modifier.selectableGroup()) { content() }
        }
    }
}

@Composable
private fun Radio(label: Int, selected: Boolean, enabled: Boolean = true, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectable(
            selected = selected,
            enabled = enabled,
            onClick = onSelect,
            role = Role.RadioButton
        ).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(stringResource(label))
    }
}
