package io.github.cfuuu.gpsdrifter.ui.settings

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.health.StepSync
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.MockLocationState
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.service.MushroomAlarms
import io.github.cfuuu.gpsdrifter.service.canReadImages
import io.github.cfuuu.gpsdrifter.service.leadText
import io.github.cfuuu.gpsdrifter.ui.map.openDeveloperOptions
import io.github.cfuuu.gpsdrifter.ui.map.openOverlaySettings
import io.github.cfuuu.gpsdrifter.ui.map.rememberCanDrawOverlays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 需要處理的權限；[SettingsScreen] 回到前景時重新檢查。 */
private class SettingPermissions(val overlay: Boolean, val images: Boolean, val exactAlarm: Boolean)

/**
 * 設定清單：依使用時機分組，最常調的模擬在最上面。每列顯示目前的值；開關直接切換，其他拉出面板修改。
 */
@Composable
fun SettingsScreen(settings: SettingsStore) {
    var sheet by rememberSaveable { mutableStateOf<SettingSheet?>(null) }
    val open = { target: SettingSheet -> sheet = target }
    val permissions = rememberSettingPermissions()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        SimulationGroup(settings, permissions, open)
        GameGroup(settings, permissions, open)
        StepsGroup(settings, open)
        DisplayGroup(settings, open)
        SystemGroup(open)
        Text(stringResource(R.string.settings_note), style = MaterialTheme.typography.bodySmall)
        BuildInfoRow()
    }
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    sheet?.let { target ->
        SettingSheetHost(
            target,
            settings,
            onReschedule = { scope.launch(Dispatchers.IO) { MushroomAlarms.rescheduleAll(context) } },
            onDismiss = { sheet = null }
        )
    }
}

@Composable
private fun rememberSettingPermissions(): SettingPermissions {
    val context = LocalContext.current
    val overlay = rememberCanDrawOverlays()
    var images by remember { mutableStateOf(canReadImages(context)) }
    var exactAlarm by remember { mutableStateOf(MushroomAlarms.canExact(context)) }
    LifecycleResumeEffect(Unit) {
        images = canReadImages(context)
        exactAlarm = MushroomAlarms.canExact(context)
        onPauseOrDispose {}
    }
    return SettingPermissions(overlay, images, exactAlarm)
}

@Composable
private fun SimulationGroup(settings: SettingsStore, permissions: SettingPermissions, open: (SettingSheet) -> Unit) {
    val context = LocalContext.current
    // 模擬中停用路徑規劃，避免正在走的路線在地圖上被丟棄重算。
    val running = MockLocationState.status is MockLocationStatus.Running
    SettingsGroup(R.string.settings_group_simulation) {
        ValueSetting(
            SettingLabel(Icons.Filled.Tune, R.string.settings_drift),
            stringResource(settings.driftStrength.labelRes())
        ) { open(SettingSheet.DRIFT) }
        val planning = stringResource(planningLabelRes(settings.fixedPlanning()))
        ValueSetting(
            SettingLabel(Icons.Filled.Route, R.string.settings_route_planning),
            if (running) stringResource(R.string.settings_locked_running, planning) else planning,
            enabled = !running
        ) { open(SettingSheet.PLANNING) }
        SwitchSetting(
            SettingLabel(Icons.Filled.Timer, R.string.settings_cooldown, R.string.settings_cooldown_short),
            settings.cooldownEnabled,
            onChange = settings::updateCooldownEnabled
        )
        SwitchSetting(
            SettingLabel(Icons.Filled.PictureInPicture, R.string.settings_floating, R.string.settings_floating_short),
            settings.floatingControls,
            alert = SettingAlert(R.string.settings_floating_grant) { openOverlaySettings(context) }
                .takeIf { settings.floatingControls && !permissions.overlay }
        ) { settings.floatingControls = it }
    }
}

@Composable
private fun GameGroup(settings: SettingsStore, permissions: SettingPermissions, open: (SettingSheet) -> Unit) {
    val context = LocalContext.current
    SettingsGroup(R.string.settings_group_game) {
        ValueSetting(
            SettingLabel(Icons.Filled.NotificationsActive, R.string.settings_mushroom),
            mushroomSummary(context, settings),
            alert = SettingAlert(R.string.settings_exact_alarm_grant) { openExactAlarmSettings(context) }
                .takeIf { settings.mushroomLeadSeconds > 0 && !permissions.exactAlarm }
        ) { open(SettingSheet.MUSHROOM) }
        MushroomScreenshotSetting(settings, permissions.images)
        SwitchSetting(
            SettingLabel(Icons.Filled.LocalFlorist, R.string.settings_flower, R.string.settings_flower_short),
            settings.flowerHeatmap
        ) { settings.flowerHeatmap = it }
        ValueSetting(
            SettingLabel(Icons.Filled.Groups, R.string.settings_flower_manage),
            stringResource(R.string.settings_squad_value, settings.squadSize)
        ) { open(SettingSheet.FLOWER) }
    }
}

/** 「半徑 40 公尺 · 5 分後重生 · 提前 30 秒」；關閉重生前提醒時不顯示最後一段。 */
private fun mushroomSummary(context: Context, settings: SettingsStore) = listOfNotNull(
    context.getString(R.string.settings_mushroom_radius_value, settings.mushroomRadiusMeters),
    context.getString(R.string.settings_mushroom_respawn_value, settings.mushroomRespawnMinutes),
    settings.mushroomLeadSeconds.takeIf { it > 0 }
        ?.let { context.getString(R.string.settings_mushroom_lead_value, leadText(context, it.toLong())) }
).joinToString(" · ")

@Composable
private fun StepsGroup(settings: SettingsStore, open: (SettingSheet) -> Unit) {
    val context = LocalContext.current
    val healthAvailable = remember { StepSync.isAvailable(context) }
    val healthPermission =
        rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
            settings.updateStepSync(granted.containsAll(StepSync.PERMISSIONS))
        }
    SettingsGroup(R.string.settings_group_steps) {
        SwitchSetting(
            SettingLabel(
                Icons.Filled.MonitorHeart,
                R.string.settings_steps,
                if (healthAvailable) R.string.settings_steps_desc else R.string.settings_hc_unavailable
            ),
            settings.stepSyncEnabled,
            enabled = healthAvailable
        ) { on -> if (on) healthPermission.launch(StepSync.PERMISSIONS) else settings.updateStepSync(false) }
        ValueSetting(
            SettingLabel(Icons.Filled.Straighten, R.string.settings_stride),
            "%.2f".format(settings.strideMeters)
        ) { open(SettingSheet.STRIDE) }
        ManualStepsSetting(settings)
    }
}

@Composable
private fun DisplayGroup(settings: SettingsStore, open: (SettingSheet) -> Unit) {
    SettingsGroup(R.string.settings_group_display) {
        ValueSetting(
            SettingLabel(Icons.Filled.Palette, R.string.settings_theme),
            stringResource(settings.themeMode.labelRes())
        ) { open(SettingSheet.THEME) }
        ValueSetting(
            SettingLabel(Icons.Filled.Layers, R.string.settings_map_source),
            stringResource(settings.mapLayer.labelRes())
        ) { open(SettingSheet.LAYER) }
    }
}

/** 開發人員選項常駐在這裡：準備都完成後地圖上的狀態列會隱藏，之後仍要能切換模擬位置應用程式。 */
@Composable
private fun SystemGroup(open: (SettingSheet) -> Unit) {
    val context = LocalContext.current
    SettingsGroup(R.string.settings_group_system) {
        ValueSetting(
            SettingLabel(Icons.Filled.DeveloperMode, R.string.settings_developer),
            stringResource(R.string.settings_developer_desc)
        ) { openDeveloperOptions(context) }
        ValueSetting(
            SettingLabel(Icons.AutoMirrored.Filled.HelpOutline, R.string.icon_legend_title),
            stringResource(R.string.icon_legend_note)
        ) { open(SettingSheet.LEGEND) }
    }
}
