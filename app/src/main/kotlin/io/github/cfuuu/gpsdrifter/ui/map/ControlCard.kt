package io.github.cfuuu.gpsdrifter.ui.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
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
    SideEffect { actions.sheet.peekHeight = if (running != null) RUNNING_PEEK_HEIGHT else IDLE_PEEK_HEIGHT }

    val context = LocalContext.current
    val store = remember { CooldownStore(context) }
    val target = if (vm.mode.isRoute) vm.anchors.firstOrNull() else vm.center
    val check = if (settings.cooldownEnabled && editable) rememberCooldownCheck(store, target) else null

    DriftSheet(
        state = actions.sheet,
        floating = actions.floating,
        header = { CardHeader(vm, editable, actions.sheet) },
        footer = {
            Column(modifier = Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusArea(status = status, message = message)
                ActionRow(vm, running, check, if (settings.cooldownEnabled) store else null, actions)
            }
        },
        body = {
            // 外層負責捲動；內層量出內容的實際高度，面板展開時就貼合內容、不留空白。
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Column(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .onSizeChanged { actions.sheet.bodyContentPx = it.height.toFloat() },
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (vm.mode) {
                        DriftMode.AROUND -> AroundSection(vm, editable)
                        DriftMode.JOYSTICK -> JoystickSection(vm)
                        else -> RouteSection(vm, settings, editable)
                    }
                    if (showsSpeed(vm)) SpeedSection(vm, editable, showPresets = !vm.mode.isRoute)
                    if (check != null) CooldownInfo(check, vm.autoStartAfterCooldown) { vm.autoStartAfterCooldown = it }
                }
            }
        }
    )
}

private fun MockLocationStatus.isProblem() =
    this is MockLocationStatus.NeedsMockApp || this is MockLocationStatus.Failed

/** 開始模擬時收合成 PEEK，停止後維持使用者拉到的位置；PEEK 放不下錯誤訊息與引導按鈕，出現時自動升到 HALF。 */
@Composable
private fun SheetAutoLevel(sheet: SheetState, running: Boolean, needsAttention: Boolean) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(running) { if (running) sheet.settle(SheetLevel.PEEK, scope) }
    LaunchedEffect(needsAttention) {
        if (needsAttention && sheet.level == SheetLevel.PEEK) sheet.settle(SheetLevel.HALF, scope)
    }
}

private fun showsSpeed(vm: DriftViewModel) = vm.mode.isRoute || vm.mode == DriftMode.JOYSTICK || vm.radiusMeters > 0

@Composable
private fun AroundSection(vm: DriftViewModel, editable: Boolean) {
    val center = vm.center
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (center != null) {
            Text(
                stringResource(R.string.center_label, center.latitude, center.longitude),
                style = MaterialTheme.typography.bodySmall
            )
        }
        ValueRow(R.string.radius_label, stringResource(R.string.radius_value, vm.radiusMeters.toInt()))
        LabeledSlider(vm.radiusMeters, 0.0..MAX_RADIUS_METERS, editable) { vm.radiusMeters = it }
        Presets(
            listOf(R.string.preset_stay to 0.0, null to RADIUS_NEAR, null to RADIUS_MID, null to RADIUS_FAR),
            editable
        ) { vm.radiusMeters = it }
    }
}

@Composable
private fun SpeedSection(vm: DriftViewModel, editable: Boolean, showPresets: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ValueRow(R.string.speed_label, stringResource(R.string.speed_value, vm.speedKmh))
        LabeledSlider(vm.speedKmh, 1.0..MAX_SPEED_KMH, editable) { vm.speedKmh = it }
        // 路線模式已經用上方的交通方式圖示帶入預設速度，不再重複放快速選項。
        if (showPresets) {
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
