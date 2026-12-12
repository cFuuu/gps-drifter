package io.github.cfuuu.gpsdrifter.ui.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.ui.state.DriftMode
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

internal enum class SaveTarget { PLACE, ROUTE }

/** 控制卡與地圖頁其他部分的連結：開始、儲存兩個動作，以及面板狀態與跟著面板移動的浮動按鈕。 */
internal class ControlActions(
    val onStart: () -> Unit,
    val onSave: (SaveTarget) -> Unit,
    val sheet: SheetState,
    val floating: @Composable () -> Unit
)

private const val MAX_RADIUS_METERS = 1000.0
private const val MAX_SPEED_KMH = 80.0
private const val RADIUS_NEAR = 50.0
private const val RADIUS_MID = 200.0
private const val RADIUS_FAR = 500.0

/** 地圖下方的三段式控制面板：收合只留標題、狀態與按鈕；展開後有模式、半徑或路線、速度。 */
@Composable
internal fun ControlCard(
    vm: DriftViewModel,
    settings: SettingsStore,
    status: MockLocationStatus,
    message: Int?,
    actions: ControlActions
) {
    val running = status as? MockLocationStatus.Running
    val editable = running == null
    SheetAutoLevel(actions.sheet, running != null, message != null || status.isProblem())

    val context = LocalContext.current
    val store = remember { CooldownStore(context) }
    val target = if (vm.mode.isRoute) vm.anchors.firstOrNull() else vm.center
    val check = if (settings.cooldownEnabled && editable) rememberCooldownCheck(store, target) else null

    DriftSheet(
        state = actions.sheet,
        floating = actions.floating,
        header = { CardHeader(vm) },
        footer = {
            Column(modifier = Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusArea(status = status, message = message)
                ActionRow(vm, running, check, if (settings.cooldownEnabled) store else null, actions)
            }
        },
        body = {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ModeChips(vm, editable)
                when (vm.mode) {
                    DriftMode.AROUND -> AroundSection(vm, editable)
                    DriftMode.JOYSTICK -> JoystickSection(vm)
                    else -> RouteSection(vm, settings, editable)
                }
                if (showsSpeed(vm)) SpeedSection(vm, editable)
                if (check != null) CooldownInfo(check, vm.autoStartAfterCooldown) { vm.autoStartAfterCooldown = it }
            }
        }
    )
}

private fun MockLocationStatus.isProblem() =
    this is MockLocationStatus.NeedsMockApp || this is MockLocationStatus.Failed

/** 開始模擬時收合成 PEEK、停止時回到 HALF；PEEK 放不下錯誤訊息與引導按鈕，出現時自動升到 HALF。 */
@Composable
private fun SheetAutoLevel(sheet: SheetState, running: Boolean, needsAttention: Boolean) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(running) { sheet.settle(if (running) SheetLevel.PEEK else SheetLevel.HALF, scope) }
    LaunchedEffect(needsAttention) {
        if (needsAttention && sheet.level == SheetLevel.PEEK) sheet.settle(SheetLevel.HALF, scope)
    }
}

private fun showsSpeed(vm: DriftViewModel) = vm.mode.isRoute || vm.mode == DriftMode.JOYSTICK || vm.radiusMeters > 0

@Composable
private fun CardHeader(vm: DriftViewModel) {
    val modeLabel = stringResource(
        when (vm.mode) {
            DriftMode.AROUND -> R.string.mode_around
            DriftMode.ROUTE_LOOP -> R.string.mode_loop
            DriftMode.ROUTE_PING_PONG -> R.string.mode_ping_pong
            DriftMode.JOYSTICK -> R.string.mode_joystick
        }
    )
    Text(
        buildString {
            append(stringResource(R.string.panel_title)).append(" · ").append(modeLabel)
            if (showsSpeed(vm)) append(" · ").append(stringResource(R.string.speed_value, vm.speedKmh))
        },
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ModeChips(vm: DriftViewModel, editable: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((mode, icon, label) in listOf(
            Triple(DriftMode.AROUND, Icons.Filled.TripOrigin, R.string.mode_around),
            Triple(DriftMode.ROUTE_LOOP, Icons.Filled.Loop, R.string.mode_loop),
            Triple(DriftMode.ROUTE_PING_PONG, Icons.Filled.SwapHoriz, R.string.mode_ping_pong),
            Triple(DriftMode.JOYSTICK, Icons.Filled.SportsEsports, R.string.mode_joystick)
        )) {
            IconChoiceChip(
                selected = vm.mode == mode,
                enabled = editable,
                icon = icon,
                label = stringResource(label),
                onClick = {
                    vm.mode = mode
                    // 搖桿的最高速度以單車速度起跳，步行速度太慢。
                    if (mode == DriftMode.JOYSTICK && vm.speedKmh < SpeedPresets.JOG) vm.speedKmh = SpeedPresets.BIKE
                }
            )
        }
    }
}

@Composable
private fun AroundSection(vm: DriftViewModel, editable: Boolean) {
    val center = vm.center
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            if (center == null) {
                stringResource(R.string.hint_around)
            } else {
                stringResource(R.string.center_label, center.latitude, center.longitude)
            },
            style = MaterialTheme.typography.bodySmall
        )
        ValueRow(R.string.radius_label, stringResource(R.string.radius_value, vm.radiusMeters.toInt()))
        LabeledSlider(vm.radiusMeters, 0.0..MAX_RADIUS_METERS, editable) { vm.radiusMeters = it }
        Presets(
            listOf(R.string.preset_stay to 0.0, null to RADIUS_NEAR, null to RADIUS_MID, null to RADIUS_FAR),
            editable
        ) { vm.radiusMeters = it }
    }
}

@Composable
private fun SpeedSection(vm: DriftViewModel, editable: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ValueRow(R.string.speed_label, stringResource(R.string.speed_value, vm.speedKmh))
        LabeledSlider(vm.speedKmh, 1.0..MAX_SPEED_KMH, editable) { vm.speedKmh = it }
        Presets(
            listOf(
                R.string.preset_walk to SpeedPresets.WALK,
                R.string.preset_jog to SpeedPresets.JOG,
                R.string.preset_bike to SpeedPresets.BIKE,
                R.string.preset_drive to SpeedPresets.DRIVE
            ),
            editable
        ) { vm.speedKmh = it }
    }
}

@Composable
private fun StatusArea(status: MockLocationStatus, message: Int?) {
    val context = LocalContext.current
    message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    when (status) {
        is MockLocationStatus.Running -> RunningInfo(status)
        MockLocationStatus.NeedsMockApp -> Column {
            Text(stringResource(R.string.error_need_mock_app), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { openDeveloperOptions(context) }) {
                Text(stringResource(R.string.open_developer_options))
            }
        }
        is MockLocationStatus.Failed -> Text(
            stringResource(R.string.error_generic, status.message ?: "-"),
            color = MaterialTheme.colorScheme.error
        )
        MockLocationStatus.Stopped -> Unit
    }
}

private fun openDeveloperOptions(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        // Developer options not enabled on this device; the status text already explains the steps.
    }
}
